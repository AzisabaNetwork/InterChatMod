package net.azisaba.interchatmod.common;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.net.URI;
import java.util.TimerTask;
import java.util.function.Consumer;

public abstract class AbstractWebSocketChatClient extends WebSocketClient {
    protected final InterChatMod mod;
    protected final LegacyComponentSerializer legacyComponentSerializer =
            LegacyComponentSerializer.builder().extractUrls().character('§').build();
    protected final Gson gson = new Gson();
    private volatile long selectedGuild = -1;
    private String accessToken;
    private volatile boolean authenticated;
    private final VoiceManager voice;

    public VoiceManager voice() {
        return voice;
    }

    void setAccessToken(String token) {
        accessToken = token;
    }

    public boolean isReady() {
        return isOpen() && authenticated;
    }

    public AbstractWebSocketChatClient(@NotNull InterChatMod mod, @NotNull URI uri) {
        super(uri);
        this.mod = mod;
        this.voice = new VoiceManager(packet -> {
            if (!isReady() || !mod.isCurrentStream(this)) throw new IllegalStateException("Stream not ready");
            send(gson.toJson(packet));
        });
    }

    protected final void sendMessage(String message) {
        sendMessage(legacyComponentSerializer.deserialize(message));
    }

    protected void sendMessage(Component component) {
        sendJsonMessage(GsonComponentSerializer.gson().serialize(component));
    }

    protected void sendJsonMessage(String json) {
        throw new RuntimeException("Implementation must override sendJsonMessage or sendMessage(Component) method");
    }

    protected abstract boolean isInAzisaba();

    protected abstract void trySwitch();

    protected void scheduleReconnect() {
        Consumer<Integer> schedule = delay -> mod.getTimer().schedule(new TimerTask() {
            @Override
            public void run() {
                if (mod.isCurrentStream(AbstractWebSocketChatClient.this)) {
                    mod.reconnect();
                }
            }
        }, delay);
        schedule.accept(500);
        schedule.accept(1000);
        schedule.accept(2000);
        schedule.accept(4000);
        schedule.accept(8000);
        schedule.accept(16000);
        schedule.accept(32000);
    }

    @Override
    public void onOpen(ServerHandshake handshakedata) {
        JsonObject packet = createPacket("auth");
        packet.addProperty("access_token", accessToken);
        send(gson.toJson(packet));
    }

    @Override
    public void onMessage(String message) {
        JsonObject obj = gson.fromJson(message, JsonObject.class);
        if (!obj.has("type")) return;
        String type = obj.get("type").getAsString();
        if (type.startsWith("voice_")) {
            if (mod.isCurrentStream(this)) voice.receive(type, obj);
            return;
        }
        if (type.equals("message") && !isInAzisaba()) {
            sendMessage(obj.get("message").getAsString());
        }
        if (type.equals("component") && !isInAzisaba()) {
            sendMessage(GsonComponentSerializer.gson().deserialize(obj.get("message").getAsString()));
        }
        if (type.equals("feedback")) {
            sendMessage(GsonComponentSerializer.gson().deserialize(obj.get("json").getAsString()));
        }
        if (type.equals("error_message")) {
            JsonElement json = obj.get("json");
            Component error = json == null || json.isJsonNull()
                    ? Component.text(obj.get("message").getAsString())
                    : GsonComponentSerializer.gson().deserialize(json.getAsString());
            sendMessage(Component.translatable("generic.error_from_server", error).color(NamedTextColor.RED));
        }
        if (type.equals("guild")) {
            if (!mod.isCurrentStream(this)) return;
            long guildId = obj.get("guildId").getAsLong();
            long previousGuild = selectedGuild;
            selectedGuild = guildId;
            if (!authenticated) {
                authenticated = true;
                trySwitch();
                sendMessage(Component.translatable("generic.connected"));
            } else if (guildId != previousGuild && guildId != -1
                    && mod.getGuilds().stream().noneMatch(guild -> guild.id() == guildId)) {
                mod.scheduleGuildRefresh(this);
            }
        }
        if (type.equals("guild_deleted") && mod.isCurrentStream(this)) {
            long guildId = obj.get("guildId").getAsLong();
            boolean wasSelected = selectedGuild == guildId;
            if (wasSelected) selectedGuild = -1;
            boolean removedGuild = mod.getGuilds().removeIf(guild -> guild.id() == guildId);
            boolean removedMembers = mod.getGuildMembers().remove(guildId) != null;
            if (wasSelected || removedGuild || removedMembers) mod.scheduleGuildRefresh(this);
        }
    }

