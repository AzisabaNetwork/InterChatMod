package net.azisaba.interchatmod.voice;

import dev.onvoid.webrtc.media.audio.HeadlessAudioDeviceModule;
import net.azisaba.interchatmod.common.TestStream;
import org.junit.Test;

import java.util.UUID;
import java.util.List;
import java.util.Base64;
import com.google.gson.JsonObject;
import java.util.concurrent.*;
import static org.junit.Assert.*;

public class WebRtcMediaTest {
    @Test public void joinAndRekeyThroughVoiceManager() throws Exception {
        var errors = new ConcurrentLinkedQueue<Throwable>();
        var a = new TestStream();
        var b = new TestStream();
        var leader = new UUID(0, 1);
        var member = new UUID(0, 2);
        try {
            a.voice.join(7, new WebRtcMedia(HeadlessAudioDeviceModule::new, null, errors::add));
            a.next("join");
            a.state("solo", leader, leader);
            a.next("ready");
            String before = a.next("publish").get("sdp").getAsString();
            a.voice.mute(true);
            a.next("mute");
            b.voice.join(7, new WebRtcMedia(HeadlessAudioDeviceModule::new, null, errors::add));
            b.next("join");
            a.state("pair", leader, leader, member);
            b.state("pair", member, leader, member);
            b.forward(leader, a.next("mls"));
            a.forward(member, b.next("mls"));
            b.forward(leader, a.next("mls"));
            for (var stream : new TestStream[]{a, b}) {
                assertEquals("pair", stream.next("ready").get("epoch").getAsString());
                assertNotEquals(before, stream.next("publish").get("sdp").getAsString());
            }
            assertTrue(errors.toString(), errors.isEmpty());
        } finally {
            a.voice.leave();
            b.voice.leave();
        }
        a.next("leave");
        b.next("leave");
    }

    @Test public void subscribeAfterConnectedAndRetryOnlyFailedSource() throws Exception {
        var stream = new TestStream();
        var errors = new ConcurrentLinkedQueue<Throwable>();
        UUID self = new UUID(0, 1), other = new UUID(0, 2);
        var keys = new VoiceKeys("pair", other, List.of(self, other));
        try (var remote = new AudioPeer(keys, () -> true, () -> {}, () -> {})) {
            stream.voice.join(7, new WebRtcMedia(HeadlessAudioDeviceModule::new, null, errors::add));
            stream.next("join");
            stream.state("pair", self, self, other);
            keys.start(bytes -> {
                var kp = new JsonObject();
                kp.addProperty("epoch", "pair");
                kp.addProperty("payload", Base64.getEncoder().encodeToString(bytes));
                stream.forward(other, kp);
            });
            for (int i = 0; i < 2; i++) {
                var msg = stream.next("mls").get("payload").getAsString();
                keys.receive(self, Base64.getDecoder().decode(msg), ignored -> fail());
            }
            stream.next("ready");
            var publication = stream.next("publish");
            remote.open(new HeadlessAudioDeviceModule(), null);
            var answer = new JsonObject();
            answer.addProperty("epoch", "pair");
            answer.addProperty("sdp", remote.offer(self, publication.get("mid").getAsString(),
                    publication.get("sdp").getAsString()));
            stream.stateWithPublisher("pair", self, other, self, other);
            stream.receive("answer", answer);
            stream.next("connected");
            stream.next("subscribe");
            var failure = new JsonObject();
            failure.addProperty("epoch", "pair");
            failure.addProperty("target", other.toString());
            failure.addProperty("retryable", true);
            failure.addProperty("uncertain", false);
            stream.receive("subscription_failed", failure);
            stream.stateWithPublisher("pair", self, other, self, other);
            stream.voice.mute(true);
            stream.next("mute");
            assertEquals(other.toString(), stream.next("subscribe").get("target").getAsString());
            var pull = remote.publish(null, false);
            var offer = new JsonObject();
            offer.addProperty("epoch", "pair");
            offer.addProperty("target", other.toString());
            offer.addProperty("mid", pull.mid());
            offer.addProperty("sdp", pull.sdp());
            stream.receive("offer", offer);
            remote.answer(stream.next("answer").get("sdp").getAsString());
            stream.receive("negotiated", offer);
            assertTrue(errors.toString(), errors.isEmpty());
        } finally {
            stream.voice.leave();
            keys.clear();
        }
        stream.next("leave");
    }

    @Test public void nativeFailureLeavesWithoutPublishing() throws Exception {
        var stream = new TestStream();
        var error = new CompletableFuture<Throwable>();
        var self = UUID.randomUUID();
        stream.voice.join(7, new WebRtcMedia(() -> { throw new UnsatisfiedLinkError(); }, null, error::complete));
        stream.next("join");
        stream.state("solo", self, self);
        stream.next("leave");
        assertTrue(error.get(5, TimeUnit.SECONDS) instanceof UnsatisfiedLinkError);
    }
}
