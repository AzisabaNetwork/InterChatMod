package net.azisaba.interchatmod.fabric;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.SaveLevelScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.network.Address;
import net.minecraft.client.network.AllowedAddressResolver;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.packet.s2c.login.LoginQueryRequestS2CPacket;
import net.minecraft.text.Text;
import net.minecraft.text.TranslatableText;
import net.minecraft.util.Identifier;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.UUID;

final class LegacyMinecraft {
    private LegacyMinecraft() {}

    static InetSocketAddress resolveAddress(String target) throws IOException {
        return AllowedAddressResolver.DEFAULT.resolve(ServerAddress.parse(target))
                .map(Address::getInetSocketAddress)
                .orElseThrow(() -> new IOException("InterChat verification address unavailable"));
    }

    static ClientConnection connect(InetSocketAddress address) {
        return ClientConnection.connect(address, false);
    }

    static Identifier queryChannel(LoginQueryRequestS2CPacket packet) {
        return packet.getChannel();
    }

    static PacketByteBuf queryPayload(LoginQueryRequestS2CPacket packet) {
        return packet.getPayload();
    }

    static Identifier verifyChannel() {
        return new Identifier("interchat", "verify");
    }

    static UUID accountId(MinecraftClient client) {
        return client.getSession().getProfile().getId();
    }

    static void open(MinecraftClient client, Screen screen) {
        client.setScreen(screen);
    }

    static Screen linkingScreen() {
        return new SaveLevelScreen(text("interchat.auth.linking"));
    }

    static Text text(String key, Object... args) {
        return new TranslatableText(key, args);
    }

    static String translationKey(Text text) {
        return text instanceof TranslatableText ? ((TranslatableText) text).getKey() : null;
    }

    static Object[] translationArgs(Text text) {
        return ((TranslatableText) text).getArgs();
    }

    abstract static class AccountScreenBase extends Screen {
        AccountScreenBase(Text title) {
            super(title);
        }

        @Override
        public void render(MatrixStack matrices, int mouseX, int mouseY, float delta) {
            renderBackground(matrices);
            super.render(matrices, mouseX, mouseY, delta);
        }

        final void button(String key, int y, Runnable action) {
            addDrawableChild(new ButtonWidget(width / 2 - 100, y, 200, 20, text(key), button -> action.run()));
        }

        @Override
        public void onClose() {
            returnToParent();
        }

        abstract void returnToParent();
    }
}
