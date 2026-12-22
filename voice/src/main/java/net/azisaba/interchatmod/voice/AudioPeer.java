package net.azisaba.interchatmod.voice;

import dev.onvoid.webrtc.*;
import dev.onvoid.webrtc.media.MediaStream;
import dev.onvoid.webrtc.media.MediaType;
import dev.onvoid.webrtc.media.audio.*;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;

/** Native resources for a single roster. SDP operations run on the media worker. */
final class AudioPeer implements PeerConnectionObserver, AutoCloseable {
    record Publication(String mid, String sdp) {}
    private final VoiceKeys keys;
    private final BooleanSupplier active;
    private final Runnable failed;
    private final Runnable connected;
    private final Map<String, UUID> subscriptions = new ConcurrentHashMap<>();
    private final Set<String> protectedMids = ConcurrentHashMap.newKeySet();
    private final CompletableFuture<Void> gathered = new CompletableFuture<>();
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
        if (offer) pc.createOffer(new RTCOfferOptions(), observer);
        else pc.createAnswer(new RTCAnswerOptions(), observer);
        apply(result.get(10, TimeUnit.SECONDS), true);
        if (pc.getIceGatheringState() != RTCIceGatheringState.COMPLETE) gathered.get(15, TimeUnit.SECONDS);
        return pc.getLocalDescription().sdp;
    }

    private void apply(RTCSessionDescription description, boolean local) throws Exception {
        var done = new CompletableFuture<Void>();
        var observer = new SetSessionDescriptionObserver() {
            public void onSuccess() { done.complete(null); }
            public void onFailure(String error) { done.completeExceptionally(new IllegalStateException(error)); }
        };
        if (local) pc.setLocalDescription(description, observer);
        else pc.setRemoteDescription(description, observer);
        done.get(10, TimeUnit.SECONDS);
    }

    private RTCEncodedFrameTransformer guard(RTCEncodedFrameTransformer cryptor, boolean sending) {
        return new RTCEncodedFrameTransformer() {
            public boolean allowsPlaintextObservers() { return false; }
            public void transform(RTCEncodedFrame frame) {
                if (closed || !active.getAsBoolean() || (sending && muted)) frame.drop();
                else cryptor.transform(frame);
            }
        };
    }

    @Override public void onIceCandidate(RTCIceCandidate candidate) {}

    @Override public void onIceGatheringChange(RTCIceGatheringState state) {
        if (state == RTCIceGatheringState.COMPLETE) gathered.complete(null);
    }

    @Override public void onConnectionChange(RTCPeerConnectionState state) {
        if (!closed && state == RTCPeerConnectionState.CONNECTED) connected.run();
        if (!closed && state == RTCPeerConnectionState.FAILED) failed.run();
    }

    @Override public void onAddTrack(RTCRtpReceiver receiver, MediaStream[] streams) {
        for (MediaStream stream : streams) stream.dispose();
        receiver.dispose();
    }

    @Override public void onTrack(RTCRtpTransceiver transceiver) {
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

    @Override public void close() {
        if (closed) return;
        closed = true;
        if (pc != null) pc.close();
        if (microphone != null) microphone.dispose();
        if (source != null) source.dispose();
        if (factory != null) factory.dispose();
        if (devices != null) devices.dispose();
    }
}
