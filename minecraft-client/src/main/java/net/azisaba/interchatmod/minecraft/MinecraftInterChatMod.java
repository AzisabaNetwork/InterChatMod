package net.azisaba.interchatmod.minecraft;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.azisaba.interchatmod.common.AbstractWebSocketChatClient;
import net.azisaba.interchatmod.common.AuthenticatedInterChatMod;
import net.azisaba.interchatmod.common.command.CommandManager;
import net.azisaba.interchatmod.common.config.ModConfigAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.AlertScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;
import org.java_websocket.exceptions.WebsocketNotConnectedException;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.net.URI;
import java.util.TimerTask;
import java.util.UUID;

public abstract class MinecraftInterChatMod extends AuthenticatedInterChatMod {
    protected final ModConfig config;

    protected MinecraftInterChatMod(ModConfig config) {
        this.config = config;
    }

    protected abstract Screen currentScreen();

    protected abstract void openScreen(Screen screen);

    protected abstract Screen settings(Screen parent);

    @Override
    public final void confirmGuildDeletion(@NotNull String guildName, @NotNull Runnable onConfirm) {
        MinecraftClientPlatform.schedule(() -> {
            Screen parent = currentScreen();
            openScreen(new ConfirmScreen(accepted -> {
                openScreen(parent);
                if (accepted) onConfirm.run();
            }, Component.translatable("interchat.guild.delete.title"), Component.translatable("interchat.guild.delete.prompt", guildName),
                    Component.translatable("interchat.guild.delete.confirm"), Component.translatable("gui.cancel")));
        });
    }

    public final Screen accountScreen(Screen parent) {
        return new AccountScreen(this, parent);
    }

    protected final <S> void registerCommands(CommandDispatcher<S> dispatcher) {
        CommandManager.forEachCommand(command -> dispatcher.register(command.builder(this).getUnsafeLiteralBuilder()));
        dispatcher.register(LiteralArgumentBuilder.<S>literal("interchataccount").executes(context -> {
            MinecraftClientPlatform.schedule(() -> openScreen(accountScreen(currentScreen())));
            return 1;
        }));
    }

    protected final boolean allowChat(String message) {
        if (!config.chatWithoutCommand) return true;
        if (message.startsWith("!")) return message.length() != 1;
        try {
            getWebSocketChatClient().sendMessageToGuild(null, message);
        } catch (WebsocketNotConnectedException e) {
            if (Minecraft.getInstance().player != null) {
                Minecraft.getInstance().player.sendSystemMessage(Component.translatable("generic.not_connected"));
            }
            reconnect();
        }
        return false;
    }

    protected final String modifyChat(String message) {
        return config.chatWithoutCommand && message.startsWith("!") ? message.substring(1) : message;
    }

    public final Component screenshotMessage(File file, @Nullable Component original) {
        Component saved = original != null ? original
                : Component.translatable("screenshot.success", MinecraftClientPlatform.screenshotFileLink(file));
        String id = UUID.randomUUID().toString();
        getScreenshots().put(id, file);
        return Component.empty().append(saved).append(" ").append(MinecraftClientPlatform.uploadLink(id));
    }

    protected final void startClient() {
        config.load();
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
        return config::getEffectiveApiHost;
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
        return MinecraftClientPlatform.accountId();
    }


    void confirmLink(Screen parent) {
        Minecraft minecraft = Minecraft.getInstance();
        String host = config.getEffectiveApiHost();
        String verify = config.getEffectiveVerifyAddress(host);
        if (!net.minecraft.client.multiplayer.resolver.ServerAddress.isValidAddress(verify)) {
            showResult(parent, "interchat.auth.address_required");
            return;
        }
        openScreen(new ConfirmScreen(accepted -> {
            if (accepted) {
                Screen linking = MinecraftClientPlatform.linkingScreen();
                if (link(host, request -> VerificationLogin.run(minecraft, verify, request),
                        key -> showResult(linking, parent, key))) {
                    openScreen(linking);
                    return;
                }
            }
            openScreen(parent);
        }, Component.translatable("interchat.auth.link"),
                Component.translatable("interchat.auth.consent", host, verify)));
    }

    void confirmUnlink(Screen parent) {
        Minecraft minecraft = Minecraft.getInstance();
        String host = config.getEffectiveApiHost();
        openScreen(new ConfirmScreen(accepted -> {
            openScreen(parent);
            if (accepted) unlink(host, key -> showResult(parent, key));
        }, Component.translatable("interchat.auth.unlink"), Component.translatable("interchat.auth.revoke")));
    }

    private void showResult(Screen parent, String key) {
        showResult(parent, parent, key);
    }

    private void showResult(Screen current, Screen parent, String key) {
        execute(() -> {
            Minecraft minecraft = Minecraft.getInstance();
            if (currentScreen() == current) {
                openScreen(new AlertScreen(() -> openScreen(parent),
                        Component.translatable("interchat.auth.title"), Component.translatable(key)));
            } else if (minecraft.player != null) {
                minecraft.player.sendSystemMessage(Component.translatable(key));
            }
        });
    }
}
