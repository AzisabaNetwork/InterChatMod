package net.azisaba.interchatmod.fabric;

import net.azisaba.interchatmod.minecraft.ModConfig;

import dev.isxander.yacl3.api.ConfigCategory;
import dev.isxander.yacl3.api.Option;
import dev.isxander.yacl3.api.OptionDescription;
import dev.isxander.yacl3.api.YetAnotherConfigLib;
import dev.isxander.yacl3.api.controller.BooleanControllerBuilder;
import dev.isxander.yacl3.api.controller.StringControllerBuilder;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

final class InterChatConfigScreen {
    private static final String OPTION_KEY = "text.config.interchat-config.option.";

    private InterChatConfigScreen() {
    }

    static Screen create(@Nullable Screen parent) {
        ModConfig config = Mod.CONFIG;
        return YetAnotherConfigLib.createBuilder()
                .title(Component.translatable("text.config.interchat-config.title"))
                .category(ConfigCategory.createBuilder()
                        .name(Component.translatable("text.config.interchat-config.category.general"))
                        .option(Option.<String>createBuilder()
                                .name(Component.translatable(OPTION_KEY + "apiHost"))
                                .description(description("apiHost"))
                                .binding("", () -> config.apiHost, value -> config.apiHost = value)
                                .controller(StringControllerBuilder::create)
                                .build())
                        .option(Option.<String>createBuilder()
                                .name(Component.translatable(OPTION_KEY + "verifyAddress"))
                                .description(description("verifyAddress"))
                                .binding("", () -> config.verifyAddress, value -> config.verifyAddress = value)
                                .controller(StringControllerBuilder::create)
                                .build())
                        .option(Option.<Boolean>createBuilder()
                                .name(Component.translatable(OPTION_KEY + "hideEverything"))
                                .description(description("hideEverything"))
                                .binding(false, () -> config.hideEverything, value -> config.hideEverything = value)
                                .controller(option -> BooleanControllerBuilder.create(option).onOffFormatter())
                                .build())
                        .option(Option.<Boolean>createBuilder()
                                .name(Component.translatable(OPTION_KEY + "chatWithoutCommand"))
                                .binding(false, () -> config.chatWithoutCommand, value -> config.chatWithoutCommand = value)
                                .controller(option -> BooleanControllerBuilder.create(option).onOffFormatter())
                                .build())
                        .build())
                .save(() -> {
                    config.save();
                    Mod.instance.reconnect();
                })
                .build()
                .generateScreen(parent);
    }

    private static OptionDescription description(String option) {
        return OptionDescription.of(Component.translatable(OPTION_KEY + option + ".tooltip"));
    }
}
