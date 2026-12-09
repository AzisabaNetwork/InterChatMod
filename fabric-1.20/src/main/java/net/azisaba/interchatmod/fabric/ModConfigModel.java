package net.azisaba.interchatmod.fabric;

import io.wispforest.owo.config.annotation.Config;

@Config(name = "interchat-config", wrapperName = "ModConfig")
public class ModConfigModel {
    public String apiHost = "";
    public String verifyAddress = "";
    public boolean hideEverything = false;
    public boolean chatWithoutCommand = false;
}
