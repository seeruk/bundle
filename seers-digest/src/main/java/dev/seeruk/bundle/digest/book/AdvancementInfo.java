package dev.seeruk.bundle.digest.book;

import net.minecraft.advancements.AdvancementNode;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;

import java.util.Optional;

/**
 * An advancement as it is on the server now.
 *
 * @param title Its title, with its description shown on hover.
 * @param frame Whether it's a task, goal, or challenge.
 * @param depth How many advancements are above it in its tree, so its tab's root is 0.
 */
public record AdvancementInfo(Component title, AdvancementType frame, int depth) {
    /**
     * The advancement with the ID, if it exists and has a display.
     */
    public static Optional<AdvancementInfo> of(MinecraftServer server, String id) {
        final var advancements = server.getAdvancements();
        return Optional.ofNullable(Identifier.tryParse(id))
            .map(advancements::get)
            .flatMap(holder -> holder.value().display().map(display -> new AdvancementInfo(
                display.title().copy().withStyle(style -> style.withHoverEvent(new HoverEvent.ShowText(display.description()))),
                display.type(),
                Optional.ofNullable(advancements.tree().get(holder)).map(AdvancementInfo::depth).orElse(0)
            )));
    }

    // How many advancements are above the node in its tree
    private static int depth(AdvancementNode node) {
        var depth = 0;
        for (var above = node.parent(); above != null; above = above.parent()) {
            depth++;
        }
        return depth;
    }
}
