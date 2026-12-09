package net.azisaba.interchatmod.minecraft;

import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelPipeline;
import net.minecraft.network.CipherDecoder;
import net.minecraft.network.CipherEncoder;

final class VerificationEncryption {
    private VerificationEncryption() {
    }

    static boolean isActive(ChannelPipeline pipeline) {
        if (pipeline.get(CipherDecoder.class) != null && pipeline.get(CipherEncoder.class) != null) {
            return true;
        }

        // Krypton installs its own handlers in the vanilla encryption slots.
        ChannelHandler decoder = pipeline.get("decrypt");
        ChannelHandler encoder = pipeline.get("encrypt");
        return matchesPair(decoder, encoder, "one.pkg.kfnp.shared.network.pipeline.")
                || matchesPair(decoder, encoder, "me.steinborn.krypton.mod.shared.network.pipeline.");
    }

    private static boolean matchesPair(ChannelHandler decoder, ChannelHandler encoder, String packageName) {
        return decoder != null && encoder != null
                && decoder.getClass().getName().equals(packageName + "MinecraftCipherDecoder")
                && encoder.getClass().getName().equals(packageName + "MinecraftCipherEncoder");
    }
}
