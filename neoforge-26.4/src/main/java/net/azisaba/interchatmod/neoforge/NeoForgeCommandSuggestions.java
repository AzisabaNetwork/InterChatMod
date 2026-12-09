package net.azisaba.interchatmod.neoforge;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.minecraft.commands.suggestions.SerializableCustomSuggestion;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.neoforged.neoforge.client.ClientCommandHandler;

import java.util.concurrent.CompletableFuture;

final class NeoForgeCommandSuggestions implements SerializableCustomSuggestion {
    private final SuggestionProvider<Object> provider;
    private final Type<NeoForgeCommandSuggestions> type = SerializableCustomSuggestion.singletonType(this);

    private NeoForgeCommandSuggestions(SuggestionProvider<Object> provider) {
        this.provider = provider;
    }

    static SuggestionProvider<Object> wrap(SuggestionProvider<Object> provider) {
        return new NeoForgeCommandSuggestions(provider).toBrigadier();
    }

    @Override
    public Type<NeoForgeCommandSuggestions> type() {
        // NeoForge merges this client-only suggestion directly into the chat completion tree.
        return type;
    }

    @Override
    @SuppressWarnings("unchecked")
    public CompletableFuture<Suggestions> generate(CommandContext<? extends SuggestionContext> context,
                                                    SuggestionsBuilder builder) throws CommandSyntaxException {
        CommandContext<Object> localContext = (CommandContext<Object>) (CommandContext<?>) context;
        return provider.getSuggestions(localContext.copyFor(ClientCommandHandler.getSource()), builder);
    }
}
