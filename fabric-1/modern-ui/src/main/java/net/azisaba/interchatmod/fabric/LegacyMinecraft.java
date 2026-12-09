package net.azisaba.interchatmod.fabric;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.MessageScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.Identifier;

import java.util.UUID;

final class LegacyMinecraft {
    private LegacyMinecraft() {}

    static Identifier verifyChannel() {
        return Identifier.of("interchat", "verify");
    }

    static UUID accountId(MinecraftClient client) {
        return client.getSession().getUuidOrNull();
    }

    static void open(MinecraftClient client, Screen screen) {
        client.setScreen(screen);
    }

    static Screen linkingScreen() {
        return new MessageScreen(text("interchat.auth.linking"));
    }

    static Text text(String key, Object... args) {
        return Text.translatable(key, args);
    }

    static String translationKey(Text text) {
        return text.getContent() instanceof TranslatableTextContent ? ((TranslatableTextContent) text.getContent()).getKey() : null;
    }

    static Object[] translationArgs(Text text) {
        return ((TranslatableTextContent) text.getContent()).getArgs();
    }

    abstract static class AccountScreenBase extends Screen {
        AccountScreenBase(Text title) {
            super(title);
        }

        final void button(String key, int y, Runnable action) {
            addDrawableChild(ButtonWidget.builder(text(key), button -> action.run()).dimensions(width / 2 - 100, y, 200, 20).build());
        }

        @Override
        public void close() {
            returnToParent();
        }

        abstract void returnToParent();
    }
}
