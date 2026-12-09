package net.azisaba.interchatmod.common;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.net.URI;
import java.io.InputStream;
import java.io.OutputStream;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLSocketFactory;
import net.azisaba.interchatmod.common.util.ByteStreams;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.UUID;

public final class InterChatSession {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Base64.Encoder BASE64 = Base64.getUrlEncoder().withoutPadding();

    private final URI origin;
    private final SSLSocketFactory tls;
    private final UUID player;
    private final Path refreshFile;
    private final Path lockFile;
    private @Nullable String accessToken;
    private long accessExpiresAt;

    public InterChatSession(String host, UUID player, Path directory, @Nullable SSLSocketFactory tls) throws IOException {
        this.tls = tls;
        this.player = player;
        origin = URI.create("https://" + host);
        if (origin.getHost() == null || !host.equals(origin.getRawAuthority()) || origin.getUserInfo() != null) {
            throw new IllegalArgumentException("Invalid InterChat API host");
        }
        Files.createDirectories(directory);
        String scope = BASE64.encodeToString(hash(origin.toString()));
        refreshFile = directory.resolve(player + "_" + scope + ".token");
        lockFile = refreshFile.resolveSibling(refreshFile.getFileName() + ".lock");
    }

    public static final class Request {
        private final String id;
        private final String verifier;
        private final long expiresAt;

        private Request(String id, String verifier, long expiresAt) {
            this.id = id;
            this.verifier = verifier;
            this.expiresAt = expiresAt;
        }

        public String id() {
            return id;
        }

        public long expiresAt() {
            return expiresAt;
        }
    }


    public Request begin() throws IOException {
        byte[] random = new byte[32];
        RANDOM.nextBytes(random);
        String verifier = BASE64.encodeToString(random);
        JsonObject body = new JsonObject();
        body.addProperty("minecraft_uuid", player.toString());
        body.addProperty("code_challenge", BASE64.encodeToString(hash(verifier)));
        body.addProperty("code_challenge_method", "S256");
        long started = System.currentTimeMillis();
        JsonObject result = post("verification-requests", body, 201);
        return new Request(token(result, "request_id"), verifier, expiry(result, started));
    }

    public synchronized void exchange(Request request, String code) throws IOException {
        JsonObject body = new JsonObject();
        body.addProperty("request_id", request.id());
        body.addProperty("code_verifier", request.verifier);
        body.addProperty("exchange_code", code);
        try (FileChannel channel = openLockFile(); FileLock lock = acquireLock(channel)) {
            long started = System.currentTimeMillis();
            saveTokens(post("token/exchange", body, 200), started);
        }
    }

    public synchronized @Nullable String accessToken() throws IOException {
        if (accessToken != null && System.currentTimeMillis() < accessExpiresAt) return accessToken;
        if (!Files.exists(refreshFile)) return null;
        try (FileChannel channel = openLockFile(); FileLock lock = acquireLock(channel)) {
            if (!Files.exists(refreshFile)) return null;
            String refresh = new String(Files.readAllBytes(refreshFile), StandardCharsets.US_ASCII);
            // Remove the old credential before sending it, including across a crash or a lost response.
            Files.delete(refreshFile);
            JsonObject body = new JsonObject();
            body.addProperty("refresh_token", refresh);
            long started = System.currentTimeMillis();
            saveTokens(post("token/refresh", body, 200), started);
            return accessToken;
        }
    }

    public synchronized void invalidateAccess(String rejectedToken) {
        if (rejectedToken.equals(accessToken)) accessExpiresAt = 0;
    }

    public synchronized void revoke() throws IOException {
        accessToken = null;
        try (FileChannel channel = openLockFile(); FileLock lock = acquireLock(channel)) {
            if (!Files.exists(refreshFile)) return;
            JsonObject body = new JsonObject();
            body.addProperty("refresh_token", new String(Files.readAllBytes(refreshFile), StandardCharsets.US_ASCII));
            post("token/revoke", body, 204);
            Files.delete(refreshFile);
        }
    }

    private FileChannel openLockFile() throws IOException {
        return FileChannel.open(lockFile, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
    }

    private static FileLock acquireLock(FileChannel channel) throws IOException {
        FileLock lock = channel.tryLock();
        if (lock == null) throw new IOException("InterChat session is in use by another client");
        return lock;
    }

    private void saveTokens(JsonObject response, long started) throws IOException {
        if (!player.toString().equals(response.get("minecraft_uuid").getAsString())
                || !"Bearer".equals(response.get("token_type").getAsString())) {
            throw new IOException("Invalid InterChat token response");
        }
        String access = token(response, "access_token");
        String refresh = token(response, "refresh_token");
        long expiresAt = expiry(response, started) - 5_000;
        Path staged = Files.createTempFile(refreshFile.getParent(), "interchat-", ".tmp");
        try {
            Files.write(staged, refresh.getBytes(StandardCharsets.US_ASCII));
            Files.move(staged, refreshFile, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(staged);
        }
        accessToken = access;
        accessExpiresAt = expiresAt;
    }

    private JsonObject post(String route, JsonObject body, int expected) throws IOException {
        HttpsURLConnection connection = (HttpsURLConnection) origin.resolve("/v1/auth/" + route).toURL().openConnection();
        if (tls != null) connection.setSSLSocketFactory(tls);
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(10_000);
        connection.setReadTimeout(15_000);
        connection.setRequestMethod("POST");
        connection.setRequestProperty("Content-Type", "application/json");
        connection.setDoOutput(true);
        byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
        connection.setFixedLengthStreamingMode(bytes.length);
        try {
            try (OutputStream output = connection.getOutputStream()) {
                output.write(bytes);
            }
            int status = connection.getResponseCode();
            if (status != expected) throw new IOException("InterChat auth returned HTTP " + status);
            if (expected == 204) return new JsonObject();
            try (InputStream input = connection.getInputStream()) {
                return new JsonParser().parse(ByteStreams.readString(input, StandardCharsets.UTF_8)).getAsJsonObject();
            }
        } finally {
            connection.disconnect();
        }
    }

    public static boolean isToken(String value) {
        return value.matches("[A-Za-z0-9_-]{43}");
    }

    private static String token(JsonObject object, String key) throws IOException {
        String value = object.get(key).getAsString();
        if (!isToken(value)) throw new IOException("Invalid InterChat credential");
        return value;
    }

    private static long expiry(JsonObject response, long started) throws IOException {
        int seconds = response.get("expires_in").getAsInt();
        if (seconds <= 0) throw new IOException("Expired InterChat response");
        return started + seconds * 1000L;
    }

    private static byte[] hash(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.US_ASCII));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
