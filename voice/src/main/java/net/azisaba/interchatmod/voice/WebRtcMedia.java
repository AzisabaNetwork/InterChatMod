package net.azisaba.interchatmod.voice;

import dev.onvoid.webrtc.media.audio.AudioDeviceModule;
import dev.onvoid.webrtc.media.audio.AudioDeviceModuleBase;
import net.azisaba.interchatmod.common.VoiceManager;
import net.azisaba.interchatmod.common.VoiceManager.Participant;
import net.azisaba.interchatmod.common.VoiceManager.Session;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Create one instance per join. No Minecraft, UI or chat callbacks are required. */
public final class WebRtcMedia implements VoiceManager.Media {
    private final ScheduledThreadPoolExecutor worker = new ScheduledThreadPoolExecutor(1, task -> {
        Thread thread = new Thread(task, "InterChat voice");
        thread.setDaemon(true);
        return thread;
    });
    private final Supplier<AudioDeviceModuleBase> devices;
    private final String stun;
    private final Consumer<Throwable> failure;
    private volatile Call current;
    private volatile boolean muted;

    public WebRtcMedia() {
        this(ignored -> {});
    }

    public WebRtcMedia(Consumer<Throwable> failure) {
        this(AudioDeviceModule::new, "stun:stun.cloudflare.com:3478", failure);
    }

    WebRtcMedia(Supplier<AudioDeviceModuleBase> devices, String stun, Consumer<Throwable> failure) {
        this.devices = devices;
        this.stun = stun;
        this.failure = Objects.requireNonNull(failure);
        worker.setRemoveOnCancelPolicy(true);
        worker.setExecuteExistingDelayedTasksAfterShutdownPolicy(false);
    }

    @FunctionalInterface
    private interface Operation {
        void run(Call call) throws Exception;
    }

    private void submit(Call call, Operation op) {
        if (call == null || current != call) return;
        try {
            worker.execute(() -> {
                if (current != call) return;
                try {
                    op.run(call);
                } catch (Exception | LinkageError error) {
                    if (current == call) {
                        try {
                            call.session.leave();
                        } finally {
                            failure.accept(error);
                        }
                    }
                }
            });
        } catch (RejectedExecutionException stopped) {
            if (!worker.isShutdown()) throw stopped;
        }
    }

    @Override
    public void start(Session session, UUID self, List<Participant> roster) {
        Call call = new Call(session, self, roster);
        current = call;
        submit(call, c -> {
            c.watch("MLS");
            c.keys = new VoiceKeys(session.epoch(), self, roster.stream().map(p -> p.uuid).toList());
            c.keys.start(c::broadcast);
            c.publishIfReady();
        });
    }

    @Override
    public void mls(UUID sender, byte[] message) {
        submit(current, c -> {
            c.keys.receive(sender, message, c::broadcast);
            c.publishIfReady();
        });
    }

    @Override
    public void state(List<Participant> roster) {
        submit(current, c -> {
            c.roster = roster;
            c.subscribeNext();
        });
    }

    @Override
    public void answer(String sdp) {
        submit(current, c -> {
            c.peer.answer(sdp);
            c.answered = true;
            c.subscribeNext();
        });
    }

    @Override
    public void offer(UUID publisher, String mid, String sdp) {
        submit(current, c -> {
            if (!publisher.equals(c.pending) || c.sentAnswer) throw new SecurityException("Unexpected offer");
            String answer;
            try {
                answer = c.peer.offer(publisher, mid, sdp);
            } catch (Exception e) {
                c.abortSubscription(e);
                return;
            }
            c.session.answer(answer);
            c.sentAnswer = true;
        });
    }

    @Override
    public void subscriptionFailed(UUID target, boolean retryable, boolean uncertain) {
        submit(current, c -> {
            if (!target.equals(c.pending)) return;
            c.timeout.cancel(false);
            c.pending = null;
            c.sentAnswer = false;
            c.stalled = uncertain;
            c.unavailable.add(target);
            int attempt = c.attempts.merge(target, 1, Integer::sum);
            if (retryable && !uncertain && attempt <= 3) {
                // Never block other publishers or send an old epoch's retry.
                worker.schedule(() -> submit(c, call -> {
                    call.unavailable.remove(target);
                    call.subscribeNext();
                }), 1L << (attempt - 1), TimeUnit.SECONDS);
            } else {
                report(new IllegalStateException("Voice subscription unavailable for " + target));
            }
            c.subscribeNext();
        });
    }

