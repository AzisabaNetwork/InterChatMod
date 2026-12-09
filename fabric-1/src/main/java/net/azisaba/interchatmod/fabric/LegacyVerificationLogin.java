package net.azisaba.interchatmod.fabric;

import net.azisaba.interchatmod.common.AuthenticatedInterChatMod.VerificationFailure;
import net.azisaba.interchatmod.common.InterChatSession;
import net.minecraft.client.MinecraftClient;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.Text;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

final class LegacyVerificationLogin {
    private static final String APPROVED = "interchat.verify.approved.v1";
    private static final String FAILED = "interchat.verify.failed.v1";
    private static final String MOD_REQUIRED = "Connect using the InterChat verification flow.";
    private static final String RATE_LIMITED = "You are logging in too fast, try again later.";

    private final InterChatSession.Request request;
    private final CompletableFuture<String> result = new CompletableFuture<>();
    private volatile boolean answered;
    private volatile boolean authenticating;

    private LegacyVerificationLogin(InterChatSession.Request request) {
        this.request = request;
    }

    static String run(MinecraftClient client, String address, InterChatSession.Request request) throws Exception {
        LegacyVerificationLogin verification = new LegacyVerificationLogin(request);
        ClientConnection connection = VerificationHandshake.connect(client, address, verification);
        try {
            long deadline = Math.min(request.expiresAt(), System.currentTimeMillis() + 30_000);
            while (!verification.result.isDone() && connection.isOpen() && System.currentTimeMillis() < deadline) {
                try {
                    return verification.result.get(50, TimeUnit.MILLISECONDS);
                } catch (TimeoutException ignored) {
                    // A closed channel can have no disconnect packet.
                } catch (ExecutionException e) {
                    throw (VerificationFailure) e.getCause();
                }
            }
            if (!verification.result.isDone()) {
                if (connection.isOpen()) verification.fail("timeout");
                else verification.closed(connection);
            }
            try {
                return verification.result.get();
            } catch (ExecutionException e) {
                throw (VerificationFailure) e.getCause();
            }
        } finally {
            connection.disconnect(LegacyMinecraft.text("interchat.auth.failed"));
        }
    }

    byte[] answer(PacketByteBuf payload) {
        if (answered || authenticating || payload.readableBytes() != 1 || payload.readByte() != 1
                || System.currentTimeMillis() >= request.expiresAt()) return null;
        answered = true;
        byte[] id = request.id().getBytes(StandardCharsets.US_ASCII);
        byte[] response = new byte[1 + id.length];
        response[0] = 1;
        System.arraycopy(id, 0, response, 1, id.length);
        return response;
    }

    boolean authenticate(boolean online) {
        if (!answered || !online || authenticating) {
            fail(answered ? "offline_proxy" : "missing_query");
            return false;
        }
        authenticating = true;
        return true;
    }

    void receiveDisconnect(ClientConnection connection, Text reason) {
        String key = LegacyMinecraft.translationKey(reason);
        if (APPROVED.equals(key)) {
            if (answered && authenticating && connection.isEncrypted()) {
                Object[] args = LegacyMinecraft.translationArgs(reason);
                if (args.length == 1) {
                    Object arg = args[0];
                    String code = arg instanceof Text ? ((Text) arg).getString() : arg instanceof String ? (String) arg : "";
                    if (InterChatSession.isToken(code)) result.complete(code);
                }
            }
            fail("invalid_approval");
        } else if (FAILED.equals(key)) {
            fail("approval_denied");
        } else if (key == null && MOD_REQUIRED.equals(reason.getString())) {
            fail("query_rejected");
        } else if (key == null && RATE_LIMITED.equals(reason.getString())) {
            fail("rate_limited");
        } else {
            closed(connection);
        }
    }

    void closed(ClientConnection connection) {
        if (connection.isEncrypted()) fail("before_approval");
        else if (authenticating) fail("minecraft_session");
        else if (answered) fail("after_query");
        else fail("missing_query");
    }

    private void fail(String reason) {
        result.completeExceptionally(new VerificationFailure(reason));
    }
}
