package net.azisaba.interchatmod.fabric;

import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.client.networking.v1.ClientLoginNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientHandshakePacketListenerImpl;
import net.minecraft.client.multiplayer.LevelLoadTracker;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.multiplayer.resolver.ServerNameResolver;
import net.minecraft.network.Connection;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.cookie.ClientboundCookieRequestPacket;
import net.minecraft.network.protocol.login.*;
import net.minecraft.resources.Identifier;
import net.minecraft.server.network.EventLoopGroupHolder;

import javax.crypto.Cipher;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.TimeUnit;

public final class VerificationLogin {
    public static final Identifier CHANNEL = Identifier.fromNamespaceAndPath("interchat", "verify");
    private static final String APPROVED = "interchat.verify.approved.v1";
    private static final String FAILED = "interchat.verify.failed.v1";
    private static final String MOD_REQUIRED = "Connect using the InterChat verification flow.";
    private static final Component CLOSED = Component.translatable("interchat.auth.failed");

    private VerificationLogin() {}

    static final class LoginFailure extends IOException {
        final String translationKey;

        LoginFailure(String reason) {
            super(reason);
            translationKey = "interchat.auth.login." + reason;
        }
    }

    static void registerReceiver() {
        ClientLoginNetworking.registerGlobalReceiver(CHANNEL, (client, listener, payload, callbacks) -> {
            FriendlyByteBuf response = listener instanceof Listener verification ? verification.answer(payload) : null;
            return CompletableFuture.completedFuture(response);
        });
    }

    static String run(Minecraft minecraft, String host, InterChatSession.Request request) throws Exception {
        ServerAddress address = ServerAddress.parseString(host);
        var resolved = ServerNameResolver.DEFAULT.resolveAddress(address).orElseThrow(
                () -> new IOException("InterChat verification address unavailable"));
        var result = new CompletableFuture<String>();
        var connection = new VerificationConnection();
        var connect = Connection.connect(resolved.asInetSocketAddress(), EventLoopGroupHolder.remote(false), connection);
        try {
            if (!connect.await(10, TimeUnit.SECONDS) || !connect.isSuccess()) {
                throw new IOException("InterChat verification connection failed");
            }
            Listener listener = new Listener(minecraft, connection, request, result);
            connect.channel().closeFuture().addListener(future -> listener.reportClosure());
            connection.initiateServerboundPlayConnection(address.getHost(), address.getPort(),
                    listener);
            var user = minecraft.getUser();
            connection.send(new ServerboundHelloPacket(user.getName(), user.getProfileId()));
            long remaining = request.expiresAt() - System.currentTimeMillis();
            try {
                return result.get(Math.min(remaining, 30_000), TimeUnit.MILLISECONDS);
            } catch (java.util.concurrent.ExecutionException e) {
                if (e.getCause() instanceof LoginFailure failure) throw failure;
                throw e;
            } catch (TimeoutException e) {
                throw new LoginFailure("timeout");
            }
        } finally {
            connect.channel().close();
        }
    }

    private static final class VerificationConnection extends Connection {
        private volatile boolean encrypted;

        private VerificationConnection() {
            super(PacketFlow.CLIENTBOUND);
        }

        @Override
        public void setEncryptionKey(Cipher decrypt, Cipher encrypt) {
            super.setEncryptionKey(decrypt, encrypt);
            encrypted = true;
        }
    }

    private static final class Listener extends ClientHandshakePacketListenerImpl {
        private final VerificationConnection connection;
        private final InterChatSession.Request request;
        private final CompletableFuture<String> result;
        private boolean answered;
        private boolean authenticating;

        private Listener(Minecraft minecraft, VerificationConnection connection, InterChatSession.Request request,
                         CompletableFuture<String> result) {
            super(connection, minecraft, null, null, false, null, status -> {}, new LevelLoadTracker(), null);
            this.connection = connection;
            this.request = request;
            this.result = result;
        }

        private FriendlyByteBuf answer(FriendlyByteBuf payload) {
            if (answered || connection.encrypted || payload.readableBytes() != 1 || payload.readByte() != 1
                    || System.currentTimeMillis() >= request.expiresAt()) return null;
            answered = true;
            byte[] id = request.id().getBytes(StandardCharsets.US_ASCII);
            FriendlyByteBuf response = new FriendlyByteBuf(Unpooled.buffer(1 + id.length));
            response.writeByte(1);
            response.writeBytes(id);
            return response;
        }

        @Override
        public void handleHello(ClientboundHelloPacket packet) {
            if (answered && packet.shouldAuthenticate()) {
                authenticating = true;
                super.handleHello(packet);
            } else {
                fail(answered ? "offline_proxy" : "missing_query");
                connection.disconnect(CLOSED);
            }
        }

        @Override
        public void handleDisconnect(ClientboundLoginDisconnectPacket packet) {
            if (packet.reason().getContents() instanceof TranslatableContents message) {
                if (APPROVED.equals(message.getKey())) {
                    if (answered && connection.encrypted && message.getArgs().length == 1) {
                        Object argument = message.getArgs()[0];
                        String code = argument instanceof Component component ? component.getString()
                                : argument instanceof String string ? string : "";
                        if (InterChatSession.isToken(code)) result.complete(code);
                    }
                    fail("invalid_approval");
                } else if (FAILED.equals(message.getKey())) {
                    fail("approval_denied");
                }
            } else if (packet.reason().getContents() instanceof net.minecraft.network.chat.contents.PlainTextContents literal
                    && MOD_REQUIRED.equals(literal.text())) {
                fail("query_rejected");
            }
            reportClosure();
            connection.disconnect(CLOSED);
        }

        @Override
        public void handleLoginFinished(ClientboundLoginFinishedPacket packet) {
            connection.disconnect(CLOSED);
        }

        @Override
        public void handleRequestCookie(ClientboundCookieRequestPacket packet) {
            connection.disconnect(CLOSED);
        }

        @Override
        public void onDisconnect(DisconnectionDetails details) {
            reportClosure();
        }

        private void reportClosure() {
            if (connection.encrypted) fail("before_approval");
            else if (authenticating) fail("minecraft_session");
            else if (answered) fail("after_query");
            else fail("missing_query");
        }

        private void fail(String reason) {
            result.completeExceptionally(new LoginFailure(reason));
        }
    }
}
