package net.azisaba.interchatmod.minecraft;

import com.google.gson.Gson;
import com.google.gson.JsonObject;

import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class ModConfig {
    private static final String DEFAULT_API_HOST = "interchat-api.azisaba.net";
    private static final String DEFAULT_VERIFY_ADDRESS = "interchat-verify.azisaba.net";
    private static final Path CONFIG_DIR = new File("config").toPath();
    private static final Path CONFIG_FILE = CONFIG_DIR.resolve("interchat.json");
    private static final Gson GSON = new Gson();
    public volatile String apiHost = "";
    public volatile String verifyAddress = "";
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
                if (obj.has("verifyAddress")) verifyAddress = obj.get("verifyAddress").getAsString();
                hideEverything = obj.get("hideEverything").getAsBoolean();
                chatWithoutCommand = obj.get("chatWithoutCommand").getAsBoolean();
            }
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public @NotNull String getEffectiveApiHost() {
        String host = apiHost.strip();
        return host.isEmpty() ? DEFAULT_API_HOST : host;
    }

    public String getEffectiveVerifyAddress(String host) {
        String address = verifyAddress.strip();
        if (address.isEmpty() && DEFAULT_API_HOST.equalsIgnoreCase(host)) return DEFAULT_VERIFY_ADDRESS;
        return address;
    }

    public void save() {
        JsonObject obj = new JsonObject();
        obj.addProperty("apiHost", apiHost);
        obj.addProperty("verifyAddress", verifyAddress);
        obj.addProperty("hideEverything", hideEverything);
        obj.addProperty("chatWithoutCommand", chatWithoutCommand);
        try {
            Files.createDirectories(CONFIG_DIR);
            Files.writeString(CONFIG_FILE, GSON.toJson(obj));
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }
}