    @Override
    public void onClose(int code, String reason, boolean remote) {
        mod.getLogger().warn("Disconnected from WebSocket: code={}, reason={}, remote={}", code, reason, remote);
        authenticated = false;
        voice.disconnected("disconnected");
        if (!mod.isCurrentStream(this)) return;
        if (code == 1008 || "Failed to authenticate you.".equals(reason)) {
            mod.accessRejected(accessToken);
        }
        scheduleReconnect();
    }

    @Override
    public void onError(Exception ex) {
        mod.getLogger().error("WebSocket error", ex);
    }

    public long getSelectedGuild() {
        return selectedGuild;
    }

    protected final @NotNull JsonObject createPacket(String type) {
        JsonObject obj = new JsonObject();
        obj.addProperty("type", type);
        return obj;
    }

    public void switchServer(String server) {
        JsonObject obj = createPacket("switch_server");
        obj.addProperty("server", server);
        send(gson.toJson(obj));
    }

    public void selectGuild(long id) {
        JsonObject obj = createPacket("select");
        obj.addProperty("guildId", id);
        send(gson.toJson(obj));
    }

    public void createGuild(@NotNull String name) {
        JsonObject obj = createPacket("create");
        obj.addProperty("name", name);
        send(gson.toJson(obj));
    }

    public void deleteGuild(long guildId) {
        JsonObject obj = createPacket("delete");
        obj.addProperty("guildId", guildId);
        send(gson.toJson(obj));
    }

    public void sendMessageToGuild(@Nullable Long guildId, String message) {
        JsonObject obj = createPacket("message");
        obj.add("guildId", guildId == null ? JsonNull.INSTANCE : new JsonPrimitive(guildId));
        obj.addProperty("message", message);
        send(gson.toJson(obj));
    }

    public void invite(String player) {
        JsonObject obj = createPacket("invite");
        obj.addProperty("player", player);
        send(gson.toJson(obj));
    }

    public void respondInvite(String guildName, boolean accept) {
        JsonObject obj = createPacket("respond_invite");
        obj.addProperty("guildName", guildName);
        obj.addProperty("accept", accept);
        send(gson.toJson(obj));
    }

    public void nick(@Nullable String nickname) {
        JsonObject obj = createPacket("nick");
        obj.addProperty("nickname", nickname);
        send(gson.toJson(obj));
    }

    public void toggleTranslate(boolean doTranslate) {
        JsonObject obj = createPacket("toggle_translate");
        obj.addProperty("doTranslate", doTranslate);
        send(gson.toJson(obj));
    }

    public void role(@NotNull String member, @NotNull String role) {
        JsonObject obj = createPacket("role");
        obj.addProperty("member", member);
        obj.addProperty("role", role);
        send(gson.toJson(obj));
    }

    public void block(@NotNull String player) {
        JsonObject obj = createPacket("block");
        obj.addProperty("player", player);
        send(gson.toJson(obj));
    }

    public void unblock(@NotNull String player) {
        JsonObject obj = createPacket("unblock");
        obj.addProperty("player", player);
        send(gson.toJson(obj));
    }

    public void tell(@NotNull String player, @NotNull String message) {
        JsonObject obj = createPacket("tell");
        obj.addProperty("player", player);
        obj.addProperty("message", message);
        send(gson.toJson(obj));
    }

    public void toggleInvites() {
        send(gson.toJson(createPacket("toggle_invites")));
    }

    public void hideGuild() {
        send(gson.toJson(createPacket("hide_guild")));
    }

    public void hideAll(@NotNull String duration) {
        JsonObject obj = createPacket("hide_all");
        obj.addProperty("duration", duration);
        send(gson.toJson(obj));
    }

    public void format(@NotNull String format) {
        JsonObject obj = createPacket("format");
        obj.addProperty("format", format);
        send(gson.toJson(obj));
    }
}
