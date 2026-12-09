package net.azisaba.interchatmod.neoforge;

import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.azisaba.interchatmod.common.entity.Actor;
import net.azisaba.interchatmod.minecraft.ComponentJson;
import net.azisaba.interchatmod.minecraft.MinecraftInterChatMod;
import net.azisaba.interchatmod.minecraft.ModConfig;
import net.azisaba.interchatmod.minecraft.NativeSettingsScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.commands.CommandSourceStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientChatEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.ScreenshotEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.NotNull;

@Mod(value = "interchatmod", dist = Dist.CLIENT)
public final class NeoForgeMod extends MinecraftInterChatMod {
    public NeoForgeMod(IEventBus modBus, ModContainer container) {
        super(new ModConfig());
        container.registerExtensionPoint(IConfigScreenFactory.class, (ignored, parent) -> accountScreen(parent));
        modBus.addListener((FMLClientSetupEvent event) -> event.enqueueWork(this::startClient));
        NeoForge.EVENT_BUS.addListener((RegisterClientCommandsEvent event) -> registerCommands(event.getDispatcher()));
        NeoForge.EVENT_BUS.addListener(this::onChat);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, this::onScreenshot);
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
        return NeoForgeScreens.current(Minecraft.getInstance());
    }

    @Override
    protected void openScreen(Screen screen) {
        NeoForgeScreens.open(Minecraft.getInstance(), screen);
    }

    @Override
    protected Screen settings(Screen parent) {
        return new NativeSettingsScreen(this, parent);
    }

    @Override
    public @NotNull SuggestionProvider<Object> adaptSuggestionProvider(@NotNull SuggestionProvider<Object> provider) {
        return NeoForgeCommandSuggestions.wrap(provider);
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