    private void report(Throwable error) {
        try {
            failure.accept(error);
        } catch (RuntimeException ignored) {
            // An application's diagnostic callback must not end a working call.
        }
    }

    @Override
    public void negotiated() {
        submit(current, c -> {
            if (!c.sentAnswer) throw new IllegalStateException("Unexpected negotiation result");
            c.subscribed.add(c.pending);
            c.pending = null;
            c.sentAnswer = false;
            c.subscribeNext();
        });
    }

    @Override
    public void muted(boolean muted) {
        this.muted = muted;
        Call call = current;
        if (muted && call != null && call.peer != null) call.peer.blockMicrophone();
        submit(current, c -> {
            if (c.peer != null) c.peer.mute(this.muted);
        });
    }

    @Override
    public void error(String code) {
        // An old in-flight request can be rejected after a new roster has already arrived.
        if (!"stale_epoch".equals(code)) submit(current, c -> { throw new IllegalStateException(code); });
    }

    @Override
    public List<Participant> getParticipants() {
        Call call = current;
        return call != null ? call.roster : List.of();
    }

    @Override
    public void reset() {
        Call old = current;
        current = null; // immediately stop forwarding encoded frames, even during SDP operations
        if (old != null) worker.execute(old::close);
    }

    @Override
    public void ended(String reason) {
        reset();
        worker.shutdown();
    }

    private final class Call {
        final Session session;
        final UUID self;
        final Set<UUID> subscribed = new HashSet<>();
        final Set<UUID> unavailable = new HashSet<>();
        final Map<UUID, Integer> attempts = new HashMap<>();
        volatile List<Participant> roster;
        VoiceKeys keys;
        volatile AudioPeer peer;
        ScheduledFuture<?> timeout, diagnostics;
        boolean answered, connected, announced, sentAnswer, stalled;
        UUID pending;

        Call(Session session, UUID self, List<Participant> roster) {
            this.session = session;
            this.self = self;
            this.roster = roster;
        }

        void watch(String phase) {
            if (timeout != null) timeout.cancel(false);
            timeout = worker.schedule(() -> {
                if (current != this) return;
                if (pending != null) {
                    abortSubscription(new TimeoutException(phase));
                    return;
                }
                try {
                    session.leave();
                } finally {
                    failure.accept(new TimeoutException(phase));
                }
            }, 40, TimeUnit.SECONDS);
        }

        void broadcast(byte[] message) {
            session.mls(null, message);
        }

        void publishIfReady() throws Exception {
            if (!keys.ready() || current != this) return;
            watch("WebRTC connection");
            peer = new AudioPeer(keys, () -> current == this,
                    () -> submit(this, c -> {
                        c.connected = true;
                        c.subscribeNext();
                    }),
                    () -> submit(this, c -> {
                        throw new IllegalStateException("WebRTC connection failed");
                    }));
            peer.open(devices.get(), stun);
            AudioPeer.Publication pub = peer.publish(null, muted);
            session.encryptionReady();
            session.publish(pub.mid(), pub.sdp());
            diagnostics = worker.scheduleWithFixedDelay(() -> {
                if (current != this) return;
                VoiceDiagnostics.log("participants={} subscribed={} pending={} unavailable={} stalled={}",
                        roster.size(), subscribed.size(), pending != null, unavailable.size(), stalled);
                peer.diagnose();
            }, 1, 5, TimeUnit.SECONDS);
        }

        void abortSubscription(Exception error) {
            if (current != this) return;
            stalled = true;
            timeout.cancel(false);
            session.abortSubscription(pending);
            report(error);
        }

        void subscribeNext() {
            if (!answered || !connected || pending != null || stalled) return;
            if (!announced) {
                session.connected();
                announced = true;
            }
            timeout.cancel(false);
            for (Participant participant : roster) {
                if (!participant.published || self.equals(participant.uuid)
                        || subscribed.contains(participant.uuid) || unavailable.contains(participant.uuid)) continue;
                pending = participant.uuid;
                watch("WebRTC subscription");
                session.subscribe(pending);
                return;
            }
        }

        void close() {
            if (diagnostics != null) diagnostics.cancel(false);
            if (timeout != null) timeout.cancel(false);
            try {
                if (peer != null) peer.close();
            } finally {
                if (keys != null) keys.clear();
            }
        }
    }
}
