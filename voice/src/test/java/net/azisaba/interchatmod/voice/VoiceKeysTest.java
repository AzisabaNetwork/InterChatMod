package net.azisaba.interchatmod.voice;

import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class VoiceKeysTest {
    record Message(UUID from, byte[] body) {}

    static Map<UUID, VoiceKeys> establish(List<UUID> ids) throws Exception {
        Queue<Message> messages = new ArrayDeque<>();
        Map<UUID, VoiceKeys> keys = new LinkedHashMap<>();
        for (UUID id : ids) {
            VoiceKeys member = new VoiceKeys("epoch", id, ids);
            keys.put(id, member);
            member.start(bytes -> messages.add(new Message(id, bytes)));
        }
        while (!messages.isEmpty()) {
            Message msg = messages.remove();
            for (UUID id : ids) {
                if (!id.equals(msg.from)) keys.get(id).receive(msg.from, msg.body,
                        bytes -> messages.add(new Message(id, bytes)));
            }
        }
        assertTrue(keys.values().stream().allMatch(VoiceKeys::ready));
        return keys;
    }

    @Test public void groupAndReset() throws Exception {
        List<UUID> ids = new ArrayList<>();
        for (int n = 1; n <= 4; n++) {
            ids.add(UUID.randomUUID());
            for (VoiceKeys keys : establish(ids).values()) {
                assertEquals(0, keys.sender().getEncryptionGeneration());
                keys.clear();
                assertEquals(-1, keys.sender().getEncryptionGeneration());
            }
        }
    }

    @Test public void rejectSubstitutionAndReplay() throws Exception {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID();
        List<UUID> ids = List.of(a, b, c);
        VoiceKeys keys = new VoiceKeys("epoch", a, ids);
        List<byte[]> packets = new ArrayList<>();
        keys.start(packets::add);
        new VoiceKeys("epoch", b, ids).start(packets::add);
        new VoiceKeys("old", c, ids).start(packets::add);
        assertThrows(SecurityException.class, () -> keys.receive(c, packets.get(1), packets::add));
        assertThrows(SecurityException.class, () -> keys.receive(c, packets.get(2), packets::add));
        assertFalse(keys.ready());
    }
}
