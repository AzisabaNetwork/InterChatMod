package net.azisaba.interchatmod.voice;

import dev.onvoid.webrtc.media.audio.HeadlessAudioDeviceModule;
import net.azisaba.interchatmod.common.TestStream;
import org.junit.Test;

import java.util.UUID;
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
