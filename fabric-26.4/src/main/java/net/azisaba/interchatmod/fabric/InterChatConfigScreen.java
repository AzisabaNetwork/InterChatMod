package net.azisaba.interchatmod.fabric;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

final class InterChatConfigScreen extends Screen {
    private static final String OPTION_KEY = "text.config.interchat-config.option.";
    private static final int FIELD_WIDTH = 240;

    private final @Nullable Screen parent;
    private final HeaderAndFooterLayout layout = new HeaderAndFooterLayout(this);
    private EditBox apiHost;
    private EditBox apiKey;
    private CycleButton<Boolean> hideEverything;
    private CycleButton<Boolean> chatWithoutCommand;

    InterChatConfigScreen(@Nullable Screen parent) {
        super(Component.translatable("text.config.interchat-config.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        ModConfig config = Mod.CONFIG;
        layout.addTitleHeader(title, font);
        LinearLayout fields = layout.addToContents(LinearLayout.vertical().spacing(6));
        apiHost = addTextField(fields, "apiHost", config.apiHost);
        apiKey = addTextField(fields, "apiKey", config.apiKey);
        hideEverything = fields.addChild(CycleButton.onOffBuilder(config.hideEverything)
                .withTooltip(value -> Tooltip.create(Component.translatable(OPTION_KEY + "hideEverything.tooltip")))
                .create(0, 0, FIELD_WIDTH, 20, Component.translatable(OPTION_KEY + "hideEverything")));
        chatWithoutCommand = fields.addChild(CycleButton.onOffBuilder(config.chatWithoutCommand)
                .create(0, 0, FIELD_WIDTH, 20, Component.translatable(OPTION_KEY + "chatWithoutCommand")));

        LinearLayout controls = layout.addToFooter(LinearLayout.horizontal().spacing(8));
        controls.addChild(Button.builder(CommonComponents.GUI_DONE, button -> save()).width(116).build());
        controls.addChild(Button.builder(CommonComponents.GUI_CANCEL, button -> onClose()).width(116).build());
        layout.visitWidgets(this::addRenderableWidget);
        repositionElements();
    }

    private EditBox addTextField(LinearLayout fields, String key, String value) {
        Component label = Component.translatable(OPTION_KEY + key);
        fields.addChild(new StringWidget(label, font));
        EditBox field = fields.addChild(new EditBox(font, FIELD_WIDTH, 20, label));
        field.setMaxLength(Math.max(4096, value.length()));
        field.setValue(value);
        field.setTooltip(Tooltip.create(Component.translatable(OPTION_KEY + key + ".tooltip")));
        return field;
    }

    @Override
    protected void repositionElements() {
        layout.arrangeElements();
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    private void save() {
        ModConfig config = Mod.CONFIG;
        config.apiHost = apiHost.getValue();
        config.apiKey = apiKey.getValue();
        config.hideEverything = hideEverything.getValue();
        config.chatWithoutCommand = chatWithoutCommand.getValue();
        config.save();
        Mod.instance.reconnect();
        onClose();
    }
}
