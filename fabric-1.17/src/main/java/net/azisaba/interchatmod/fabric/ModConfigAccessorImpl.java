package net.azisaba.interchatmod.fabric;

import net.azisaba.interchatmod.common.config.ModConfigAccessor;
import org.jetbrains.annotations.NotNull;

public class ModConfigAccessorImpl implements ModConfigAccessor {
    public static final ModConfigAccessorImpl INSTANCE = new ModConfigAccessorImpl();

    @Override
    public @NotNull String getEffectiveApiHost() {
        return ModConfig.getEffectiveApiHost();
    }
}
