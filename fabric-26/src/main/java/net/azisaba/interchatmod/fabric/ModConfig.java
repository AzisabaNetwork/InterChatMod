package net.azisaba.interchatmod.fabric;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import net.azisaba.interchatmod.common.util.Constants;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;
import org.jspecify.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class ModConfig {
    private static final Path CONFIG_DIR = new File("config").toPath();
    private static final Path CONFIG_FILE = CONFIG_DIR.resolve("interchat.json");
    private static final Gson GSON = new Gson();
    public String apiHost = "";
    public String apiKey = "";
    public boolean hideEverything = false;
    public boolean chatWithoutCommand = false;

    public void load() {
        try {
            Path oldFile = CONFIG_DIR.resolve("interchat-config.json5");
            if (Files.exists(oldFile) && !Files.exists(CONFIG_FILE)) {
                Files.copy(oldFile, CONFIG_FILE);
            }
            if (Files.exists(CONFIG_FILE)) {
                JsonObject obj = GSON.fromJson(Files.readString(CONFIG_FILE), JsonObject.class);
                if (obj.has("apiHost")) {
                    apiHost = obj.get("apiHost").getAsString();
                }
                apiKey = obj.get("apiKey").getAsString();
                hideEverything = obj.get("hideEverything").getAsBoolean();
                chatWithoutCommand = obj.get("chatWithoutCommand").getAsBoolean();
            }
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public @NotNull String getEffectiveApiHost() {
        return apiHost.isEmpty() ? Constants.DEFAULT_API_HOST : apiHost;
    }

    public void save() {
        JsonObject obj = new JsonObject();
        obj.addProperty("apiHost", apiHost);
        obj.addProperty("apiKey", apiKey);
        obj.addProperty("hideEverything", hideEverything);
        obj.addProperty("chatWithoutCommand", chatWithoutCommand);
        try {
            Files.createDirectories(CONFIG_DIR);
            Files.writeString(CONFIG_FILE, GSON.toJson(obj));
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public @NotNull Screen createConfigScreen(@Nullable Screen parent) {
        ConfigBuilder builder = ConfigBuilder.create()
                .setParentScreen(parent)
                .setTitle(Component.translatable("text.config.interchat-config.title"))
                .setSavingRunnable(() -> {
                    save();
                    Mod.instance.reconnect();
                });
        ConfigEntryBuilder entryBuilder = builder.entryBuilder();
        builder.getOrCreateCategory(Component.translatable("text.config.interchat-config.category.general"))
                .addEntry(entryBuilder.startStrField(Component.translatable("text.config.interchat-config.option.apiHost"), apiHost)
                        .setTooltip(Component.translatable("text.config.interchat-config.option.apiHost.tooltip"))
                        .setDefaultValue("")
                        .setSaveConsumer(apiHost -> this.apiHost = apiHost)
                        .build())
                .addEntry(entryBuilder.startStrField(Component.translatable("text.config.interchat-config.option.apiKey"), apiKey)
                        .setTooltip(Component.translatable("text.config.interchat-config.option.apiKey.tooltip"))
                        .setDefaultValue("")
                        .setSaveConsumer(apiKey -> this.apiKey = apiKey)
                        .build())
                .addEntry(entryBuilder.startBooleanToggle(Component.translatable("text.config.interchat-config.option.hideEverything"), hideEverything)
                        .setTooltip(Component.translatable("text.config.interchat-config.option.hideEverything.tooltip"))
                        .setDefaultValue(false)
                        .setSaveConsumer(hideEverything -> this.hideEverything = hideEverything)
                        .build())
                .addEntry(entryBuilder.startBooleanToggle(Component.translatable("text.config.interchat-config.option.chatWithoutCommand"), chatWithoutCommand)
                        .setDefaultValue(false)
                        .setSaveConsumer(chatWithoutCommand -> this.chatWithoutCommand = chatWithoutCommand)
                        .build());
        return builder.build();
    }
}
