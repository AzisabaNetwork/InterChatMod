package net.azisaba.interchatmod.fabric;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.entity.player.SkinTextures;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

public final class GameProfileWithSkin {
    private final @NotNull GameProfile profile;
    private @Nullable SkinTextures textures;
    private boolean loadedTextures = false;

    public GameProfileWithSkin(
            @NotNull GameProfile profile,
            @Nullable SkinTextures textures
    ) {
        this.profile = profile;
        this.textures = textures;
    }

    public @NotNull GameProfile getProfile() {
        return profile;
    }

    @Override
    public boolean equals(Object obj) {
        if (obj == this) return true;
        if (obj == null || obj.getClass() != this.getClass()) return false;
        var that = (GameProfileWithSkin) obj;
        return Objects.equals(this.profile, that.profile) &&
                Objects.equals(this.textures, that.textures);
    }

    @Override
    public int hashCode() {
        return Objects.hash(profile, textures);
    }

    @Override
    public String toString() {
        return "GameProfileWithSkin[" +
                "profile=" + profile + ", " +
                "textures=" + textures + ']';
    }

    public @NotNull SkinTextures getSkinTextures() {
        loadTextures();
        return Objects.requireNonNullElseGet(textures, () -> DefaultSkinHelper.getSkinTextures(profile));
    }

    private void loadTextures() {
        synchronized (this) {
            if (!loadedTextures) {
                loadedTextures = true;
                MinecraftClient.getInstance().getSkinProvider().fetchSkinTextures(this.profile)
                        .thenAccept(optional ->
                                optional.ifPresent(skinTextures ->
                                        textures = skinTextures));
            }
        }
    }
}
