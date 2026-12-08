package net.azisaba.interchatmod.common;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import net.azisaba.interchatmod.common.config.ModConfigAccessor;
import net.azisaba.interchatmod.common.entity.Actor;
import net.azisaba.interchatmod.common.model.Guild;
import net.azisaba.interchatmod.common.model.GuildMember;
import net.azisaba.interchatmod.common.util.ByteStreams;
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
import org.java_websocket.exceptions.WebsocketNotConnectedException;

public abstract class InterChatMod {
    protected static final Logger LOGGER = LoggerFactory.getLogger("InterChatMod");
    private boolean initialized = false;
    protected final @NotNull Timer timer = new Timer(true);
    protected final @NotNull List<@NotNull String> knownPlayers = new ArrayList<>();
    protected final @NotNull Set<@NotNull Guild> guilds = Collections.synchronizedSet(new HashSet<>());
    protected final @NotNull Map<@NotNull Long, @NotNull Set<@NotNull GuildMember>> guildMembers = new ConcurrentHashMap<>();
    protected final @NotNull Map<@NotNull String, @NotNull File> screenshots = new ConcurrentHashMap<>();
    protected volatile @Nullable AbstractWebSocketChatClient client;

    public abstract @NotNull ModConfigAccessor getConfig();

    public abstract @NotNull Actor adaptActor(@NotNull Object actor);

    public abstract void execute(@NotNull Runnable runnable);

    public abstract @NotNull AbstractWebSocketChatClient createWebSocketChatClient(@NotNull URI uri);

    public boolean supportsSecureConnection() {
        return true;
    }

    public boolean usesAccessTokens() {
        return false;
    }

    protected @Nullable String credential(String host) throws IOException {
        return getConfig().getApiKey();
    }

    public void accessRejected(String token) {
    }

    public String apiPath(String route) {
        return (usesAccessTokens() ? "/v1/" : "/interchat/") + route;
    }

    private HttpURLConnection openRequest(String route) throws IOException {
        String host = getConfig().getEffectiveApiHost();
        String token = credential(host);
        if (token == null) throw new IOException("InterChat account is not linked");
        String protocol = supportsSecureConnection() ? "https" : "http";
        String url = protocol + "://" + host + apiPath(route);
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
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
        }, 1000 * 30, 1000 * 30);

        reconnect();
    }

    protected @NotNull String makeRequest(String path) throws IOException {
        HttpURLConnection connection = openRequest(path);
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
            String token = usesAccessTokens() ? credential(host) : null;
            if (usesAccessTokens() && token == null) return;
            System.out.println("Attempting to connect to the server");
            // it has to be insecure url, java 8 does not have a required ssl certificate,
            // and we had to disable Automatic HTTPS Rewrites on Cloudflare settings :<
            String protocol = supportsSecureConnection() ? "wss" : "ws";
            URI uri = new URI(protocol + "://" + host + apiPath("stream") + "?server=dummy");
            client = createWebSocketChatClient(uri);
            if (usesAccessTokens()) {
                client.setAccessToken(token);
                client.connect();
            } else {
                client.connectBlocking();
            }
        } catch (Exception e) {
            getLogger().error("Failed to establish WebSocket session", e);
        }
    }

    protected void closeStream() {
        AbstractWebSocketChatClient previous = client;
        client = null;
        if (previous != null) previous.close();
    }

    public boolean isCurrentStream(AbstractWebSocketChatClient stream) {
        return client == stream;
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
        if (usesAccessTokens() && (stream == null || !stream.isReady())) throw new WebsocketNotConnectedException();
        return Objects.requireNonNull(stream);
    }
}
