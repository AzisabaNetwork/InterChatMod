package net.azisaba.interchatmod.minecraft;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;

public final class ComponentJson {
    private static final Gson GSON = new Gson();

    private ComponentJson() {
    }

    public static Component deserialize(String json) {
        return ComponentSerialization.CODEC
                .decode(JsonOps.INSTANCE, GSON.fromJson(json, JsonElement.class))
                .getOrThrow()
                .getFirst();
    }
}
