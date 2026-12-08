package net.azisaba.interchatmod.fabric;

import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

final class InterChatConfigScreen {
    private InterChatConfigScreen() {
    }

    static Screen create(@Nullable Screen parent) {
        ModConfig config = Mod.CONFIG;
        ConfigBuilder builder = ConfigBuilder.create()
                .setParentScreen(parent)
                .setTitle(Component.translatable("text.config.interchat-config.title"))
                .setSavingRunnable(() -> {
                    config.save();
                    Mod.instance.reconnect();
                });
        ConfigEntryBuilder entryBuilder = builder.entryBuilder();
        builder.getOrCreateCategory(Component.translatable("text.config.interchat-config.category.general"))
                .addEntry(entryBuilder.startStrField(Component.translatable("text.config.interchat-config.option.apiHost"), config.apiHost)
                        .setTooltip(Component.translatable("text.config.interchat-config.option.apiHost.tooltip"))
                        .setDefaultValue("")
                        .setSaveConsumer(apiHost -> config.apiHost = apiHost)
                        .build())
                .addEntry(entryBuilder.startStrField(Component.translatable("text.config.interchat-config.option.verifyAddress"), config.verifyAddress)
                        .setTooltip(Component.translatable("text.config.interchat-config.option.verifyAddress.tooltip"))
                        .setDefaultValue("")
                        .setSaveConsumer(verifyAddress -> config.verifyAddress = verifyAddress)
                        .build())
                .addEntry(entryBuilder.startBooleanToggle(Component.translatable("text.config.interchat-config.option.hideEverything"), config.hideEverything)
                        .setTooltip(Component.translatable("text.config.interchat-config.option.hideEverything.tooltip"))
                        .setDefaultValue(false)
                        .setSaveConsumer(hideEverything -> config.hideEverything = hideEverything)
                        .build())
                .addEntry(entryBuilder.startBooleanToggle(Component.translatable("text.config.interchat-config.option.chatWithoutCommand"), config.chatWithoutCommand)
                        .setDefaultValue(false)
                        .setSaveConsumer(chatWithoutCommand -> config.chatWithoutCommand = chatWithoutCommand)
                        .build());
        return builder.build();
    }
}
