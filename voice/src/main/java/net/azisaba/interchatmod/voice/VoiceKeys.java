package net.azisaba.interchatmod.voice;

import dev.onvoid.webrtc.e2ee.KeyProvider;
import org.bouncycastle.crypto.AsymmetricCipherKeyPair;
import org.bouncycastle.mls.TreeKEM.LeafIndex;
import org.bouncycastle.mls.TreeKEM.LeafNode;
import org.bouncycastle.mls.TreeKEM.LifeTime;
import org.bouncycastle.mls.codec.*;
import org.bouncycastle.mls.crypto.MlsCipherSuite;
import org.bouncycastle.mls.crypto.Secret;
import org.bouncycastle.mls.protocol.Group;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.*;
import java.util.function.Consumer;

/** One ephemeral MLS group per server roster. The authenticated stream binds UUIDs to KeyPackages. */
final class VoiceKeys {
    // BC shares the suite (including its stateful KDF) across decoded messages.
    private static final MlsCipherSuite SUITE = MlsCipherSuite.BCMLS_128_DHKEMX25519_AES128GCM_SHA256_Ed25519;
    private static final int PACKAGE = 1, WELCOME = 2;
    private final List<UUID> roster;
    private final UUID self;
    private final byte[] groupId;
    private final Map<UUID, KeyPackage> packages = new HashMap<>();
    private final Map<UUID, KeyProvider> receivers = new HashMap<>();
    private final KeyProvider sender;
    private AsymmetricCipherKeyPair init, leaf;
    private byte[] signing;
    private boolean ready;

    VoiceKeys(String epoch, UUID self, List<UUID> members) {
        roster = members.stream().sorted().toList();
        if (!roster.contains(self) || new HashSet<>(members).size() != members.size()) {
            throw new IllegalArgumentException("Invalid roster");
        }
        this.self = self;
        groupId = ("interchat-voice-v1/" + epoch).getBytes(StandardCharsets.UTF_8);
        sender = KeyProvider.builder(id(self)).build();
    }

    private long id(UUID member) {
        return roster.indexOf(member) + 1L;
    }

    private byte[] identity(UUID member) {
        return (new String(groupId, StandardCharsets.UTF_8) + "/" + member).getBytes(StandardCharsets.UTF_8);
    }

    void start(Consumer<byte[]> broadcast) throws Exception {
        synchronized (SUITE) {
            var signature = SUITE.generateSignatureKeyPair();
            signing = SUITE.serializeSignaturePrivateKey(signature.getPrivate());
            var hpke = SUITE.getHPKE();
            init = hpke.generatePrivateKey();
            leaf = hpke.generatePrivateKey();
            var node = new LeafNode(SUITE, hpke.serializePublicKey(leaf.getPublic()),
                    SUITE.serializeSignaturePublicKey(signature.getPublic()), Credential.forBasic(identity(self)),
                    new Capabilities(), new LifeTime(), List.of(), signing);
            var kp = new KeyPackage(SUITE, hpke.serializePublicKey(init.getPublic()), node, List.of(), signing);
            packages.put(self, kp);
            if (roster.size() == 1) formGroup(broadcast);
            else broadcast.accept(frame(PACKAGE, kp));
        }
    }

    private static byte[] frame(int type, Object value) throws Exception {
        byte[] data = MLSOutputStream.encode(value);
        if (data.length >= 49152) throw new IllegalArgumentException("MLS message too large");
        byte[] result = new byte[data.length + 1];
        result[0] = (byte) type;
        System.arraycopy(data, 0, result, 1, data.length);
        return result;
    }

