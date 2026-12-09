package net.azisaba.interchatmod.minecraft;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class AccountScreen extends MinecraftClientPlatform.MenuScreen {
    private final MinecraftInterChatMod mod;
    private final Screen parent;

    AccountScreen(MinecraftInterChatMod mod, Screen parent) {
        super(Component.translatable("interchat.auth.title"));
        this.mod = mod;
        this.parent = parent;
    }

    @Override
    protected void init() {
        int top = height / 2 - 46;
        addButton("interchat.auth.link", top, () -> mod.confirmLink(this));
        addButton("interchat.auth.unlink", top + 24, () -> mod.confirmUnlink(this));
        addButton("text.config.interchat-config.title", top + 48,
                () -> mod.openScreen(mod.settings(this)));
        addButton("gui.back", top + 72, this::onClose);
    }

    private void addButton(String key, int y, Runnable action) {
        addRenderableWidget(Button.builder(Component.translatable(key), button -> action.run())
                .bounds(width / 2 - 100, y, 200, 20).build());
    }

    @Override
    public void onClose() {
        mod.openScreen(parent);
    }
}
