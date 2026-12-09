package net.azisaba.interchatmod.fabric;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import net.azisaba.interchatmod.common.AuthenticatedInterChatMod;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.jetbrains.annotations.NotNull;
import org.jspecify.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class ModConfig {
    private static final Path configDir = new File("config").toPath();
    private static final Path configFile = configDir.resolve("interchat.json");
    private static final Gson GSON = new Gson();
    public String apiHost = "";
    public String verifyAddress = "";
    public boolean hideEverything = false;
    public boolean chatWithoutCommand = false;

    public void load() {
        try {
            Path oldFile = configDir.resolve("interchat-config.json5");
            if (Files.exists(oldFile) && !Files.exists(configFile)) {
                Files.copy(oldFile, configFile);
            }
            if (Files.exists(configFile)) {
                JsonObject obj = GSON.fromJson(Files.readString(configFile), JsonObject.class);
                if (obj.has("apiHost")) {
                    apiHost = obj.get("apiHost").getAsString();
                }
                if (obj.has("verifyAddress")) verifyAddress = obj.get("verifyAddress").getAsString();
                hideEverything = obj.get("hideEverything").getAsBoolean();
                chatWithoutCommand = obj.get("chatWithoutCommand").getAsBoolean();
            }
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public @NotNull String getEffectiveApiHost() {
        return apiHost.isEmpty() ? AuthenticatedInterChatMod.API_HOST : apiHost;
    }

    public void save() {
        JsonObject obj = new JsonObject();
        obj.addProperty("apiHost", apiHost);
        obj.addProperty("verifyAddress", verifyAddress);
        obj.addProperty("hideEverything", hideEverything);
        obj.addProperty("chatWithoutCommand", chatWithoutCommand);
        try {
            Files.writeString(configFile, GSON.toJson(obj));
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public @NotNull Screen createConfigScreen(@Nullable Screen parent) {
        ConfigBuilder builder = ConfigBuilder.create()
                .setParentScreen(parent)
                .setTitle(Text.translatable("text.config.interchat-config.title"))
                .setSavingRunnable(() -> {
                    save();
                    Mod.instance.reconnect();
                });
        ConfigEntryBuilder entryBuilder = builder.entryBuilder();
        builder.getOrCreateCategory(Text.translatable("text.config.interchat-config.category.general"))
                .addEntry(entryBuilder.startStrField(Text.translatable("text.config.interchat-config.option.apiHost"), apiHost)
                        .setTooltip(Text.translatable("text.config.interchat-config.option.apiHost.tooltip"))
                        .setDefaultValue("")
                        .setSaveConsumer(apiHost -> this.apiHost = apiHost)
                        .build())
                .addEntry(entryBuilder.startStrField(Text.translatable("text.config.interchat-config.option.verifyAddress"), verifyAddress)
                        .setTooltip(Text.translatable("text.config.interchat-config.option.verifyAddress.tooltip"))
                        .setDefaultValue("")
                        .setSaveConsumer(verifyAddress -> this.verifyAddress = verifyAddress)
                        .build())
                .addEntry(entryBuilder.startBooleanToggle(Text.translatable("text.config.interchat-config.option.hideEverything"), hideEverything)
                        .setTooltip(Text.translatable("text.config.interchat-config.option.hideEverything.tooltip"))
                        .setDefaultValue(false)
                        .setSaveConsumer(hideEverything -> this.hideEverything = hideEverything)
                        .build())
                .addEntry(entryBuilder.startBooleanToggle(Text.translatable("text.config.interchat-config.option.chatWithoutCommand"), chatWithoutCommand)
                        .setDefaultValue(false)
                        .setSaveConsumer(chatWithoutCommand -> this.chatWithoutCommand = chatWithoutCommand)
                        .build());
        return builder.build();
    }
}
