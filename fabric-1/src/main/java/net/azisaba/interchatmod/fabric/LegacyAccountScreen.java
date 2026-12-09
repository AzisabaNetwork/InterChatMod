package net.azisaba.interchatmod.fabric;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;

class LegacyAccountScreen extends LegacyMinecraft.AccountScreenBase {
    private final LegacyInterChatMod mod;
    private final Screen parent;

    LegacyAccountScreen(LegacyInterChatMod mod, Screen parent) {
        super(LegacyMinecraft.text("interchat.auth.title"));
        this.mod = mod;
        this.parent = parent;
    }

    @Override
    protected void init() {
        int top = height / 2 - 46;
        button("interchat.auth.link", top, () -> mod.confirmLink(this));
        button("interchat.auth.unlink", top + 24, () -> mod.confirmUnlink(this));
        button("text.config.interchat-config.title", top + 48,
                () -> LegacyMinecraft.open(MinecraftClient.getInstance(), mod.settings(this)));
        button("gui.back", top + 72, this::returnToParent);
    }

    @Override
    void returnToParent() {
        LegacyMinecraft.open(MinecraftClient.getInstance(), parent);
    }
}