    void receive(UUID from, byte[] data, Consumer<byte[]> broadcast) throws Exception {
        synchronized (SUITE) {
            if (ready || from.equals(self) || !roster.contains(from) || data.length < 2 || data.length > 49152) {
                throw new SecurityException("Unexpected MLS message");
            }
            byte[] body = Arrays.copyOfRange(data, 1, data.length);
            UUID leader = roster.get(0);
            if (data[0] == PACKAGE) {
                KeyPackage kp = (KeyPackage) MLSInputStream.decode(body, KeyPackage.class);
                if (kp.getSuite() != SUITE || !kp.verify() || !kp.getLeafNode().verifyLifetime()
                        || !Arrays.equals(kp.getLeafNode().getCredential().getIdentity(), identity(from))
                        || packages.putIfAbsent(from, kp) != null) {
                    throw new SecurityException("Invalid KeyPackage");
                }
                if (self.equals(leader) && packages.size() == roster.size()) formGroup(broadcast);
            } else if (data[0] == WELCOME && from.equals(leader) && packages.size() == roster.size()) {
                Welcome welcome = (Welcome) MLSInputStream.decode(body, Welcome.class);
                if (welcome.getSuite() != SUITE) throw new SecurityException("Unexpected cipher suite");
                install(new Group(SUITE.getHPKE().serializePrivateKey(init.getPrivate()), leaf, signing,
                        packages.get(self), welcome, null, Map.of(), Map.of()));
            } else {
                throw new SecurityException("Unexpected MLS sender or message order");
            }
        }
    }

    private void formGroup(Consumer<byte[]> broadcast) throws Exception {
        Group group = new Group(groupId, SUITE, leaf, signing, packages.get(self).getLeafNode(), List.of());
        if (roster.size() == 1) {
            install(group);
            return;
        }
        List<Proposal> adds = new ArrayList<>();
        for (UUID member : roster.subList(1, roster.size())) adds.add(Proposal.add(packages.get(member)));
        byte[] random = new byte[32];
        new SecureRandom().nextBytes(random);
        var commit = group.commit(new Secret(random),
                new Group.CommitOptions(adds, true, false, new Group.LeafNodeOptions()),
                new Group.MessageOptions(), new Group.CommitParameters(Group.NORMAL_COMMIT_PARAMS));
        install(commit.group);
        broadcast.accept(frame(WELCOME, commit.message.welcome));
    }

    private void install(Group group) throws Exception {
        var tree = group.getTree();
        if (!Arrays.equals(groupId, group.getGroupID()) || group.getEpoch() != (roster.size() == 1 ? 0 : 1)
                || tree.getSize().leafCount() > 2L * roster.size()) throw new SecurityException("Wrong group");
        Set<UUID> remaining = new HashSet<>(roster);
        for (int i = 0; i < tree.getSize().leafCount(); i++) {
            LeafNode node = tree.getLeafNode(new LeafIndex(i));
            if (node == null) continue;
            UUID member = remaining.stream().filter(u -> Arrays.equals(identity(u), node.getCredential().getIdentity()))
                    .findFirst().orElseThrow(() -> new SecurityException("Unknown MLS member"));
            if (!Arrays.equals(packages.get(member).getLeafNode().getSignatureKey(), node.getSignatureKey())) {
                throw new SecurityException("MLS member key mismatch");
            }
            remaining.remove(member);
        }
        if (!remaining.isEmpty()) throw new SecurityException("Incomplete MLS roster");
        for (UUID member : roster) {
            byte[] key = group.getKeySchedule().MLSExporter("InterChat SFrame v1", identity(member), 32);
            try {
                if (self.equals(member)) sender.setEncryptionKey(0, key);
                else {
                    // A receiver can decrypt only the participant assigned to its mid.
                    KeyProvider receiver = KeyProvider.builder(id(self)).build();
                    receiver.setDecryptionKey(id(member), 0, key);
                    receivers.put(member, receiver);
                }
            } finally {
                Arrays.fill(key, (byte) 0);
            }
        }
        ready = true;
        discardHandshake();
    }

    boolean ready() { return ready; }
    KeyProvider sender() { return sender; }
    KeyProvider receiver(UUID member) { return Objects.requireNonNull(receivers.get(member)); }

    private void discardHandshake() {
        if (signing != null) Arrays.fill(signing, (byte) 0);
        init = leaf = null;
        packages.clear();
    }

    void clear() {
        ready = false;
        sender.removeEncryptionKey();
        receivers.forEach((uuid, keys) -> keys.removeParticipant(id(uuid)));
        receivers.clear();
        discardHandshake();
    }
}
