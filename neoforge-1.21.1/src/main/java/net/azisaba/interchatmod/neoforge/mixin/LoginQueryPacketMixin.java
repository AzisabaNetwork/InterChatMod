package net.azisaba.interchatmod.neoforge.mixin;

import net.azisaba.interchatmod.minecraft.VerificationLogin;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.login.ClientboundCustomQueryPacket;
import net.minecraft.network.protocol.login.custom.CustomQueryPayload;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientboundCustomQueryPacket.class)
abstract class LoginQueryPacketMixin {
    @Inject(method = "readPayload", at = @At("HEAD"), cancellable = true)
    private static void interchat$readQuery(ResourceLocation id, FriendlyByteBuf buffer,
                                           CallbackInfoReturnable<CustomQueryPayload> callback) {
        if (VerificationLogin.CHANNEL.equals(id) && buffer.readableBytes() == 1) {
            callback.setReturnValue(new VerificationLogin.Query(buffer.readByte()));
        }
    }
}
