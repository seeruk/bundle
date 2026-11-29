package dev.seeruk.bundle.digest.book;

import dev.seeruk.bundle.core.names.PlayerNames;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

/**
 * What a book looks up as it's written, so a newly written issue shows things as they are now, not
 * as they were.
 *
 * @param names        Gives each player's name.
 * @param advancements Gives each advancement by ID, if it exists and has a display.
 */
public record Lookups(Function<UUID, Component> names, Function<String, Optional<AdvancementInfo>> advancements) {
    /**
     * Players' names and advancements as they are on the server.
     */
    public static Lookups of(MinecraftServer server) {
        return new Lookups(id -> PlayerNames.displayName(server, id), id -> AdvancementInfo.of(server, id));
    }
}
