package dev.seeruk.bundle.digest.book;

import dev.seeruk.bundle.core.names.PlayerNames;
import dev.seeruk.bundle.text.TextTemplate;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.MinecraftServer;

import java.util.Map;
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
     * Players' names and advancements as they are on the server. Players shown by another name
     * (e.g. a nickname) have their username on hover, as {@code nameHover} says.
     */
    public static Lookups of(MinecraftServer server, TextTemplate nameHover) {
        return new Lookups(id -> name(server, id, nameHover), id -> AdvancementInfo.of(server, id));
    }

    /**
     * The player's name, with their username on hover (filled into {@code nameHover}) if they're
     * shown by another name.
     *
     * @param name      Their name as it's shown, styled for their team.
     * @param username  Their username, if they're shown by another name (e.g. a nickname).
     * @param nameHover The name's tooltip, with {@code ${username}}.
     */
    static Component name(Component name, Optional<String> username, TextTemplate nameHover) {
        if (username.isEmpty()) {
            return name;
        }

        final var hover = nameHover.format(Map.of("username", Component.literal(username.get())));
        return name.copy().withStyle(style -> style.withHoverEvent(new HoverEvent.ShowText(hover)));
    }

    private static Component name(MinecraftServer server, UUID id, TextTemplate nameHover) {
        return name(
            PlayerNames.displayName(server, id),
            PlayerNames.usernameIfRenamed(server, id),
            nameHover
        );
    }
}
