package net.azisaba.interchatmod.common.commands;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.azisaba.interchatmod.common.InterChatMod;
import net.azisaba.interchatmod.common.VoiceManager;
import net.azisaba.interchatmod.common.command.ActorLiteralArgumentBuilder;
import net.azisaba.interchatmod.common.command.InterChatCommand;
import net.azisaba.interchatmod.common.model.Guild;
import net.kyori.adventure.text.Component;
import org.jetbrains.annotations.NotNull;

import java.util.Optional;

import static net.azisaba.interchatmod.common.command.CommandManager.argument;
import static net.azisaba.interchatmod.common.command.CommandManager.literal;

public class ClientGuildVoiceCommand implements InterChatCommand {
    @Override
    public @NotNull ActorLiteralArgumentBuilder builder(@NotNull InterChatMod mod) {
        return literal(mod, "guildvoice")
                .then(literal(mod, "join")
                        .then(argument(mod, "guild", StringArgumentType.word())
                                .suggests((ctx, builder) -> InterChatCommand.suggestMatching(mod.getGuilds().stream().map(Guild::name), builder))
                                .executes(ctx -> {
                                    if (mod.getWebSocketChatClient().voice().getMedia() != null) {
                                        ctx.getSource().sendError(Component.translatable("interchat.voice.already_connected"));
                                        return 0;
                                    }
                                    String guildName = StringArgumentType.getString(ctx, "guild");
                                    Guild guild = mod.getGuilds().stream().filter(g -> g.name().equalsIgnoreCase(guildName)).findAny().orElse(null);
                                    if (guild == null) {
                                        ctx.getSource().sendError(Component.translatable("generic.guild_not_found", Component.text(guildName)));
                                        return 0;
                                    }
                                    Optional<VoiceManager.Media> mediaOptional = mod.createMedia();
                                    if (!mediaOptional.isPresent()) {
                                        // command should not be registered in unsupported versions, but it serves as a fallback
                                        ctx.getSource().sendError(Component.translatable("interchat.voice.unsupported"));
                                        return 0;
                                    }
                                    mod.getWebSocketChatClient().voice().join(guild.id(), mediaOptional.get());
                                    ctx.getSource().sendFeedback(Component.translatable("interchat.voice.connected"));
                                    return 1;
                                })
                        )
                )
                .then(literal(mod, "leave")
                        .executes(ctx -> {
                            if (mod.getWebSocketChatClient().voice().getMedia() == null) {
                                ctx.getSource().sendError(Component.translatable("interchat.voice.not_connected"));
                                return 0;
                            }
                            mod.getWebSocketChatClient().voice().leave();
                            ctx.getSource().sendFeedback(Component.translatable("interchat.voice.disconnected"));
                            return 1;
                        })
                )
                .then(literal(mod, "mute")
                        .then(argument(mod, "new_state", BoolArgumentType.bool())
                                .executes(ctx -> {
                                    if (mod.getWebSocketChatClient().voice().getMedia() == null) {
                                        ctx.getSource().sendError(Component.translatable("interchat.voice.not_connected"));
                                        return 0;
                                    }
                                    boolean newState = BoolArgumentType.getBool(ctx, "new_state");
                                    mod.getWebSocketChatClient().voice().mute(newState);
                                    if (newState) {
                                        ctx.getSource().sendFeedback(Component.translatable("interchat.voice.muted"));
                                    } else {
                                        ctx.getSource().sendFeedback(Component.translatable("interchat.voice.unmuted"));
                                    }
                                    return 1;
                                })
                        )
                        .executes(ctx -> {
                            if (mod.getWebSocketChatClient().voice().getMedia() == null) {
                                ctx.getSource().sendError(Component.translatable("interchat.voice.not_connected"));
                                return 0;
                            }
                            boolean newState = !mod.getWebSocketChatClient().voice().isMuted();
                            mod.getWebSocketChatClient().voice().mute(newState);
                            if (newState) {
                                ctx.getSource().sendFeedback(Component.translatable("interchat.voice.muted"));
                            } else {
                                ctx.getSource().sendFeedback(Component.translatable("interchat.voice.unmuted"));
                            }
                            return 1;
                        })
                )
                ;
    }
}
