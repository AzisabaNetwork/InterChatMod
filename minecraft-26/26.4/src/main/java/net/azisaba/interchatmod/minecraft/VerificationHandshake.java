package net.azisaba.interchatmod.minecraft;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientHandshakePacketListenerImpl;
import net.minecraft.client.multiplayer.LevelLoadTracker;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.Connection;
import net.minecraft.network.QueryProperties;
import net.minecraft.network.ServerConnectionDetails;
import net.minecraft.network.protocol.login.ClientboundKeyPacket;

abstract class VerificationHandshake extends ClientHandshakePacketListenerImpl {
    VerificationHandshake(Connection connection, Minecraft minecraft) {
        super(connection, minecraft, null, null, false, null, status -> {}, new LevelLoadTracker(), null);
    }

    final void start(Connection connection, ServerAddress address) {
        connection.initiateServerboundPlayConnection(
                new ServerConnectionDetails(address.getHost(), address.getPort(), QueryProperties.EMPTY), this);
    }

    abstract boolean beginAuthentication(boolean shouldAuthenticate);

    @Override
    public final void handleKey(ClientboundKeyPacket packet) {
        if (beginAuthentication(packet.shouldAuthenticate())) {
            super.handleKey(packet);
        }
    }
}
