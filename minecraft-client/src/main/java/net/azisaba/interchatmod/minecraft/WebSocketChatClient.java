package net.azisaba.interchatmod.minecraft;

import net.azisaba.interchatmod.common.AbstractWebSocketChatClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;

import java.net.URI;
import java.util.TimerTask;

public class WebSocketChatClient extends AbstractWebSocketChatClient {
    private final MinecraftInterChatMod clientMod;

    public WebSocketChatClient(@NotNull MinecraftInterChatMod mod, @NotNull URI uri) {
        super(mod, uri);
        clientMod = mod;
    }

    @Override
    protected boolean isInAzisaba() {
        return MinecraftInterChatMod.isInAzisaba();
    }

    @Override
    protected void trySwitch() {
        clientMod.trySwitch();
    }

    @Override
    protected void scheduleReconnect() {
        clientMod.getTimer().schedule(new TimerTask() {
            @Override
            public void run() {
                if (clientMod.isCurrentStream(WebSocketChatClient.this)) {
                    clientMod.reconnect();
                }
            }
        }, 5000);
    }

    @Override
    protected void sendJsonMessage(String json) {
        sendMessage(ComponentJson.deserialize(json));
    }

    private void sendMessage(Component message) {
        if (message == null) return;
        clientMod.getLogger().info("[WS] {}", message.getString());
        if (clientMod.config.hideEverything) return;
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return;
        Minecraft.getInstance().execute(() -> player.sendSystemMessage(message));
    }
}
