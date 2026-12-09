package net.azisaba.interchatmod.fabric;

import net.azisaba.interchatmod.common.AuthenticatedInterChatMod;
import net.azisaba.interchatmod.common.command.ActorLiteralArgumentBuilder;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ConfirmScreen;
import net.minecraft.client.gui.screen.NoticeScreen;
import net.minecraft.client.gui.screen.Screen;
import org.jetbrains.annotations.NotNull;

import java.util.UUID;

abstract class LegacyInterChatMod extends AuthenticatedInterChatMod {
    @Override
    public final void confirmGuildDeletion(@NotNull String guildName, @NotNull Runnable onConfirm) {
        MinecraftClient minecraft = MinecraftClient.getInstance();
        minecraft.send(() -> {
            Screen parent = minecraft.currentScreen;
            LegacyMinecraft.open(minecraft, new ConfirmScreen(accepted -> {
                LegacyMinecraft.open(minecraft, parent);
                if (accepted) onConfirm.run();
            }, LegacyMinecraft.text("interchat.guild.delete.title"), LegacyMinecraft.text("interchat.guild.delete.prompt", guildName),
                    LegacyMinecraft.text("interchat.guild.delete.confirm"), LegacyMinecraft.text("gui.cancel")));
        });
    }

    private void showResult(Screen parent, String key) {
        showResult(parent, parent, key);
    }

    private void showResult(Screen current, Screen parent, String key) {
        execute(() -> {
            MinecraftClient minecraft = MinecraftClient.getInstance();
            if (minecraft.currentScreen == current) {
                LegacyMinecraft.open(minecraft, new NoticeScreen(() -> LegacyMinecraft.open(minecraft, parent),
                        LegacyMinecraft.text("interchat.auth.title"), LegacyMinecraft.text(key)));
            } else if (minecraft.player != null) {
                minecraft.inGameHud.getChatHud().addMessage(LegacyMinecraft.text(key));
            }
        });
    }

    @Override
    protected final UUID accountId() {
        return LegacyMinecraft.accountId(MinecraftClient.getInstance());
    }

    protected abstract String verifyAddress();

    final ActorLiteralArgumentBuilder accountCommand() {
        ActorLiteralArgumentBuilder command = ActorLiteralArgumentBuilder.literal(this, "interchataccount");
        return command.executes(context -> {
            MinecraftClient minecraft = MinecraftClient.getInstance();
            // ChatScreen closes after dispatching the command.
            minecraft.send(() -> LegacyMinecraft.open(minecraft, accountScreen(minecraft.currentScreen)));
            return 1;
        });
    }

    final void confirmLink(Screen parent) {
        MinecraftClient minecraft = MinecraftClient.getInstance();
        String host = getConfig().getEffectiveApiHost();
        String configured = verifyAddress().trim();
        String address = configured.isEmpty() && API_HOST.equalsIgnoreCase(host) ? VERIFY_HOST : configured;
        if (address.isEmpty()) {
            showResult(parent, "interchat.auth.address_required");
            return;
        }
        LegacyMinecraft.open(minecraft, new ConfirmScreen(accepted -> {
            if (accepted) {
                Screen linking = LegacyMinecraft.linkingScreen();
                if (link(host, request -> LegacyVerificationLogin.run(minecraft, address, request),
                        key -> showResult(linking, parent, key))) {
                    LegacyMinecraft.open(minecraft, linking);
                    return;
                }
            }
            LegacyMinecraft.open(minecraft, parent);
        }, LegacyMinecraft.text("interchat.auth.link"), LegacyMinecraft.text("interchat.auth.consent", host, address)));
    }

    final void confirmUnlink(Screen parent) {
        MinecraftClient minecraft = MinecraftClient.getInstance();
        String host = getConfig().getEffectiveApiHost();
        LegacyMinecraft.open(minecraft, new ConfirmScreen(accepted -> {
            LegacyMinecraft.open(minecraft, parent);
            if (accepted) unlink(host, key -> showResult(parent, key));
        }, LegacyMinecraft.text("interchat.auth.unlink"), LegacyMinecraft.text("interchat.auth.revoke")));
    }

    Screen accountScreen(Screen parent) {
        return new LegacyAccountScreen(this, parent);
    }

    abstract Screen settings(Screen parent);
}
