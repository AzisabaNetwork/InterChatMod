package net.azisaba.interchatmod.fabric;

import net.azisaba.interchatmod.common.AbstractWebSocketChatClient;
import net.azisaba.interchatmod.common.InterChatMod;
import net.azisaba.interchatmod.common.command.CommandManager;
import net.azisaba.interchatmod.common.config.ModConfigAccessor;
import net.azisaba.interchatmod.common.entity.Actor;
import net.azisaba.interchatmod.fabric.entity.FabricClientActor;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;
import org.java_websocket.exceptions.WebsocketNotConnectedException;
import org.jetbrains.annotations.NotNull;

import java.net.URI;
import java.util.TimerTask;

public class Mod extends InterChatMod implements ClientModInitializer {
    public static final ModConfig CONFIG = new ModConfig();
    public static Mod instance;
    private static final ModConfigAccessor CONFIG_ACCESSOR = new ModConfigAccessorImpl(CONFIG);

    @Override
    public void onInitializeClient() {
        instance = this;
        CONFIG.load();
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
                CommandManager.forEachCommand(command ->
                        dispatcher.register(command.builder(this).getUnsafeLiteralBuilder())));

        ClientSendMessageEvents.ALLOW_CHAT.register(message -> {
            if (!CONFIG.chatWithoutCommand) {
                return true;
            }
            if (message.startsWith("!")) {
                return message.length() != 1;
            }
            try {
                getWebSocketChatClient().sendMessageToGuild(null, message);
            } catch (WebsocketNotConnectedException e) {
                if (Minecraft.getInstance().player != null) {
                    Minecraft.getInstance().player.sendSystemMessage(Component.translatable("generic.not_connected"));
                }
                reconnect();
            }
            return false;
        });

        ClientSendMessageEvents.MODIFY_CHAT.register(message -> {
            if (!CONFIG.chatWithoutCommand) {
                return message;
            }
            return message.startsWith("!") ? message.substring(1) : message;
        });

        getTimer().scheduleAtFixedRate(new TimerTask() {
            @Override
            public void run() {
                try {
                    trySwitch();
                } catch (Exception e) {
                    getLogger().error("Failed to switch", e);
                }
            }
        }, 2000, 2000);

        initialize();
    }

    public static boolean isInAzisaba() {
        ServerData server = Minecraft.getInstance().getCurrentServer();
        if (server == null) return false;
        return server.ip.endsWith(".azisaba.net") || server.ip.equals("azisaba.net");
    }

    public void trySwitch() {
        if (CONFIG.apiKey.isEmpty() || client == null) return;

        ServerData server = Minecraft.getInstance().getCurrentServer();
        if (server != null) {
            client.switchServer(server.ip);
        }

        IntegratedServer singleplayerServer = Minecraft.getInstance().getSingleplayerServer();
        if (singleplayerServer != null) {
            client.switchServer(singleplayerServer.getWorldData().getLevelName());
        }
    }

    @Override
    public @NotNull ModConfigAccessor getConfig() {
        return CONFIG_ACCESSOR;
    }

    @Override
    public @NotNull Actor adaptActor(@NotNull Object actor) {
        return new FabricClientActor((FabricClientCommandSource) actor);
    }

    @Override
    public void execute(@NotNull Runnable runnable) {
        Minecraft.getInstance().execute(runnable);
    }

    @Override
    public @NotNull AbstractWebSocketChatClient createWebSocketChatClient(@NotNull URI uri) {
        return new WebSocketChatClient(this, uri);
    }
}
