package net.azisaba.interchatmod.neoforge;

import com.mojang.brigadier.suggestion.SuggestionProvider;

final class NeoForgeCommandSuggestions {
    private NeoForgeCommandSuggestions() {
    }

    static SuggestionProvider<Object> wrap(SuggestionProvider<Object> provider) {
        return provider;
    }
}
