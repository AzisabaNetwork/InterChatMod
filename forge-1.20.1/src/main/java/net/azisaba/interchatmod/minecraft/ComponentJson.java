package net.azisaba.interchatmod.minecraft;

import net.minecraft.network.chat.Component;

public final class ComponentJson {
    private ComponentJson() {}

    public static Component deserialize(String json) {
        return Component.Serializer.fromJson(json);
    }
}
