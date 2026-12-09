package net.azisaba.interchatmod.minecraft;

import io.netty.buffer.Unpooled;
import net.azisaba.interchatmod.common.InterChatSession;
import net.azisaba.interchatmod.common.AuthenticatedInterChatMod.VerificationFailure;
import net.azisaba.interchatmod.common.VerificationApproval;
import io.netty.channel.Channel;
import net.minecraft.client.Minecraft;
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
import net.minecraft.network.protocol.login.custom.CustomQueryPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.network.EventLoopGroupHolder;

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

    public record Query(byte version) implements CustomQueryPayload {
        @Override
        public Identifier id() {
            return CHANNEL;
        }

        @Override
        public void write(FriendlyByteBuf buffer) {
            buffer.writeByte(version);
        }
    }

    static String run(Minecraft minecraft, String host, InterChatSession.Request request) throws Exception {
        ServerAddress address = ServerAddress.parseString(host);
        var resolved = ServerNameResolver.DEFAULT.resolveAddress(address).orElseThrow(
                () -> new IOException("InterChat verification address unavailable"));
        var result = new CompletableFuture<String>();
        var connection = new Connection(PacketFlow.CLIENTBOUND);
        var connect = Connection.connect(resolved.asInetSocketAddress(), EventLoopGroupHolder.remote(false), connection);
        try {
            if (!connect.await(10, TimeUnit.SECONDS) || !connect.isSuccess()) {
                throw new IOException("InterChat verification connection failed");
            }
            Listener listener = new Listener(minecraft, connection, connect.channel(), request, result);
            connect.channel().closeFuture().addListener(future -> listener.reportClosure());
            listener.start(connection, address);
            var user = minecraft.getUser();
            connection.send(new ServerboundHelloPacket(user.getName(), user.getProfileId()));
            long remaining = request.expiresAt() - System.currentTimeMillis();
            try {
                return result.get(Math.min(remaining, 30_000), TimeUnit.MILLISECONDS);
            } catch (java.util.concurrent.ExecutionException e) {
                if (e.getCause() instanceof VerificationFailure failure) throw failure;
                throw e;
            } catch (TimeoutException e) {
                throw new VerificationFailure("timeout");
            }
        } finally {
            connect.channel().close();
        }
    }

    private static final class Listener extends VerificationHandshake {
        private final Connection connection;
        private final Channel channel;
        private final InterChatSession.Request request;
        private final CompletableFuture<String> result;
        private boolean answered;
        private boolean authenticating;

        private Listener(Minecraft minecraft, Connection connection, Channel channel, InterChatSession.Request request,
                         CompletableFuture<String> result) {
            super(connection, minecraft);
            this.connection = connection;
            this.channel = channel;
            this.request = request;
            this.result = result;
        }

        @Override
        public void handleCustomQuery(ClientboundCustomQueryPacket packet) {
            byte[] id = null;
            if (CHANNEL.equals(packet.payload().id()) && !answered && !authenticating
                    && System.currentTimeMillis() < request.expiresAt()) {
                FriendlyByteBuf payload = new FriendlyByteBuf(Unpooled.buffer());
                try {
                    packet.payload().write(payload);
                    if (payload.readableBytes() == 1 && payload.readByte() == 1) {
                        answered = true;
                        id = request.id().getBytes(StandardCharsets.US_ASCII);
                    }
                } finally {
                    payload.release();
                }
            }
            byte[] response = id;
            connection.send(new ServerboundCustomQueryAnswerPacket(packet.transactionId(), response == null ? null : buffer -> {
                buffer.writeByte(1);
                buffer.writeBytes(response);
            }));
        }

        @Override
        boolean beginAuthentication(boolean shouldAuthenticate) {
            if (answered && shouldAuthenticate && !authenticating) {
                authenticating = true;
                return true;
            }
            fail(answered ? "offline_proxy" : "missing_query");
            connection.disconnect(CLOSED);
            return false;
        }

        @Override
        public void handleDisconnect(ClientboundLoginDisconnectPacket packet) {
            if (packet.reason().getContents() instanceof TranslatableContents message) {
                if (APPROVED.equals(message.getKey())) {
                    String code = VerificationApproval.exchangeCode(answered, authenticating, isEncrypted(),
                            message.getArgs(), arg -> arg instanceof Component component ? component.getString()
                                    : arg instanceof String string ? string : "");
                    if (code != null) {
                        result.complete(code);
                    } else {
                        fail("invalid_approval");
                    }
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
            if (isEncrypted()) fail("before_approval");
            else if (authenticating) fail("minecraft_session");
            else if (answered) fail("after_query");
            else fail("missing_query");
        }

        private boolean isEncrypted() {
            return VerificationEncryption.isActive(channel.pipeline());
        }

        private void fail(String reason) {
            result.completeExceptionally(new VerificationFailure(reason));
        }
    }
}
