package net.azisaba.interchatmod.common;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;

/** One stream owns one call. Media callbacks must not block the WebSocket thread. */
public final class VoiceManager {
    public interface Media {
        /** Start MLS for this roster. Stop the previous peer and erase old keys on reset. */
        void start(Session session, UUID self, List<Participant> roster);
        void reset();
        void state(List<Participant> roster);
        void mls(UUID sender, byte[] message);
        void answer(String sdp);
        void offer(UUID publisher, String mid, String sdp);
        void negotiated();
        default void subscriptionFailed(UUID target, boolean retryable, boolean uncertain) {}
        void muted(boolean muted);
        void ended(String reason);
        void error(String code);
        List<Participant> getParticipants();
    }

    public static final class Participant {
        public final UUID uuid;
        public final boolean muted, ready, published;

        private Participant(JsonObject value) {
            uuid = UUID.fromString(value.get("uuid").getAsString());
            muted = value.get("muted").getAsBoolean();
            ready = value.get("ready").getAsBoolean();
            published = value.get("published").getAsBoolean();
        }
    }

    private final Consumer<JsonObject> send;
    private Media media;
    private Session current;
    private long guild;
    private boolean muted;
    private int pendingLeaves;

    VoiceManager(Consumer<JsonObject> send) {
        this.send = send;
    }

    private static JsonObject packet(String type) {
        JsonObject obj = new JsonObject();
        obj.addProperty("type", "voice_" + type);
        return obj;
    }

    public @Nullable Media getMedia() {
        return media;
    }

    public long getGuild() {
        return guild;
    }

    public synchronized void join(long guildId, Media media) {
        if (this.media != null) throw new IllegalStateException("Already in voice");
        this.media = Objects.requireNonNull(media);
        guild = guildId;
        muted = false;
        JsonObject obj = packet("join");
        obj.addProperty("guildId", guild);
        obj.addProperty("encryption", "mls-sframe-v1");
        try {
            send.accept(obj);
        } catch (RuntimeException e) {
            disconnected("send_failed");
            throw e;
        }
    }

    public boolean isMuted() {
        return muted;
    }

    public synchronized void mute(boolean value) {
        if (current == null) throw new IllegalStateException("Not in voice");
        muted = value;
        media.muted(value);
        JsonObject obj = current.signal("mute");
        obj.addProperty("muted", value);
        send.accept(obj);
    }

    public synchronized void leave() {
        if (media == null) return;
        try {
            send.accept(packet("leave"));
            pendingLeaves++;
        } finally {
            disconnected("left");
        }
    }

    synchronized void disconnected(String reason) {
        Media previous = media;
        media = null;
        current = null;
        if (previous != null) {
            previous.reset();
            previous.ended(reason);
        }
    }

    /** Keep this handle with its peer. Asynchronous replies cannot cross a roster change. */
    public final class Session {
        private final String epoch;
        private boolean encrypted;

        public String epoch() { return epoch; }

        public void leave() {
            synchronized (VoiceManager.this) {
                if (current == this) VoiceManager.this.leave();
            }
        }

        private Session(String epoch) {
            this.epoch = epoch;
        }

        private JsonObject signal(String type) {
            if (current != this) throw new IllegalStateException("Expired voice session");
            JsonObject obj = packet(type);
            obj.addProperty("epoch", epoch);
            return obj;
        }

        public void mls(UUID target, byte[] message) {
            synchronized (VoiceManager.this) {
                JsonObject obj = signal("mls");
                if (target != null) obj.addProperty("target", target.toString());
                obj.addProperty("payload", Base64.getEncoder().encodeToString(message));
                send.accept(obj);
            }
        }

        /** Only after MLS roster verification and fail-closed SFrame setup for send and receive. */
        public void encryptionReady() {
            synchronized (VoiceManager.this) {
                send.accept(signal("ready"));
                encrypted = true;
            }
        }

        public void publish(String mid, String offer) {
            synchronized (VoiceManager.this) {
                if (!encrypted) throw new IllegalStateException("SFrame keys unavailable");
                JsonObject obj = signal("publish");
                obj.addProperty("mid", mid);
                obj.addProperty("sdp", offer);
                send.accept(obj);
            }
        }

        public void connected() {
            synchronized (VoiceManager.this) {
                send.accept(signal("connected"));
            }
        }

        public void abortSubscription(UUID target) {
            synchronized (VoiceManager.this) {
                JsonObject obj = signal("subscription_abort");
                obj.addProperty("target", target.toString());
                send.accept(obj);
            }
        }

        public void subscribe(UUID target) {
            synchronized (VoiceManager.this) {
                JsonObject obj = signal("subscribe");
                obj.addProperty("target", target.toString());
                send.accept(obj);
            }
        }

        public void answer(String sdp) {
            synchronized (VoiceManager.this) {
                JsonObject obj = signal("answer");
                obj.addProperty("sdp", sdp);
                send.accept(obj);
            }
        }
    }

    synchronized void receive(String type, JsonObject obj) {
        // A fast rejoin must not consume the previous call's state, errors or leave.
        if (pendingLeaves > 0) {
            if ("voice_left".equals(type) && "left".equals(obj.get("reason").getAsString())) pendingLeaves--;
            return;
        }
        if (media == null) return;
        if ("voice_left".equals(type)) {
            disconnected(obj.get("reason").getAsString());
        } else if ("voice_error".equals(type)) {
            String code = obj.get("code").getAsString();
            if (current == null || "not_joined".equals(code)) disconnected(code);
            else media.error(code);
        } else if ("voice_state".equals(type)) {
            if (obj.get("guildId").getAsLong() != guild) return;
            List<Participant> participants = new ArrayList<>();
            for (JsonElement value : obj.getAsJsonArray("participants")) {
                participants.add(new Participant(value.getAsJsonObject()));
            }
            List<Participant> roster = Collections.unmodifiableList(participants);
            String epoch = obj.get("epoch").getAsString();
            if (current == null || !current.epoch.equals(epoch)) {
                if (current != null) {
                    current = null;
                    media.reset();
                }
                current = new Session(epoch);
                media.start(current, UUID.fromString(obj.get("self").getAsString()), roster);
                if (media != null) media.muted(muted);
            } else {
                media.state(roster);
            }
        } else if (current != null && obj.has("epoch") && current.epoch.equals(obj.get("epoch").getAsString())) {
            switch (type) {
                case "voice_mls":
                    media.mls(UUID.fromString(obj.get("sender").getAsString()),
                            Base64.getDecoder().decode(obj.get("payload").getAsString()));
                    break;
                case "voice_answer":
                    media.answer(obj.get("sdp").getAsString());
                    break;
                case "voice_offer":
                    media.offer(UUID.fromString(obj.get("target").getAsString()),
                            obj.get("mid").getAsString(), obj.get("sdp").getAsString());
                    break;
                case "voice_subscription_failed":
                    media.subscriptionFailed(UUID.fromString(obj.get("target").getAsString()),
                            obj.get("retryable").getAsBoolean(), obj.get("uncertain").getAsBoolean());
                    break;
                case "voice_negotiated":
                    media.negotiated();
                    break;
            }
        }
    }
}
