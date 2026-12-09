package net.azisaba.interchatmod.fabric;

import net.azisaba.interchatmod.common.entity.Actor;
import net.azisaba.interchatmod.fabric.entity.FabricClientActor;
import net.azisaba.interchatmod.minecraft.MinecraftInterChatMod;
import net.azisaba.interchatmod.minecraft.ModConfig;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.jetbrains.annotations.NotNull;

public class Mod extends MinecraftInterChatMod implements ClientModInitializer {
    public static final ModConfig CONFIG = new ModConfig();
    public static Mod instance;

    public Mod() {
        super(CONFIG);
    }

    @Override
    public void onInitializeClient() {
        instance = this;
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> registerCommands(dispatcher));
        ClientSendMessageEvents.ALLOW_CHAT.register(this::allowChat);
        ClientSendMessageEvents.MODIFY_CHAT.register(this::modifyChat);
        startClient();
    }

    @Override
    protected Screen currentScreen() {
        return ClientScreens.current(Minecraft.getInstance());
    }

    @Override
    protected void openScreen(Screen screen) {
        ClientScreens.open(Minecraft.getInstance(), screen);
    }

    @Override
    protected Screen settings(Screen parent) {
        return ClientScreens.settings(parent);
    }

    @Override
    public @NotNull Actor adaptActor(@NotNull Object actor) {
        return new FabricClientActor((FabricClientCommandSource) actor);
    }
}
