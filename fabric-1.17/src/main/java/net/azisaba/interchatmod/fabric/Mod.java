package net.azisaba.interchatmod.fabric;

import com.terraformersmc.modmenu.api.ModMenuApi;
import net.azisaba.interchatmod.common.AbstractWebSocketChatClient;
import net.minecraft.client.gui.screen.Screen;
import net.azisaba.interchatmod.common.command.CommandManager;
import net.azisaba.interchatmod.common.config.ModConfigAccessor;
import net.azisaba.interchatmod.common.entity.Actor;
import net.azisaba.interchatmod.fabric.entity.FabricClientActor;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.client.command.v1.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v1.FabricClientCommandSource;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.server.integrated.IntegratedServer;
import org.jetbrains.annotations.NotNull;

import java.net.URI;

public class Mod extends LegacyInterChatMod implements ModInitializer, ModMenuApi {
    public static Mod instance;

    @Override
    public void onInitialize() {
        instance = this;
        ModConfig.load();
        initialize();
        ClientCommandManager.DISPATCHER.register(accountCommand().getUnsafeLiteralBuilder());
        CommandManager.forEachCommand(command ->
                ClientCommandManager.DISPATCHER.register(command.builder(this).getUnsafeLiteralBuilder()));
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
        return ModConfigAccessorImpl.INSTANCE;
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
        return ModConfig.verifyAddress;
    }

    @Override
    Screen settings(Screen parent) {
        return new ModConfigScreen(parent);
    }
}
