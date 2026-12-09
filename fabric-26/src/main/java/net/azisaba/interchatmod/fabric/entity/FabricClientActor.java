package net.azisaba.interchatmod.fabric.entity;

import net.azisaba.interchatmod.common.entity.Actor;
import net.azisaba.interchatmod.minecraft.ComponentJson;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import org.jetbrains.annotations.NotNull;

public class FabricClientActor implements Actor {
    private final FabricClientCommandSource source;

    public FabricClientActor(FabricClientCommandSource source) {
        this.source = source;
    }

    @Override
    public void sendFeedback(@NotNull String json) {
        source.sendFeedback(ComponentJson.deserialize(json));
    }

    @Override
    public void sendError(@NotNull String json) {
        source.sendError(ComponentJson.deserialize(json));
    }

    @Override
    public String toString() {
        return source.toString();
    }
}
