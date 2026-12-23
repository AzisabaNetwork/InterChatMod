package net.azisaba.interchatmod.fabric;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.yggdrasil.ProfileResult;
import com.mojang.serialization.JsonOps;
import net.azisaba.interchatmod.common.AbstractWebSocketChatClient;
import net.azisaba.interchatmod.common.VoiceManager;
import net.azisaba.interchatmod.common.commands.ClientGuildVoiceCommand;
import net.azisaba.interchatmod.voice.WebRtcMedia;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.gui.screen.Screen;
import net.azisaba.interchatmod.common.command.CommandManager;
import net.azisaba.interchatmod.common.config.ModConfigAccessor;
import net.azisaba.interchatmod.common.entity.Actor;
import net.azisaba.interchatmod.fabric.entity.FabricClientActor;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.client.util.SkinTextures;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.text.TextCodecs;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.NotNull;

import java.net.URI;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

public class Mod extends LegacyInterChatMod implements ModInitializer {
    public static final net.azisaba.interchatmod.fabric.ModConfig CONFIG = net.azisaba.interchatmod.fabric.ModConfig.createAndLoad();
    public static Mod instance;
    private static final ModConfigAccessor CONFIG_ACCESSOR = new ModConfigAccessorImpl(CONFIG);
    private static final Gson GSON = new Gson();
    private static final Map<UUID, CompletableFuture<GameProfileWithSkin>> playerProfiles = new ConcurrentHashMap<>();

    private static @NotNull CompletableFuture<GameProfileWithSkin> fetchPlayerProfile(@NotNull UUID uuid) {
        if (playerProfiles.containsKey(uuid)) {
            return playerProfiles.get(uuid);
        }
        CompletableFuture<GameProfileWithSkin> future = CompletableFuture.supplyAsync(() -> {
            Optional<GameProfile> profile = Optional.ofNullable(MinecraftClient.getInstance().getSessionService().fetchProfile(uuid, false)).map(ProfileResult::profile);
            if (profile.isEmpty()) {
                throw new NoSuchElementException("Profile with id " + uuid + " does not exist");
            }
            return new GameProfileWithSkin(profile.get(), null);
        });
        playerProfiles.put(uuid, future);
        return future;
    }

    private static Text adventureToMinecraft(Component component) {
        String json = GsonComponentSerializer.gson().serialize(component);
        return TextCodecs.CODEC
                .decode(JsonOps.INSTANCE, GSON.fromJson(json, JsonElement.class))
                .getOrThrow()
                .getFirst();
    }

    @Override
    public void onInitialize() {
        instance = this;
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
                dispatcher.register(accountCommand().getUnsafeLiteralBuilder()));
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
                CommandManager.forEachCommand(command ->
                        dispatcher.register(command.builder(this).getUnsafeLiteralBuilder())));
        ClientCommandRegistrationCallback.EVENT.register(((dispatcher, registryAccess) ->
                dispatcher.register(new ClientGuildVoiceCommand().builder(this).getUnsafeLiteralBuilder())));

        HudRenderCallback.EVENT.register(Identifier.of("interchat", "voice_participants"), (context, tickCounter) -> {
            int x = 29;
            int y = 20;
            TextRenderer font = MinecraftClient.getInstance().textRenderer;
            AbstractWebSocketChatClient localClient = client;
            if (localClient == null) return;
            VoiceManager.Media media = localClient.voice().getMedia();
            if (media == null) return;
            for (VoiceManager.Participant participant : media.getParticipants()) {
                Component playerName =
                        guildMembers.getOrDefault(localClient.voice().getGuild(), Set.of())
                                .stream()
                                .filter(member -> member.uuid().equals(participant.uuid))
                                .findAny()
                                .map(member -> member.nickname() != null ? LegacyComponentSerializer.legacyAmpersand().deserialize(member.nickname()) : Component.text(member.name()))
                                .orElse(Component.text(participant.uuid.toString()));
                SkinTextures skinTextures = DefaultSkinHelper.getSkinTextures(participant.uuid);
                CompletableFuture<GameProfileWithSkin> future = fetchPlayerProfile(participant.uuid);
                if (future.isDone()) {
                    skinTextures = future.resultNow().getSkinTextures();
                }
                PlayerSkinDrawer.draw(context, skinTextures, x - 9, y, 8);
                MutableText text = Text.empty().append(adventureToMinecraft(playerName));
                if (participant.muted) {
                    text.append(Text.literal(" ").append(Text.translatable("interchat.voice.hud.muted").formatted(Formatting.GRAY)));
                }
                context.drawTextWithShadow(font, text, x, y, 0x99FFFFFF);
                y += 9;
            }
        });

        initialize();
    }

    @Override
    public @NotNull Optional<VoiceManager.Media> createMedia() {
        return Optional.of(new WebRtcMedia(t -> getLogger().error("Error caught in WebRTC", t)));
    }

    public static boolean isInAzisaba() {
        ServerInfo serverInfo = MinecraftClient.getInstance().getCurrentServerEntry();
        if (serverInfo == null) return false;
        return serverInfo.address.endsWith(".azisaba.net") || serverInfo.address.equals("azisaba.net");
    }

    public void trySwitch() {
        AbstractWebSocketChatClient stream = client;
        if (stream == null || !stream.isReady()) return;
        ServerInfo serverData = MinecraftClient.getInstance().getCurrentServerEntry();
        if (serverData != null) {
            stream.switchServer(serverData.address);
        }
        IntegratedServer singleServer = MinecraftClient.getInstance().getServer();
        if (singleServer != null) {
            stream.switchServer(singleServer.getSaveProperties().getLevelName());
        }
    }

    @Override
    public @NotNull ModConfigAccessor getConfig() {
        return CONFIG_ACCESSOR;
    }

    @Override
    public @NotNull Actor adaptActor(@NotNull Object actor) {
        return new FabricClientActor((FabricClientCommandSource) actor);
    }

    @Override
    public void execute(@NotNull Runnable runnable) {
        MinecraftClient.getInstance().execute(runnable);
    }

    @Override
    public @NotNull AbstractWebSocketChatClient createWebSocketChatClient(@NotNull URI uri) {
        return new WebSocketChatClient(this, uri);
    }

    @Override
    protected String verifyAddress() {
        return CONFIG.verifyAddress();
    }

    @Override
    Screen settings(Screen parent) {
        return io.wispforest.owo.config.ui.ConfigScreen.create(CONFIG, parent);
    }
}
