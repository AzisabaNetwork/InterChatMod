package net.azisaba.interchatmod.voice;

import dev.onvoid.webrtc.media.audio.CustomAudioSource;
import dev.onvoid.webrtc.media.audio.HeadlessAudioDeviceModule;
import java.util.*;
import dev.onvoid.webrtc.RTCPeerConnection;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.Test;
import static org.junit.Assert.*;

public class AudioPeerTest {
    @Test public void delayedCandidateIsUsedBeforeGatheringCompletes() throws Exception {
        String sdp = "v=0\r\na=candidate:1 1 udp 123 192.0.2.1 5000 typ host\r\n";
        AtomicBoolean first = new AtomicBoolean(true);
        assertEquals(sdp, AudioPeer.awaitIce(() -> false, () -> first.getAndSet(false) ? "v=0" : sdp,
                () -> true, 0, 2000));
    }

    @Test public void noCandidatesFailsWithContext() {
        for (boolean complete : new boolean[]{false, true}) {
            TimeoutException error = assertThrows(TimeoutException.class, () ->
                    AudioPeer.awaitIce(() -> complete, () -> "v=0\r\na=end-of-candidates\r\n", () -> true, 0, 0));
            assertTrue(error.getMessage().contains("No ICE candidates"));
        }
    }

    @Test(timeout = 45000) public void encryptedOpusLoopback() throws Exception {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        var keys = VoiceKeysTest.establish(List.of(a, b));
        AtomicBoolean failed = new AtomicBoolean();
        try (var sink = new java.net.DatagramSocket(0, java.net.InetAddress.getByName("127.0.0.1"));
             var tx = new AudioPeer(keys.get(a), () -> true, () -> {}, () -> failed.set(true));
             var rx = new AudioPeer(keys.get(b), () -> true, () -> {}, () -> failed.set(true))) {
            // An unresponsive STUN route must not block an otherwise usable connection.
            tx.open(new HeadlessAudioDeviceModule(), "stun:127.0.0.1:" + sink.getLocalPort());
            rx.open(new HeadlessAudioDeviceModule(), null);
            var mic = new CustomAudioSource();
            var pub = tx.publish(mic, false);
            assertTrue(pub.sdp().contains("opus/48000"));
            assertTrue(pub.sdp().contains("a=candidate:"));
            tx.answer(rx.offer(a, pub.mid(), pub.sdp()));
            byte[] pcm = new byte[960];
            new Random(123).nextBytes(pcm);
            var sender = keys.get(a).sender();
            var receiver = keys.get(b).receiver(a);
            for (int i = 0; i < 500 && receiver.getStats().getDecryptedFrames() < 5; i++) {
                mic.pushAudio(pcm, 16, 48000, 1, 480);
                Thread.sleep(10);
            }
            assertFalse(failed.get());
            assertTrue(sender.getStats().toString(), sender.getStats().getEncryptedFrames() > 0);
            assertTrue(receiver.getStats().toString(), receiver.getStats().getDecryptedFrames() >= 5);
            // Like an SFU pull, add a second audio mid to the already-connected
            // publisher via a remote offer, then check decryption on that mid.
            var secondMic = new CustomAudioSource();
            var pull = rx.publish(secondMic, false);
            assertNotEquals(pub.mid(), pull.mid());
            rx.answer(tx.offer(b, pull.mid(), pull.sdp()));
            var remote = keys.get(a).receiver(b);
            for (int i = 0; i < 500 && remote.getStats().getDecryptedFrames() < 5; i++) {
                secondMic.pushAudio(pcm, 16, 48000, 1, 480);
                Thread.sleep(10);
            }
            assertTrue(remote.getStats().toString(), remote.getStats().getDecryptedFrames() >= 5);
            assertFalse(failed.get());
            // Inspect only the test receiver's decrypted Opus, with synthetic microphone input.
            var field = AudioPeer.class.getDeclaredField("pc");
            field.setAccessible(true);
            var packets = new LinkedBlockingQueue<byte[]>();
            var decrypt = receiver.createDecryptor();
            for (var transceiver : ((RTCPeerConnection) field.get(rx)).getTransceivers()) {
                if (pub.mid().equals(transceiver.getMid())) {
                    var incoming = transceiver.getReceiver();
                    incoming.setTransform(frame -> {
                        decrypt.transform(frame);
                        if (!frame.isDropped()) {
                            var data = frame.getData();
                            byte[] packet = new byte[data.remaining()];
                            data.get(packet);
                            packets.add(packet);
                        }
                    });
                    incoming.dispose();
                }
                transceiver.dispose();
            }
            tx.mute(true);
            Thread.sleep(100);
            packets.clear();
            long count = sender.getStats().getEncryptedFrames();
            long received = receiver.getStats().getDecryptedFrames();
            for (int i = 0; i < 20; i++) {
                mic.pushAudio(pcm, 16, 48000, 1, 480);
                Thread.sleep(10);
            }
            assertTrue(sender.getStats().getEncryptedFrames() > count);
            assertTrue(receiver.getStats().getDecryptedFrames() > received);
            assertFalse(packets.isEmpty());
            for (byte[] packet : packets) assertArrayEquals(new byte[]{-8, -1, -2}, packet);
            tx.mute(false);
            packets.clear();
            for (int i = 0; i < 30; i++) {
                mic.pushAudio(pcm, 16, 48000, 1, 480);
                Thread.sleep(10);
            }
            assertTrue(packets.stream().anyMatch(packet -> packet.length > 3));
        } finally {
            keys.values().forEach(VoiceKeys::clear);
        }
    }
}
