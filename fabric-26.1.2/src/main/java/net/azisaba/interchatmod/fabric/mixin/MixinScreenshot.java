package net.azisaba.interchatmod.fabric.mixin;

import com.mojang.blaze3d.platform.NativeImage;
import net.azisaba.interchatmod.fabric.Mod;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.File;
import java.util.UUID;
import java.util.function.Consumer;

@Mixin(Screenshot.class)
public abstract class MixinScreenshot {
    @Inject(
            method = "lambda$grab$1",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/mojang/blaze3d/platform/NativeImage;writeToFile(Ljava/io/File;)V",
                    shift = At.Shift.AFTER
            )
    )
    private static void onSaveScreenshot(
            NativeImage image,
            File file,
            Consumer<Component> messageReceiver,
            CallbackInfo callbackInfo
    ) {
        String id = UUID.randomUUID().toString();
        MutableComponent text = Component.empty()
                .append("[↑")
                .append(Component.translatable("generic.upload"))
                .append("↑]")
                .withStyle(style -> style
                        .withColor(ChatFormatting.AQUA)
                        .withHoverEvent(new HoverEvent.ShowText(Component.translatable("generic.upload.tooltip")))
                        .withClickEvent(new ClickEvent.RunCommand("/cguild uploadimage " + id)));
        Minecraft.getInstance().execute(() -> messageReceiver.accept(text));
        Mod.instance.getScreenshots().put(id, file);
    }
}
