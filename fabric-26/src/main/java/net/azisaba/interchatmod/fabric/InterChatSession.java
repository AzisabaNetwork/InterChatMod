package net.azisaba.interchatmod.fabric;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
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
import java.time.Duration;
import java.util.Base64;
import java.util.UUID;

final class InterChatSession {
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10)).build();
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Base64.Encoder BASE64 = Base64.getUrlEncoder().withoutPadding();

    private final URI origin;
    private final UUID player;
    private final Path refreshFile;
    private final Path lockFile;
    private @Nullable String accessToken;
    private long accessExpiresAt;

    InterChatSession(String host, UUID player, Path directory) throws IOException {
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

    record Request(String id, String verifier, long expiresAt) {
        @Override
        public String toString() {
            return "InterChat verification request";
        }
    }

    Request begin() throws IOException, InterruptedException {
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

    synchronized void exchange(Request request, String code) throws IOException, InterruptedException {
        JsonObject body = new JsonObject();
        body.addProperty("request_id", request.id());
        body.addProperty("code_verifier", request.verifier());
        body.addProperty("exchange_code", code);
        try (FileChannel channel = openLockFile(); FileLock lock = acquireLock(channel)) {
            long started = System.currentTimeMillis();
            saveTokens(post("token/exchange", body, 200), started);
        }
    }

    synchronized @Nullable String accessToken() throws IOException, InterruptedException {
        if (accessToken != null && System.currentTimeMillis() < accessExpiresAt) return accessToken;
        if (!Files.exists(refreshFile)) return null;
        try (FileChannel channel = openLockFile(); FileLock lock = acquireLock(channel)) {
            if (!Files.exists(refreshFile)) return null;
            String refresh = Files.readString(refreshFile);
            // Remove the old credential before sending it, including across a crash or a lost response.
            Files.delete(refreshFile);
            JsonObject body = new JsonObject();
            body.addProperty("refresh_token", refresh);
            long started = System.currentTimeMillis();
            saveTokens(post("token/refresh", body, 200), started);
            return accessToken;
        }
    }

    synchronized void invalidateAccess(String rejectedToken) {
        if (rejectedToken.equals(accessToken)) accessExpiresAt = 0;
    }

    synchronized void revoke() throws IOException, InterruptedException {
        accessToken = null;
        try (FileChannel channel = openLockFile(); FileLock lock = acquireLock(channel)) {
            if (!Files.exists(refreshFile)) return;
            JsonObject body = new JsonObject();
            body.addProperty("refresh_token", Files.readString(refreshFile));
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
            Files.writeString(staged, refresh);
            Files.move(staged, refreshFile, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(staged);
        }
        accessToken = access;
        accessExpiresAt = expiresAt;
    }

    private JsonObject post(String route, JsonObject body, int expected) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(origin.resolve("/v1/auth/" + route))
                .timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
        HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != expected) {
            throw new IOException("InterChat auth returned HTTP " + response.statusCode());
        }
        return expected == 204 ? new JsonObject() : JsonParser.parseString(response.body()).getAsJsonObject();
    }

    static boolean isToken(String value) {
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
