package net.azisaba.interchatmod.fabric;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class AccountScreen extends Screen {
    private final Screen parent;

    AccountScreen(Screen parent) {
        super(Component.translatable("interchat.auth.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int top = height / 2 - 46;
        addButton("interchat.auth.link", top, () -> Mod.instance.confirmLink(this));
        addButton("interchat.auth.unlink", top + 24, () -> Mod.instance.confirmUnlink(this));
        addButton("text.config.interchat-config.title", top + 48,
                () -> ClientScreens.open(minecraft, InterChatConfigScreen.create(this)));
        addButton("gui.back", top + 72, this::onClose);
    }

    private void addButton(String key, int y, Runnable action) {
        addRenderableWidget(Button.builder(Component.translatable(key), button -> action.run())
                .bounds(width / 2 - 100, y, 200, 20).build());
    }

    @Override
    public void onClose() {
        ClientScreens.open(minecraft, parent);
    }
}
