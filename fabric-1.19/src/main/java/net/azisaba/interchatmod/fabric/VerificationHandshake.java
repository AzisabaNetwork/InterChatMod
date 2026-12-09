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
import net.minecraft.network.packet.s2c.login.LoginDisconnectS2CPacket;
import net.minecraft.network.packet.s2c.login.LoginHelloS2CPacket;
import net.minecraft.network.packet.s2c.login.LoginQueryRequestS2CPacket;
import net.minecraft.network.packet.s2c.login.LoginSuccessS2CPacket;
import net.minecraft.text.Text;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.Optional;
import net.minecraft.network.NetworkState;
import net.minecraft.network.packet.c2s.handshake.HandshakeC2SPacket;

final class VerificationHandshake extends ClientLoginNetworkHandler {
    private final ClientConnection connection;
    private final LegacyVerificationLogin verification;

    private VerificationHandshake(ClientConnection connection, MinecraftClient client, LegacyVerificationLogin verification) {
        super(connection, client, null, null, false, null, status -> {});
        this.connection = connection;
        this.verification = verification;
    }

    static ClientConnection connect(MinecraftClient client, String target, LegacyVerificationLogin verification) throws Exception {
        ServerAddress address = ServerAddress.parse(target);
        InetSocketAddress remote = AllowedAddressResolver.DEFAULT.resolve(address)
                .map(Address::getInetSocketAddress)
                .orElseThrow(() -> new IOException("InterChat verification address unavailable"));
        ClientConnection connection = ClientConnection.connect(remote, false);
        connection.setPacketListener(new VerificationHandshake(connection, client, verification));
        connection.send(new HandshakeC2SPacket(address.getAddress(), address.getPort(), NetworkState.LOGIN));
        connection.send(new LoginHelloC2SPacket(client.getSession().getUsername(), Optional.ofNullable(LegacyMinecraft.accountId(client))));
        return connection;
    }

    @Override
    public void onQueryRequest(LoginQueryRequestS2CPacket packet) {
        byte[] answer = LegacyMinecraft.verifyChannel().equals(packet.getChannel())
                ? verification.answer(packet.getPayload()) : null;
        PacketByteBuf response = answer == null ? null : new PacketByteBuf(Unpooled.wrappedBuffer(answer));
        connection.send(new LoginQueryResponseC2SPacket(packet.getQueryId(), response));
    }

    @Override
    public void onHello(LoginHelloS2CPacket packet) {
        if (verification.authenticate(true)) super.onHello(packet);
        else closeVerification();
    }

    @Override
    public void onDisconnect(LoginDisconnectS2CPacket packet) {
        verification.receiveDisconnect(connection, packet.getReason());
        closeVerification();
    }

    @Override
    public void onDisconnected(Text details) {
        verification.closed(connection);
    }

    @Override
    public void onSuccess(LoginSuccessS2CPacket packet) {
        closeVerification();
    }

    private void closeVerification() {
        connection.disconnect(LegacyMinecraft.text("interchat.auth.failed"));
    }
}
