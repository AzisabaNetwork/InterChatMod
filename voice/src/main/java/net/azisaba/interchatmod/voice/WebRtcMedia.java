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

    @Override public void start(Session session, UUID self, List<Participant> roster) {
        Call call = new Call(session, self, roster);
        current = call;
        submit(call, c -> {
            c.watch("MLS");
            c.keys = new VoiceKeys(session.epoch(), self, roster.stream().map(p -> p.uuid).toList());
            c.keys.start(c::broadcast);
            c.publishIfReady();
        });
    }

    @Override public void mls(UUID sender, byte[] message) {
        submit(current, c -> {
            c.keys.receive(sender, message, c::broadcast);
            c.publishIfReady();
        });
    }

    @Override public void state(List<Participant> roster) {
        submit(current, c -> {
            c.roster = roster;
            c.subscribeNext();
        });
    }

    @Override public void answer(String sdp) {
        submit(current, c -> {
            c.peer.answer(sdp);
            c.answered = true;
            c.subscribeNext();
        });
    }

    @Override public void offer(UUID publisher, String mid, String sdp) {
        submit(current, c -> {
            if (!publisher.equals(c.pending) || c.sentAnswer) throw new SecurityException("Unexpected offer");
            c.session.answer(c.peer.offer(publisher, mid, sdp));
            c.sentAnswer = true;
        });
    }

    @Override public void negotiated() {
        submit(current, c -> {
            if (!c.sentAnswer) throw new IllegalStateException("Unexpected negotiation result");
            c.subscribed.add(c.pending);
            c.pending = null;
            c.sentAnswer = false;
            c.subscribeNext();
        });
    }

    @Override public void muted(boolean muted) {
        this.muted = muted;
        Call call = current;
        if (muted && call != null && call.peer != null) call.peer.blockMicrophone();
        submit(current, c -> {
            if (c.peer != null) c.peer.mute(this.muted);
        });
    }

    @Override public void error(String code) {
        // An old in-flight request can be rejected after a new roster has already arrived.
        if (!"stale_epoch".equals(code)) submit(current, c -> { throw new IllegalStateException(code); });
    }

    @Override public void reset() {
        Call old = current;
        current = null; // immediately stop forwarding encoded frames, even during SDP operations
        if (old != null) worker.execute(old::close);
    }

    @Override public void ended(String reason) {
        reset();
        worker.shutdown();
    }

    private final class Call {
        final Session session;
        final UUID self;
        final Set<UUID> subscribed = new HashSet<>();
        List<Participant> roster;
        VoiceKeys keys;
        volatile AudioPeer peer;
        ScheduledFuture<?> timeout;
        boolean answered, connected, sentAnswer;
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
                    () -> submit(this, c -> { throw new IllegalStateException("WebRTC connection failed"); }));
            peer.open(devices.get(), stun);
            AudioPeer.Publication pub = peer.publish(null, muted);
            session.encryptionReady();
            session.publish(pub.mid(), pub.sdp());
        }

        void subscribeNext() {
            if (!answered || !connected || pending != null) return;
            timeout.cancel(false);
            for (Participant participant : roster) {
                if (!participant.published || self.equals(participant.uuid) || subscribed.contains(participant.uuid)) continue;
                pending = participant.uuid;
                watch("WebRTC subscription");
                session.subscribe(pending);
                return;
            }
        }

        void close() {
            if (timeout != null) timeout.cancel(false);
            try {
                if (peer != null) peer.close();
            } finally {
                if (keys != null) keys.clear();
            }
        }
    }
}
