package net.azisaba.interchatmod.forge;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;

@Mod("interchatmod")
public final class ForgeMod {
    public ForgeMod() {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> ForgeClient::new);
    }
}
