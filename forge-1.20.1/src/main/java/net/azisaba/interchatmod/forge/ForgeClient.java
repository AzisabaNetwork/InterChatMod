package net.azisaba.interchatmod.forge;

import net.azisaba.interchatmod.common.entity.Actor;
import net.azisaba.interchatmod.minecraft.ComponentJson;
import net.azisaba.interchatmod.minecraft.MinecraftInterChatMod;
import net.azisaba.interchatmod.minecraft.ModConfig;
import net.azisaba.interchatmod.minecraft.NativeSettingsScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.commands.CommandSourceStack;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.client.event.ClientChatEvent;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.ScreenshotEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.jetbrains.annotations.NotNull;

final class ForgeClient extends MinecraftInterChatMod {
    ForgeClient() {
        super(new ModConfig());
        ModLoadingContext.get().registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new ConfigScreenHandler.ConfigScreenFactory(this::accountScreen));
        FMLJavaModLoadingContext.get().getModEventBus()
                .addListener((FMLClientSetupEvent event) -> event.enqueueWork(this::startClient));
        MinecraftForge.EVENT_BUS.addListener((RegisterClientCommandsEvent event) -> registerCommands(event.getDispatcher()));
        MinecraftForge.EVENT_BUS.addListener(this::onChat);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, this::onScreenshot);
    }

    private void onChat(ClientChatEvent event) {
        if (allowChat(event.getMessage())) {
            event.setMessage(modifyChat(event.getMessage()));
        } else {
            event.setCanceled(true);
        }
    }

    private void onScreenshot(ScreenshotEvent event) {
        event.setResultMessage(screenshotMessage(event.getScreenshotFile(), event.getResultMessage()));
    }

    @Override
    protected Screen currentScreen() {
        return Minecraft.getInstance().screen;
    }

    @Override
    protected void openScreen(Screen screen) {
        Minecraft.getInstance().setScreen(screen);
    }

    @Override
    protected Screen settings(Screen parent) {
        return new NativeSettingsScreen(this, parent);
    }

    @Override
    public @NotNull Actor adaptActor(@NotNull Object actor) {
        CommandSourceStack source = (CommandSourceStack) actor;
        return new Actor() {
            @Override
            public void sendFeedback(@NotNull String json) {
                source.sendSuccess(() -> ComponentJson.deserialize(json), false);
            }

            @Override
            public void sendError(@NotNull String json) {
                source.sendFailure(ComponentJson.deserialize(json));
            }
        };
    }
}
