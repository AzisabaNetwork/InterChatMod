package net.azisaba.interchatmod.common;

import com.google.gson.JsonObject;
import com.google.gson.JsonArray;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.junit.Assert.*;

public class VoiceManagerTest {
    private static final class Media implements VoiceManager.Media {
        VoiceManager.Session session;
        String ended;
        int resets;
        boolean muted;

        public void start(VoiceManager.Session session, UUID self, List<VoiceManager.Participant> roster) {
            this.session = session;
        }

        public void reset() { resets++; }
        public void state(List<VoiceManager.Participant> roster) {}
        public void mls(UUID sender, byte[] message) {}
        public void answer(String sdp) {}
        public void offer(UUID publisher, String mid, String sdp) {}
        public void negotiated() {}
        public void muted(boolean muted) { this.muted = muted; }
        public void ended(String reason) { ended = reason; }
        public void error(String code) { fail(code); }

        @Override
        public List<VoiceManager.Participant> getParticipants() {
            return Collections.emptyList();
        }
    }

    @Test
    public void epochBindsMediaAndKeys() {
        List<JsonObject> outbound = new ArrayList<>();
        VoiceManager voice = new VoiceManager(outbound::add);
        Media media = new Media();
        voice.join(7, media);
        assertEquals("mls-sframe-v1", outbound.get(0).get("encryption").getAsString());
        JsonObject state = new JsonObject();
        state.addProperty("guildId", 7);
        state.addProperty("self", UUID.randomUUID().toString());
        state.addProperty("epoch", "one");
        state.add("participants", new JsonArray());
        voice.receive("voice_state", state);
        VoiceManager.Session first = media.session;
        assertThrows(IllegalStateException.class, () -> first.publish("0", "offer"));
        first.mls(null, new byte[]{1, 2});
        assertEquals("AQI=", outbound.get(1).get("payload").getAsString());
        first.encryptionReady();
        first.publish("0", "offer");
        assertEquals("one", outbound.get(3).get("epoch").getAsString());
        voice.mute(true);
        assertTrue(media.muted);
        state.addProperty("epoch", "two");
        voice.receive("voice_state", state);
        assertEquals(1, media.resets);
        assertThrows(IllegalStateException.class, () -> first.answer("late"));
        VoiceManager.Session second = media.session;
        assertThrows(IllegalStateException.class, () -> second.publish("0", "offer"));
        voice.leave();
        assertEquals("left", media.ended);
        media = new Media();
        voice.join(7, media);
        voice.receive("voice_state", state);
        assertNull(media.session);
        JsonObject ack = new JsonObject();
        ack.addProperty("reason", "left");
        voice.receive("voice_left", ack);
        voice.receive("voice_state", state);
        assertNotNull(media.session);
        voice.disconnected("disconnected");
        assertEquals("disconnected", media.ended);
        assertEquals(1, media.resets);
        assertThrows(IllegalStateException.class, media.session::encryptionReady);
    }
}
