package net.azisaba.interchatmod.fabric;

import net.azisaba.interchatmod.common.AbstractWebSocketChatClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.util.math.MatrixStack;
import net.azisaba.interchatmod.common.command.CommandManager;
import net.azisaba.interchatmod.common.config.ModConfigAccessor;
import net.azisaba.interchatmod.common.entity.Actor;
import net.azisaba.interchatmod.fabric.entity.FabricClientActor;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.server.integrated.IntegratedServer;
import org.jetbrains.annotations.NotNull;

import java.net.URI;

public class Mod extends LegacyInterChatMod implements ModInitializer {
    public static final net.azisaba.interchatmod.fabric.ModConfig CONFIG = net.azisaba.interchatmod.fabric.ModConfig.createAndLoad();
    public static Mod instance;
    private static final ModConfigAccessor CONFIG_ACCESSOR = new ModConfigAccessorImpl(CONFIG);

    @Override
    public void onInitialize() {
        instance = this;
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
                dispatcher.register(accountCommand().getUnsafeLiteralBuilder()));
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
                CommandManager.forEachCommand(command ->
                        dispatcher.register(command.builder(this).getUnsafeLiteralBuilder())));
        initialize();
    }

    public static boolean isInAzisaba() {
        ServerInfo serverInfo = MinecraftClient.getInstance().getCurrentServerEntry();
        if (serverInfo == null) return false;
        return serverInfo.address.endsWith(".azisaba.net") || serverInfo.address.equals("azisaba.net");
    }

    public void trySwitch() {
        AbstractWebSocketChatClient stream = client;
        if (stream == null || !stream.isReady()) return;
        ServerInfo serverData = MinecraftClient.getInstance().getCurrentServerEntry();
        if (serverData != null) {
            stream.switchServer(serverData.address);
        }
        IntegratedServer singleServer = MinecraftClient.getInstance().getServer();
        if (singleServer != null) {
            stream.switchServer(singleServer.getSaveProperties().getLevelName());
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
        MinecraftClient.getInstance().execute(runnable);
    }

    @Override
    public @NotNull AbstractWebSocketChatClient createWebSocketChatClient(@NotNull URI uri) {
        return new WebSocketChatClient(this, uri);
    }

    @Override
    protected String verifyAddress() {
        return CONFIG.verifyAddress();
    }

    @Override
    Screen accountScreen(Screen parent) {
        return new LegacyAccountScreen(this, parent) {
            @Override
            public void render(MatrixStack matrices, int mouseX, int mouseY, float delta) {
                renderBackground(matrices);
                super.render(matrices, mouseX, mouseY, delta);
            }
        };
    }

    @Override
    Screen settings(Screen parent) {
        return io.wispforest.owo.config.ui.ConfigScreen.create(CONFIG, parent);
    }
}
