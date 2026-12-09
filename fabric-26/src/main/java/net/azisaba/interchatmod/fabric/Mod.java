package net.azisaba.interchatmod.fabric;

import net.azisaba.interchatmod.common.AbstractWebSocketChatClient;
import net.azisaba.interchatmod.common.AuthenticatedInterChatMod;
import net.azisaba.interchatmod.common.command.CommandManager;
import net.azisaba.interchatmod.common.config.ModConfigAccessor;
import net.azisaba.interchatmod.common.entity.Actor;
import net.azisaba.interchatmod.fabric.entity.FabricClientActor;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;
import org.java_websocket.exceptions.WebsocketNotConnectedException;
import org.jetbrains.annotations.NotNull;

import java.net.URI;
import java.util.TimerTask;
import java.util.UUID;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;

public class Mod extends AuthenticatedInterChatMod implements ClientModInitializer {
    public static final ModConfig CONFIG = new ModConfig();
    public static Mod instance;
    private static final ModConfigAccessor CONFIG_ACCESSOR = new ModConfigAccessorImpl(CONFIG);
    @Override
    public void onInitializeClient() {
        instance = this;
        CONFIG.load();
        VerificationLogin.registerReceiver();
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
                CommandManager.forEachCommand(command ->
                        dispatcher.register(command.builder(this).getUnsafeLiteralBuilder())));
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
                dispatcher.register(LiteralArgumentBuilder.<FabricClientCommandSource>literal("interchataccount").executes(context -> {
                    Minecraft minecraft = Minecraft.getInstance();
                    // ChatScreen closes after dispatching the command.
                    minecraft.schedule(() -> ClientScreens.open(minecraft, new AccountScreen(ClientScreens.current(minecraft))));
                    return 1;
                })));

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
        AbstractWebSocketChatClient stream = client;
        if (stream == null || !stream.isReady()) return;

        ServerData server = Minecraft.getInstance().getCurrentServer();
        if (server != null) {
            stream.switchServer(server.ip);
        }

        IntegratedServer singleplayerServer = Minecraft.getInstance().getSingleplayerServer();
        if (singleplayerServer != null) {
            stream.switchServer(singleplayerServer.getWorldData().getLevelName());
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

    @Override
    protected UUID accountId() {
        return Minecraft.getInstance().getUser().getProfileId();
    }


    void confirmLink(Screen parent) {
        Minecraft minecraft = Minecraft.getInstance();
        String host = CONFIG.getEffectiveApiHost();
        String verify = CONFIG.getEffectiveVerifyAddress(host);
        if (!net.minecraft.client.multiplayer.resolver.ServerAddress.isValidAddress(verify)) {
            showResult(parent, "interchat.auth.address_required");
            return;
        }
        ClientScreens.open(minecraft, new ConfirmScreen(accepted -> {
            if (accepted) {
                Screen linking = new GenericMessageScreen(Component.translatable("interchat.auth.linking"));
                if (link(host, request -> VerificationLogin.run(minecraft, verify, request),
                        key -> showResult(linking, parent, key))) {
                    ClientScreens.open(minecraft, linking);
                    return;
                }
            }
            ClientScreens.open(minecraft, parent);
        }, Component.translatable("interchat.auth.link"),
                Component.translatable("interchat.auth.consent", host, verify)));
    }

    void confirmUnlink(Screen parent) {
        Minecraft minecraft = Minecraft.getInstance();
        String host = CONFIG.getEffectiveApiHost();
        ClientScreens.open(minecraft, new ConfirmScreen(accepted -> {
            ClientScreens.open(minecraft, parent);
            if (accepted) unlink(host, key -> showResult(parent, key));
        }, Component.translatable("interchat.auth.unlink"), Component.translatable("interchat.auth.revoke")));
    }

    private void showResult(Screen parent, String key) {
        showResult(parent, parent, key);
    }

    private void showResult(Screen current, Screen parent, String key) {
        execute(() -> {
            Minecraft minecraft = Minecraft.getInstance();
            if (ClientScreens.current(minecraft) == current) {
                ClientScreens.open(minecraft, new DisconnectedScreen(parent,
                        Component.translatable("interchat.auth.title"), Component.translatable(key)));
            } else if (minecraft.player != null) {
                minecraft.player.sendSystemMessage(Component.translatable(key));
            }
        });
    }
}
