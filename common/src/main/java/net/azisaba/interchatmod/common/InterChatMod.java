package net.azisaba.interchatmod.common;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.azisaba.interchatmod.common.config.ModConfigAccessor;
import net.azisaba.interchatmod.common.entity.Actor;
import net.azisaba.interchatmod.common.model.Guild;
import net.azisaba.interchatmod.common.model.GuildMember;
import net.azisaba.interchatmod.common.util.ByteStreams;
import net.azisaba.interchatmod.common.util.LibraryLoader;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLSocketFactory;
import org.java_websocket.exceptions.WebsocketNotConnectedException;

public abstract class InterChatMod {
    protected static final Logger LOGGER = LoggerFactory.getLogger("InterChatMod");
    private boolean initialized = false;
    protected final @NotNull Timer timer = new Timer("InterChatMod Timer", true);
    protected final @NotNull List<@NotNull String> knownPlayers = new ArrayList<>();
    protected final @NotNull Set<@NotNull Guild> guilds = Collections.synchronizedSet(new HashSet<>());
    protected final @NotNull Map<@NotNull Long, @NotNull Set<@NotNull GuildMember>> guildMembers = new ConcurrentHashMap<>();
    protected final @NotNull Map<@NotNull String, @NotNull File> screenshots = new ConcurrentHashMap<>();
    protected volatile @Nullable AbstractWebSocketChatClient client;

    public abstract @NotNull ModConfigAccessor getConfig();

    public abstract @NotNull Actor adaptActor(@NotNull Object actor);

    public @NotNull SuggestionProvider<Object> adaptSuggestionProvider(@NotNull SuggestionProvider<Object> provider) {
        return provider;
    }

    public abstract void execute(@NotNull Runnable runnable);

    public abstract void confirmGuildDeletion(@NotNull String guildName, @NotNull Runnable onConfirm);

    public abstract @NotNull AbstractWebSocketChatClient createWebSocketChatClient(@NotNull URI uri);

    protected abstract @Nullable String credential(String host) throws IOException;

    public abstract void accessRejected(String token);

    public @NotNull Optional<VoiceManager.Media> createMedia() {
        return Optional.empty();
    }

    public String apiPath(String route) {
        return "/v1/" + route;
    }

    protected @Nullable SSLSocketFactory tlsSocketFactory(String host) throws IOException {
        return null;
    }

    private HttpURLConnection openRequest(String route) throws IOException {
        return openRequest(getConfig().getEffectiveApiHost(), route);
    }

    private HttpURLConnection openRequest(String host, String route) throws IOException {
        String token = credential(host);
        if (token == null) throw new IOException("InterChat account is not linked");
        String url = "https://" + host + apiPath(route);
        HttpsURLConnection connection = (HttpsURLConnection) new URL(url).openConnection();
        SSLSocketFactory tls = tlsSocketFactory(host);
        if (tls != null) connection.setSSLSocketFactory(tls);
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(10_000);
        connection.setReadTimeout(15_000);
        connection.setRequestProperty("Authorization", "Bearer " + token);
        return connection;
    }

    public void initialize() {
        if (initialized) throw new IllegalStateException("Already initialized");
        initialized = true;

        timer.schedule(new TimerTask() {
            @Override
            public void run() {
                getLogger().info("Attempting to download WebRTC library");
                LibraryLoader.downloadWebRTC(InterChatMod.this);
            }
        }, 1);

        timer.schedule(new TimerTask() {
            @Override
            public void run() {
                refreshGuilds();
            }
        }, 1000 * 10, 1000 * 30);

        reconnect();
    }

    void scheduleGuildRefresh(AbstractWebSocketChatClient stream) {
        timer.schedule(new TimerTask() {
            @Override
            public void run() {
                if (isCurrentStream(stream)) refreshGuilds();
            }
        }, 0);
    }

