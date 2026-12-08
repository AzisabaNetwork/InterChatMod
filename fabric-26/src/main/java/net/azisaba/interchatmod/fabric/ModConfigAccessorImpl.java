package net.azisaba.interchatmod.fabric;

import net.azisaba.interchatmod.common.config.ModConfigAccessor;

import org.jetbrains.annotations.NotNull;

public class ModConfigAccessorImpl implements ModConfigAccessor {
    private final ModConfig config;

    public ModConfigAccessorImpl(ModConfig config) {
        this.config = config;
    }

    @Override
    public @NotNull String getEffectiveApiHost() {
        return config.getEffectiveApiHost();
    }

    @Override
    public @NotNull String getApiKey() {
        return "";
    }

    @Override
    public void setApiKey(@NotNull String apiKey) {

    }
}
