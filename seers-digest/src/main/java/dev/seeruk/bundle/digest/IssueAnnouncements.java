package dev.seeruk.bundle.digest;

import dev.seeruk.bundle.digest.api.Issue;
import dev.seeruk.bundle.digest.book.BookConfig;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;

import java.util.Map;

/**
 * Chat messages about issues, sent to everyone online.
 */
public final class IssueAnnouncements {
    private IssueAnnouncements() {}

    /**
     * Tells everyone the issue's been published, if the announcement's enabled.
     */
    public static void announcePublished(
        MinecraftServer server,
        DistributionConfig distribution,
        BookConfig book,
        Issue issue
    ) {
        final var announcement = distribution.announcement();
        if (!announcement.enabled()) {
            return;
        }

        final var message = announcement.format().format(Map.of(
            "title", Component.literal(book.title()),
            "number", Component.literal(String.valueOf(issue.number()))
        ));
        server.getPlayerList().broadcastSystemMessage(message, false);
    }
}