    private void refreshGuilds() {
        try {
            String token = credential(getConfig().getEffectiveApiHost());
            if (token == null || token.isEmpty()) return;
            Gson gson = new Gson();
            JsonArray arr = gson.fromJson(makeRequest("guilds/list"), JsonArray.class);
            Set<Guild> localGuilds = Guild.getGuildsFromArray(arr);
            getGuilds().clear();
            getGuilds().addAll(localGuilds);
            for (Guild guild : localGuilds) {
                JsonArray membersArray = gson.fromJson(makeRequest("guilds/" + guild.id() + "/members"), JsonArray.class);
                guildMembers.put(guild.id(), GuildMember.getGuildMembersFromArray(membersArray));
            }
            for (Set<GuildMember> memberSet : guildMembers.values()) {
                for (GuildMember member : memberSet) {
                    getKnownPlayers().add(member.name());
                }
            }
        } catch (Exception e) {
            getLogger().error("Failed to fetch guild list", e);
        }
    }

    protected @NotNull String makeRequest(String path) throws IOException {
        return makeRequest(getConfig().getEffectiveApiHost(), path);
    }

    private @NotNull String makeRequest(String host, String path) throws IOException {
        HttpURLConnection connection = openRequest(host, path);
        try (java.io.InputStream input = connection.getInputStream()) {
            return ByteStreams.readString(input, StandardCharsets.UTF_8);
        } finally {
            connection.disconnect();
        }
    }

    public void reconnect() {
        try {
            closeStream();
            String host = getConfig().getEffectiveApiHost();
            String token = credential(host);
            if (token == null) return;
            getLogger().info("Attempting to connect to the server");
            URI uri = new URI("wss://" + host + apiPath("stream") + "?server=dummy&translatable=1");
            client = createWebSocketChatClient(uri);
            SSLSocketFactory tls = tlsSocketFactory(host);
            if (tls != null) client.setSocketFactory(tls);
            client.setAccessToken(token);
            client.connect();
        } catch (Exception e) {
            getLogger().error("Failed to establish WebSocket session", e);
        }
    }

    protected void closeStream() {
        AbstractWebSocketChatClient previous = client;
        client = null;
        if (previous != null) {
            previous.voice().disconnected("disconnected");
            previous.close();
        }
    }

    public boolean isCurrentStream(AbstractWebSocketChatClient stream) {
        return client == stream;
    }

    public void lookupGuildForDeletion(AbstractWebSocketChatClient stream, long guildId, Consumer<@Nullable Guild> result) {
        timer.schedule(new TimerTask() {
            @Override
            public void run() {
                Guild target = null;
                if (isCurrentStream(stream)) {
                    try {
                        String host = stream.getURI().getRawAuthority();
                        JsonArray response = new Gson().fromJson(makeRequest(host, "guilds/list"), JsonArray.class);
                        target = Guild.getGuildsFromArray(response).stream()
                                .filter(guild -> guild.id() == guildId && !guild.deleted())
                                .findFirst().orElse(null);
                    } catch (Exception e) {
                        getLogger().error("Failed to look up the guild to confirm deletion", e);
                    }
                }
                Guild guild = target;
                execute(() -> result.accept(guild));
            }
        }, 0);
    }

    /**
     * Uploads an image to the InterChat server and returns the URL.
     * @param data Image data
     * @return Image URL
     * @throws IOException If an I/O error occurs
     */
    public @NotNull String uploadImage(byte @NotNull [] data) throws IOException {
        HttpURLConnection connection = openRequest("upload_image");
        connection.setDoOutput(true);
        connection.setRequestMethod("POST");
        connection.setRequestProperty("Content-Type", "image/png");
        try {
            try (java.io.OutputStream output = connection.getOutputStream()) {
                output.write(data);
            }
            try (java.io.InputStream input = connection.getInputStream()) {
                return ByteStreams.readString(input, StandardCharsets.UTF_8);
            }
        } finally {
            connection.disconnect();
        }
    }

    public @NotNull Logger getLogger() {
        return LOGGER;
    }

    public @NotNull List<@NotNull String> getKnownPlayers() {
        return knownPlayers;
    }

    public @NotNull Set<@NotNull Guild> getGuilds() {
        return guilds;
    }

    public @NotNull Map<@NotNull Long, @NotNull Set<@NotNull GuildMember>> getGuildMembers() {
        return guildMembers;
    }

    public @NotNull Map<@NotNull String, @NotNull File> getScreenshots() {
        return screenshots;
    }

    public @NotNull Timer getTimer() {
        return timer;
    }

    public @NotNull AbstractWebSocketChatClient getWebSocketChatClient() {
        AbstractWebSocketChatClient stream = client;
        if (stream == null || !stream.isReady()) throw new WebsocketNotConnectedException();
        return stream;
    }
}
