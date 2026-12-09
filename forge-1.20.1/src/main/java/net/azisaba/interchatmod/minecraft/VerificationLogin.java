package net.azisaba.interchatmod.minecraft;

import io.netty.buffer.Unpooled;
import net.azisaba.interchatmod.common.InterChatSession;
import net.azisaba.interchatmod.common.AuthenticatedInterChatMod.VerificationFailure;
import net.azisaba.interchatmod.common.VerificationApproval;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientHandshakePacketListenerImpl;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.multiplayer.resolver.ServerNameResolver;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.protocol.handshake.ClientIntentionPacket;
import net.minecraft.network.protocol.login.*;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.TimeUnit;

public final class VerificationLogin {
    public static final ResourceLocation CHANNEL = new ResourceLocation("interchat", "verify");
    private static final String APPROVED = "interchat.verify.approved.v1";
    private static final String FAILED = "interchat.verify.failed.v1";
    private static final String MOD_REQUIRED = "Connect using the InterChat verification flow.";
    private static final Component CLOSED = Component.translatable("interchat.auth.failed");

    private VerificationLogin() {}

    static String run(Minecraft minecraft, String host, InterChatSession.Request request) throws Exception {
        ServerAddress address = ServerAddress.parseString(host);
        var resolved = ServerNameResolver.DEFAULT.resolveAddress(address).orElseThrow(
                () -> new IOException("InterChat verification address unavailable"));
        var result = new CompletableFuture<String>();
        Connection connection = Connection.connectToServer(resolved.asInetSocketAddress(), false);
        try {
            Listener listener = new Listener(minecraft, connection, request, result);
            connection.setListener(listener);
            connection.send(new ClientIntentionPacket(address.getHost(), address.getPort(), ConnectionProtocol.LOGIN));
            var user = minecraft.getUser();
            connection.send(new ServerboundHelloPacket(user.getName(), Optional.ofNullable(user.getProfileId())));
            long deadline = Math.min(request.expiresAt(), System.currentTimeMillis() + 30_000);
            try {
                while (!result.isDone() && connection.isConnected() && System.currentTimeMillis() < deadline) {
                    try {
                        return result.get(50, TimeUnit.MILLISECONDS);
                    } catch (TimeoutException ignored) {
                        // The peer can close the connection without sending a disconnect packet.
                    }
                }
                if (!result.isDone()) {
                    if (connection.isConnected()) throw new VerificationFailure("timeout");
                    listener.reportClosure();
                }
                return result.get();
            } catch (ExecutionException e) {
                if (e.getCause() instanceof VerificationFailure failure) throw failure;
                throw e;
            }
        } finally {
            connection.disconnect(CLOSED);
        }
    }


    private static final class Listener extends ClientHandshakePacketListenerImpl {
        private final Connection connection;
        private final InterChatSession.Request request;
        private final CompletableFuture<String> result;
        private volatile boolean answered;
        private volatile boolean authenticating;

        private Listener(Minecraft minecraft, Connection connection, InterChatSession.Request request,
                         CompletableFuture<String> result) {
            super(connection, minecraft, null, null, false, null, status -> {});
            this.connection = connection;
            this.request = request;
            this.result = result;
        }

        @Override
        public void handleCustomQuery(ClientboundCustomQueryPacket packet) {
            FriendlyByteBuf response = null;
            FriendlyByteBuf payload = packet.getData();
            if (CHANNEL.equals(packet.getIdentifier()) && !answered && !authenticating
                    && System.currentTimeMillis() < request.expiresAt()
                    && payload.readableBytes() == 1 && payload.readByte() == 1) {
                answered = true;
                byte[] id = request.id().getBytes(StandardCharsets.US_ASCII);
                response = new FriendlyByteBuf(Unpooled.buffer(1 + id.length));
                response.writeByte(1);
                response.writeBytes(id);
            }
            connection.send(new ServerboundCustomQueryPacket(packet.getTransactionId(), response));
        }

        @Override
        public void handleHello(ClientboundHelloPacket packet) {
            if (answered && !authenticating) {
                authenticating = true;
                super.handleHello(packet);
            } else {
                fail("missing_query");
                connection.disconnect(CLOSED);
            }
        }


        @Override
        public void handleDisconnect(ClientboundLoginDisconnectPacket packet) {
            if (packet.getReason().getContents() instanceof TranslatableContents message) {
                if (APPROVED.equals(message.getKey())) {
                    String code = VerificationApproval.exchangeCode(answered, authenticating, connection.isEncrypted(),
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
            } else if (packet.getReason().getContents() instanceof net.minecraft.network.chat.contents.LiteralContents literal
                    && MOD_REQUIRED.equals(literal.text())) {
                fail("query_rejected");
            }
            reportClosure();
            connection.disconnect(CLOSED);
        }

        @Override
        public void handleGameProfile(ClientboundGameProfilePacket packet) {
            connection.disconnect(CLOSED);
        }

        @Override
        public void onDisconnect(Component reason) {
            reportClosure();
        }


        private void reportClosure() {
            if (connection.isEncrypted()) fail("before_approval");
            else if (authenticating) fail("minecraft_session");
            else if (answered) fail("after_query");
            else fail("missing_query");
        }

        private void fail(String reason) {
            result.completeExceptionally(new VerificationFailure(reason));
        }
    }
}
