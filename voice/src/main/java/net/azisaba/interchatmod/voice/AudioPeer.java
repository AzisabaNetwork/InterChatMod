package net.azisaba.interchatmod.voice;

import dev.onvoid.webrtc.*;
import dev.onvoid.webrtc.media.MediaStream;
import dev.onvoid.webrtc.media.MediaType;
import dev.onvoid.webrtc.media.audio.*;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** Native resources for a single roster. SDP operations run on the media worker. */
final class AudioPeer implements PeerConnectionObserver, AutoCloseable {
    private static final System.Logger LOG = System.getLogger(AudioPeer.class.getName());
    // One 20 ms Opus silence packet. Replace any queued microphone payload before SFrame.
    private static final byte[] OPUS_SILENCE = {(byte) 0xf8, (byte) 0xff, (byte) 0xfe};
    record Publication(String mid, String sdp) {}
    private final VoiceKeys keys;
    private final VoiceDiagnostics diagnostics = new VoiceDiagnostics();
    private final BooleanSupplier active;
    private final Runnable failed;
    private final Runnable connected;
    private final Map<String, UUID> subscriptions = new ConcurrentHashMap<>();
    private final Set<String> protectedMids = ConcurrentHashMap.newKeySet();
    private AudioDeviceModuleBase devices;
    private PeerConnectionFactory factory;
    private RTCPeerConnection pc;
    private AudioTrackSource source;
    private AudioTrack microphone;
    private volatile boolean muted = true;
    private volatile boolean closed;

    AudioPeer(VoiceKeys keys, BooleanSupplier active, Runnable connected, Runnable failed) {
        this.keys = keys;
        this.active = active;
        this.failed = failed;
        this.connected = connected;
    }

    void open(AudioDeviceModuleBase devices, String stun) {
        this.devices = devices;
        factory = PeerConnectionFactory.builder().setAudioDeviceModule(devices).build();
        RTCConfiguration config = new RTCConfiguration();
        if (stun != null) {
            RTCIceServer server = new RTCIceServer();
            server.urls.add(stun);
            config.iceServers.add(server);
        }
        pc = Objects.requireNonNull(factory.createPeerConnection(config, this));
        if (devices instanceof AudioDeviceModule) VoiceDiagnostics.devices(devices);
    }

    // Called only on the media worker. The async callback must not touch native handles.
    void diagnose() {
        if (closed || !active.getAsBoolean()) return;
        try {
            var tx = keys.sender().getStats();
            VoiceDiagnostics.log("state={} ice={} muted={} encrypted={} txDropped={}",
                    pc.getConnectionState(), pc.getIceConnectionState(), muted,
                    tx.getEncryptedFrames(), VoiceDiagnostics.drops(tx));
            subscriptions.forEach((mid, publisher) -> {
                var rx = keys.receiver(publisher).getStats();
                VoiceDiagnostics.log("mid={} decrypted={} rxDropped={}", mid,
                        rx.getDecryptedFrames(), VoiceDiagnostics.drops(rx));
            });
            pc.getStats(report -> {
                if (closed || !active.getAsBoolean()) return;
                try {
                    diagnostics.report(report);
                } catch (RuntimeException e) {
                    VoiceDiagnostics.log("RTC report unavailable ({})", e.getClass().getSimpleName());
                }
            });
        } catch (RuntimeException e) {
            VoiceDiagnostics.log("Stats unavailable ({})", e.getClass().getSimpleName());
        }
    }

    Publication publish(AudioTrackSource input, boolean muted) throws Exception {
        if (!keys.ready()) throw new IllegalStateException("Missing media keys");
        source = input == null ? factory.createAudioSource(new AudioOptions()) : input;
        microphone = factory.createAudioTrack("mic", source);
        mute(muted);
        var init = new RTCRtpTransceiverInit();
        init.direction = RTCRtpTransceiverDirection.SEND_ONLY;
        init.streamIds.add("interchat");
        var local = pc.addTransceiver(microphone, init);
        try {
            var opus = factory.getRtpSenderCapabilities(MediaType.AUDIO).getCodecs().stream()
                    .filter(codec -> "opus".equalsIgnoreCase(codec.getName())).toList();
            if (opus.isEmpty()) throw new IllegalStateException("Opus unavailable");
            local.setCodecPreferences(opus);
            var sender = local.getSender();
            try {
                sender.setTransform(guard(keys.sender().createEncryptor(), true));
            } finally {
                sender.dispose();
            }
            String sdp = describe(true);
            return new Publication(Objects.requireNonNull(local.getMid()), sdp);
        } finally {
            local.dispose();
        }
    }

    // Safe from the WebSocket thread while the worker is blocked in SDP/ICE.
    void blockMicrophone() {
        muted = true;
    }

    void mute(boolean muted) {
        this.muted = muted;
        if (microphone != null) microphone.setEnabled(!muted);
    }

    void answer(String sdp) throws Exception {
        apply(new RTCSessionDescription(RTCSdpType.ANSWER, sdp), false);
    }

