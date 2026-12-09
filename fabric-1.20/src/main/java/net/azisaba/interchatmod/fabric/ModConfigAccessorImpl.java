package net.azisaba.interchatmod.fabric;

import net.azisaba.interchatmod.common.config.ModConfigAccessor;
import net.azisaba.interchatmod.common.AuthenticatedInterChatMod;
import org.jetbrains.annotations.NotNull;

public class ModConfigAccessorImpl implements ModConfigAccessor {
    private final net.azisaba.interchatmod.fabric.ModConfig config;

    public ModConfigAccessorImpl(net.azisaba.interchatmod.fabric.ModConfig config) {
        this.config = config;
    }

    @Override
    public @NotNull String getEffectiveApiHost() {
        return config.apiHost().isEmpty() ? AuthenticatedInterChatMod.API_HOST : config.apiHost();
    }
}
