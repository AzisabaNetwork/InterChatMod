package net.azisaba.interchatmod.fabric;

import net.azisaba.interchatmod.common.AbstractWebSocketChatClient;
import net.azisaba.interchatmod.common.InterChatMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;

import java.net.URI;
import java.util.TimerTask;

public class WebSocketChatClient extends AbstractWebSocketChatClient {
    public WebSocketChatClient(@NotNull InterChatMod mod, @NotNull URI uri) {
        super(mod, uri);
    }

    @Override
    protected boolean isInAzisaba() {
        return Mod.isInAzisaba();
    }

    @Override
    protected void trySwitch() {
        Mod.instance.trySwitch();
    }

    @Override
    protected void scheduleReconnect() {
        Mod.instance.getTimer().schedule(new TimerTask() {
            @Override
            public void run() {
                Mod.instance.reconnect();
            }
        }, 1000 * 5);
        Mod.instance.getTimer().schedule(new TimerTask() {
            @Override
            public void run() {
                if (!Mod.instance.getWebSocketChatClient().isOpen()) {
                    Mod.instance.reconnect();
                }
            }
        }, 1000 * 15);
        Mod.instance.getTimer().schedule(new TimerTask() {
            @Override
            public void run() {
                if (!Mod.instance.getWebSocketChatClient().isOpen()) {
                    Mod.instance.reconnect();
                }
            }
        }, 1000 * 30);
    }

    @Override
    protected void sendJsonMessage(String json) {
        sendMessage(ComponentJson.deserialize(json));
    }

    private void sendMessage(Component message) {
        if (message == null) return;
        Mod.instance.getLogger().info("[WS] {}", message.getString());
        if (Mod.CONFIG.hideEverything) return;
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return;
        Minecraft.getInstance().execute(() -> player.sendSystemMessage(message));
    }
}