    String offer(UUID publisher, String mid, String sdp) throws Exception {
        if (subscriptions.putIfAbsent(mid, publisher) != null) throw new IllegalStateException("Repeated mid");
        apply(new RTCSessionDescription(RTCSdpType.OFFER, sdp), false);
        if (!protectedMids.contains(mid)) throw new SecurityException("Missing audio decryptor");
        return describe(false);
    }

    private String describe(boolean offer) throws Exception {
        var result = new CompletableFuture<RTCSessionDescription>();
        var observer = new CreateSessionDescriptionObserver() {
            public void onSuccess(RTCSessionDescription sdp) { result.complete(sdp); }
            public void onFailure(String error) { result.completeExceptionally(new IllegalStateException(error)); }
        };
        if (offer) {
            pc.createOffer(new RTCOfferOptions(), observer);
        } else {
            pc.createAnswer(new RTCAnswerOptions(), observer);
        }
        apply(result.get(10, TimeUnit.SECONDS), true);
        return awaitIce(() -> pc.getIceGatheringState() == RTCIceGatheringState.COMPLETE,
                () -> pc.getLocalDescription().sdp, active, 3000, 15000);
    }

    // Non-trickle signaling: allow STUN a short window, but don't block on every adapter.
    static String awaitIce(BooleanSupplier complete, Supplier<String> localSdp, BooleanSupplier active,
                           long graceMillis, long limitMillis) throws InterruptedException, TimeoutException {
        long start = System.nanoTime();
        while (active.getAsBoolean()) {
            boolean done = complete.getAsBoolean();
            long elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
            if (done || elapsed >= graceMillis) {
                // Only send candidates actually present in this SDP, including on renegotiation.
                String sdp = localSdp.get();
                if (sdp.lines().anyMatch(line -> line.startsWith("a=candidate:"))) {
                    if (!done) LOG.log(System.Logger.Level.DEBUG,
                            "Using available ICE candidates after {0} ms while gathering continues", elapsed);
                    return sdp;
                }
                if (done || elapsed >= limitMillis) {
                    throw new TimeoutException("No ICE candidates in local SDP after " + elapsed
                            + " ms (gathering complete=" + done + ")");
                }
            }
            Thread.sleep(Math.min(100, limitMillis - elapsed));
        }
        throw new CancellationException("Voice session ended during ICE gathering");
    }

    private void apply(RTCSessionDescription description, boolean local) throws Exception {
        var done = new CompletableFuture<Void>();
        var observer = new SetSessionDescriptionObserver() {
            @Override
            public void onSuccess() {
                done.complete(null);
            }

            @Override
            public void onFailure(String error) {
                done.completeExceptionally(new IllegalStateException(error));
            }
        };
        if (local) pc.setLocalDescription(description, observer);
        else pc.setRemoteDescription(description, observer);
        done.get(10, TimeUnit.SECONDS);
    }

    private RTCEncodedFrameTransformer guard(RTCEncodedFrameTransformer cryptor, boolean sending) {
        return new RTCEncodedFrameTransformer() {
            @Override
            public boolean allowsPlaintextObservers() {
                return false;
            }

            @Override
            public void transform(RTCEncodedFrame frame) {
                if (closed || !active.getAsBoolean()) {
                    frame.drop();
                    return;
                }
                if (sending && muted) frame.setData(OPUS_SILENCE);
                cryptor.transform(frame);
            }
        };
    }

    @Override
    public void onIceCandidate(RTCIceCandidate candidate) {}

    @Override
    public void onIceCandidateError(RTCPeerConnectionIceErrorEvent event) {
        // One unreachable interface does not imply connection failure. Avoid logging local addresses or SDP.
        LOG.log(System.Logger.Level.WARNING, "ICE candidate error {0} for {1}: {2}",
                event.getErrorCode(), event.getUrl(), event.getErrorText());
    }

    @Override
    public void onConnectionChange(RTCPeerConnectionState state) {
        if (!closed && state == RTCPeerConnectionState.CONNECTED) connected.run();
        if (!closed && state == RTCPeerConnectionState.FAILED) failed.run();
    }

    @Override
    public void onAddTrack(RTCRtpReceiver receiver, MediaStream[] streams) {
        for (MediaStream stream : streams) stream.dispose();
        receiver.dispose();
    }

    @Override
    public void onTrack(RTCRtpTransceiver transceiver) {
        var receiver = transceiver.getReceiver();
        try {
            String mid = transceiver.getMid();
            UUID publisher = subscriptions.get(mid);
            if (publisher == null) throw new SecurityException("Unknown mid");
            receiver.setTransform(guard(keys.receiver(publisher).createDecryptor(), false));
            protectedMids.add(mid);
        } catch (RuntimeException failure) {
            receiver.setTransform(RTCEncodedFrame::drop);
            failed.run();
        } finally {
            receiver.dispose();
            transceiver.dispose();
        }
    }

    @Override
    public void close() {
        if (closed) return;
        closed = true;
        if (pc != null) pc.close();
        if (microphone != null) microphone.dispose();
        if (source != null) source.dispose();
        if (factory != null) factory.dispose();
        if (devices != null) devices.dispose();
    }
}
