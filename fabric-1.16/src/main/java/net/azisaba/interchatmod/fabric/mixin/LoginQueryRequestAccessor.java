package net.azisaba.interchatmod.fabric.mixin;

import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.packet.s2c.login.LoginQueryRequestS2CPacket;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LoginQueryRequestS2CPacket.class)
public interface LoginQueryRequestAccessor {
    @Accessor("channel")
    Identifier interchat$getChannel();

    @Accessor("payload")
    PacketByteBuf interchat$getPayload();
}
