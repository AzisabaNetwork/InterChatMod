package net.azisaba.interchatmod.common;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import static org.junit.Assert.*;

/** In-process transport with the same package access as AbstractWebSocketChatClient. */
public final class TestStream {
    private final BlockingQueue<JsonObject> sent = new LinkedBlockingQueue<>();
    public final VoiceManager voice = new VoiceManager(sent::add);

    public JsonObject next(String type) throws InterruptedException {
        JsonObject packet = sent.poll(10, TimeUnit.SECONDS);
        assertNotNull("Missing " + type, packet);
        assertEquals("voice_" + type, packet.get("type").getAsString());
        return packet;
    }

    public void state(String epoch, UUID self, UUID... ids) {
        stateWithPublisher(epoch, self, null, ids);
    }

    public void receive(String type, JsonObject packet) {
        voice.receive("voice_" + type, packet);
    }

    public void stateWithPublisher(String epoch, UUID self, UUID publisher, UUID... ids) {
        JsonObject state = new JsonObject();
        state.addProperty("guildId", 7);
        state.addProperty("self", self.toString());
        state.addProperty("epoch", epoch);
        JsonArray roster = new JsonArray();
        for (UUID id : ids) {
            JsonObject participant = new JsonObject();
            participant.addProperty("uuid", id.toString());
            participant.addProperty("muted", false);
            participant.addProperty("ready", false);
            participant.addProperty("published", id.equals(publisher));
            roster.add(participant);
        }
        state.add("participants", roster);
        voice.receive("voice_state", state);
    }

    public void forward(UUID from, JsonObject packet) {
        packet.addProperty("sender", from.toString());
        voice.receive("voice_mls", packet);
    }
}
