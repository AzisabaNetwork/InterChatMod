package net.azisaba.interchatmod.fabric;

import io.netty.buffer.Unpooled;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientLoginNetworkHandler;
import net.minecraft.client.network.Address;
import net.minecraft.client.network.AllowedAddressResolver;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.packet.c2s.login.LoginHelloC2SPacket;
import net.minecraft.network.packet.c2s.login.LoginQueryResponseC2SPacket;
import net.minecraft.network.packet.c2s.login.LoginQueryResponsePayload;
import net.minecraft.network.packet.s2c.login.LoginDisconnectS2CPacket;
import net.minecraft.network.packet.s2c.login.LoginHelloS2CPacket;
import net.minecraft.network.packet.s2c.login.LoginQueryRequestS2CPacket;
import net.minecraft.network.packet.s2c.login.LoginSuccessS2CPacket;
import net.minecraft.text.Text;
import java.net.InetSocketAddress;
import java.io.IOException;
import java.util.concurrent.TimeUnit;
import io.netty.channel.ChannelFuture;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.packet.s2c.common.CookieRequestS2CPacket;
import net.minecraft.client.world.ClientChunkLoadProgress;
import net.minecraft.network.DisconnectionInfo;
import net.minecraft.network.NetworkingBackend;

final class VerificationHandshake extends ClientLoginNetworkHandler {
    private final ClientConnection connection;
    private final LegacyVerificationLogin verification;

    private VerificationHandshake(ClientConnection connection, MinecraftClient client, LegacyVerificationLogin verification) {
        super(connection, client, null, null, false, null, status -> {}, new ClientChunkLoadProgress(), null);
        this.connection = connection;
        this.verification = verification;
    }

    static ClientConnection connect(MinecraftClient client, String target, LegacyVerificationLogin verification) throws Exception {
        ServerAddress address = ServerAddress.parse(target);
        InetSocketAddress remote = AllowedAddressResolver.DEFAULT.resolve(address)
                .map(Address::getInetSocketAddress)
                .orElseThrow(() -> new IOException("InterChat verification address unavailable"));
        ClientConnection connection = new ClientConnection(NetworkSide.CLIENTBOUND);
        ChannelFuture pending = ClientConnection.connect(remote, NetworkingBackend.remote(false), connection);
        if (!pending.await(10, TimeUnit.SECONDS) || !pending.isSuccess()) {
            pending.channel().close();
            throw new IOException("InterChat verification connection failed");
        }
        connection.connect(address.getAddress(), address.getPort(), new VerificationHandshake(connection, client, verification));
        connection.send(new LoginHelloC2SPacket(client.getSession().getUsername(), LegacyMinecraft.accountId(client)));
        return connection;
    }

    @Override
    public void onQueryRequest(LoginQueryRequestS2CPacket packet) {
        byte[] answer = null;
        if (LegacyMinecraft.verifyChannel().equals(packet.payload().id())) {
            PacketByteBuf buffer = new PacketByteBuf(Unpooled.buffer());
            try {
                packet.payload().write(buffer);
                answer = verification.answer(buffer);
            } finally {
                buffer.release();
            }
        }
        byte[] response = answer;
        LoginQueryResponsePayload payload = response == null ? null : buffer -> buffer.writeBytes(response);
        connection.send(new LoginQueryResponseC2SPacket(packet.queryId(), payload));
    }

    @Override
    public void onHello(LoginHelloS2CPacket packet) {
        if (verification.authenticate(packet.needsAuthentication())) super.onHello(packet);
        else closeVerification();
    }

    @Override
    public void onDisconnect(LoginDisconnectS2CPacket packet) {
        verification.receiveDisconnect(connection, packet.reason());
        closeVerification();
    }

    @Override
    public void onDisconnected(DisconnectionInfo details) {
        verification.closed(connection);
    }

    @Override
    public void onSuccess(LoginSuccessS2CPacket packet) {
        closeVerification();
    }

    @Override
    public void onCookieRequest(CookieRequestS2CPacket packet) {
        closeVerification();
    }

    private void closeVerification() {
        connection.disconnect(LegacyMinecraft.text("interchat.auth.failed"));
    }
}
