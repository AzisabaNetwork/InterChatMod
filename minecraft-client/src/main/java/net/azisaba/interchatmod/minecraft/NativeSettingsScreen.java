package net.azisaba.interchatmod.minecraft;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

public final class NativeSettingsScreen extends MinecraftClientPlatform.MenuScreen {
    private static final String PREFIX = "text.config.interchat-config.option.";
    private final MinecraftInterChatMod mod;
    private final Screen parent;
    private String apiHost;
    private String verifyAddress;
    private boolean hideEverything;
    private boolean chatWithoutCommand;

    public NativeSettingsScreen(MinecraftInterChatMod mod, Screen parent) {
        super(Component.translatable("text.config.interchat-config.title"));
        this.mod = mod;
        this.parent = parent;
        apiHost = mod.config.apiHost;
        verifyAddress = mod.config.verifyAddress;
        hideEverything = mod.config.hideEverything;
        chatWithoutCommand = mod.config.chatWithoutCommand;
    }

    @Override
    protected void init() {
        int top = height / 2 - 82;
        addTextField("apiHost", apiHost, top, value -> apiHost = value);
        addTextField("verifyAddress", verifyAddress, top + 36, value -> verifyAddress = value);
        addToggle("hideEverything", top + 72, () -> hideEverything, value -> hideEverything = value);
        addToggle("chatWithoutCommand", top + 96, () -> chatWithoutCommand, value -> chatWithoutCommand = value);
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), button -> save())
                .bounds(width / 2 - 100, top + 124, 200, 20).build());
    }

    private void addTextField(String key, String value, int top, Consumer<String> update) {
        Component label = Component.translatable(PREFIX + key);
        int left = width / 2 - 100;
        StringWidget labelWidget = new StringWidget(label, font);
        labelWidget.setX(left);
        labelWidget.setY(top);
        addRenderableWidget(labelWidget);
        EditBox field = new EditBox(font, left, top + 12, 200, 20, label);
        field.setMaxLength(255);
        field.setValue(value);
        field.setResponder(update);
        addRenderableWidget(field);
    }

    private void addToggle(String key, int top, BooleanSupplier get, Consumer<Boolean> set) {
        addRenderableWidget(Button.builder(toggleLabel(key, get.getAsBoolean()), button -> {
            set.accept(!get.getAsBoolean());
            button.setMessage(toggleLabel(key, get.getAsBoolean()));
        }).bounds(width / 2 - 100, top, 200, 20).build());
    }

    private Component toggleLabel(String key, boolean enabled) {
        return Component.translatable(PREFIX + key).append(": ")
                .append(Component.translatable(enabled ? "options.on" : "options.off"));
    }

    private void save() {
        mod.config.apiHost = apiHost.strip();
        mod.config.verifyAddress = verifyAddress.strip();
        mod.config.hideEverything = hideEverything;
        mod.config.chatWithoutCommand = chatWithoutCommand;
        mod.config.save();
        mod.reconnect();
        onClose();
    }

    @Override
    public void onClose() {
        mod.openScreen(parent);
    }
}
