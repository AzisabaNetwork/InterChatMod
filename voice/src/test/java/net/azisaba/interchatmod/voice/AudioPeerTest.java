package net.azisaba.interchatmod.voice;

import dev.onvoid.webrtc.media.audio.CustomAudioSource;
import dev.onvoid.webrtc.media.audio.HeadlessAudioDeviceModule;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.Test;
import static org.junit.Assert.*;

public class AudioPeerTest {
    @Test(timeout = 45000) public void encryptedOpusLoopback() throws Exception {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        var keys = VoiceKeysTest.establish(List.of(a, b));
        AtomicBoolean failed = new AtomicBoolean();
        try (var tx = new AudioPeer(keys.get(a), () -> true, () -> {}, () -> failed.set(true));
             var rx = new AudioPeer(keys.get(b), () -> true, () -> {}, () -> failed.set(true))) {
            tx.open(new HeadlessAudioDeviceModule(), null);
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
            tx.mute(true);
            Thread.sleep(100);
            long count = sender.getStats().getEncryptedFrames();
            for (int i = 0; i < 20; i++) {
                mic.pushAudio(pcm, 16, 48000, 1, 480);
                Thread.sleep(10);
            }
            assertEquals(count, sender.getStats().getEncryptedFrames());
        } finally {
            keys.values().forEach(VoiceKeys::clear);
        }
    }
}
