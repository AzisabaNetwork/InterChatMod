package net.azisaba.interchatmod.minecraft;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;

import java.io.File;
import java.util.UUID;

final class MinecraftClientPlatform {
    private MinecraftClientPlatform() {}

    static void schedule(Runnable task) {
        Minecraft.getInstance().schedule(task);
    }

    static UUID accountId() {
        return Minecraft.getInstance().getUser().getProfileId();
    }

    static Screen linkingScreen() {
        return new GenericMessageScreen(Component.translatable("interchat.auth.linking"));
    }

    static Component screenshotFileLink(File file) {
        return Component.literal(file.getName()).withStyle(ChatFormatting.UNDERLINE)
                .withStyle(style -> style.withClickEvent(new ClickEvent.OpenFile(file.getAbsoluteFile())));
    }

    static Component uploadLink(String id) {
        return Component.literal("[↑").append(Component.translatable("generic.upload")).append("↑]")
                .withStyle(style -> style.withColor(ChatFormatting.AQUA)
                        .withHoverEvent(new HoverEvent.ShowText(Component.translatable("generic.upload.tooltip")))
                        .withClickEvent(new ClickEvent.RunCommand("/cguild uploadimage " + id)));
    }

    abstract static class MenuScreen extends Screen {
        MenuScreen(Component title) {
            super(title);
        }
    }
}
