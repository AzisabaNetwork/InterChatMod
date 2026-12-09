package net.azisaba.interchatmod.minecraft;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.GenericDirtMessageScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;

import java.io.File;
import java.util.UUID;

final class MinecraftClientPlatform {
    private MinecraftClientPlatform() {}

    static void schedule(Runnable task) {
        Minecraft.getInstance().tell(task);
    }

    static UUID accountId() {
        return Minecraft.getInstance().getUser().getProfileId();
    }

    static Screen linkingScreen() {
        return new GenericDirtMessageScreen(Component.translatable("interchat.auth.linking"));
    }

    static Component screenshotFileLink(File file) {
        return Component.literal(file.getName()).withStyle(ChatFormatting.UNDERLINE)
                .withStyle(style -> style.withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_FILE, file.getAbsolutePath())));
    }

    static Component uploadLink(String id) {
        return Component.literal("[↑").append(Component.translatable("generic.upload")).append("↑]")
                .withStyle(style -> style.withColor(ChatFormatting.AQUA)
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.translatable("generic.upload.tooltip")))
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/cguild uploadimage " + id)));
    }

    abstract static class MenuScreen extends Screen {
        MenuScreen(Component title) {
            super(title);
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            renderBackground(graphics);
            super.render(graphics, mouseX, mouseY, delta);
        }
    }
}
