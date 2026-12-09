package net.azisaba.interchatmod.neoforge;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

final class NeoForgeScreens {
    private NeoForgeScreens() {}

    static Screen current(Minecraft minecraft) {
        return minecraft.gui.screen();
    }

    static void open(Minecraft minecraft, Screen screen) {
        minecraft.gui.setScreen(screen);
    }
}
