package net.azisaba.interchatmod.minecraft;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientHandshakePacketListenerImpl;
import net.minecraft.client.multiplayer.LevelLoadTracker;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.login.ClientboundHelloPacket;

abstract class VerificationHandshake extends ClientHandshakePacketListenerImpl {
    VerificationHandshake(Connection connection, Minecraft minecraft) {
        super(connection, minecraft, null, null, false, null, status -> {}, new LevelLoadTracker(), null);
    }

    final void start(Connection connection, ServerAddress address) {
        connection.initiateServerboundPlayConnection(address.getHost(), address.getPort(), this);
    }

    abstract boolean beginAuthentication(boolean shouldAuthenticate);

    @Override
    public final void handleHello(ClientboundHelloPacket packet) {
        if (beginAuthentication(packet.shouldAuthenticate())) {
            super.handleHello(packet);
        }
    }
}
