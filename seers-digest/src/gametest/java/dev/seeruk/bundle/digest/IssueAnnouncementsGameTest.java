package dev.seeruk.bundle.digest;

import dev.seeruk.bundle.digest.api.Issue;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

import static dev.seeruk.bundle.core.testing.TestPlayers.player;
import static dev.seeruk.bundle.core.testing.TestPlayers.systemMessages;
import static dev.seeruk.bundle.digest.DigestFixtures.book;
import static dev.seeruk.bundle.digest.DigestFixtures.distribution;

public class IssueAnnouncementsGameTest {
    // Announcements go to everyone online, so each test's issue has a random number that no other
    // test's is likely to have, and only messages about it are checked

    private static final Instant AT = Instant.parse("2026-11-22T18:00:00Z");

    private static Issue issue() {
        final var number = ThreadLocalRandom.current().nextInt(1_000_000, Integer.MAX_VALUE);
        return new Issue(number, AT, AT, Map.of(), List.of(), List.of(), Issue.Moments.EMPTY);
    }

    @GameTest
    public void announcesPublishedIssues(GameTestHelper helper) {
        final var player = player(helper);
        final var issue = issue();

        IssueAnnouncements.announcePublished(helper.getLevel().getServer(), distribution(1, true), book(), issue);

        final var expected = "Test Digest #" + issue.number() + " is out";
        helper.assertTrue(systemMessages(player).contains(expected), "Not announced: " + expected);
        helper.succeed();
    }

    @GameTest
    public void announcesNothingWhenDisabled(GameTestHelper helper) {
        final var player = player(helper);
        final var issue = issue();

        IssueAnnouncements.announcePublished(helper.getLevel().getServer(), distribution(1, false), book(), issue);

        final var expected = "Test Digest #" + issue.number() + " is out";
        helper.assertFalse(systemMessages(player).contains(expected), "Announced anyway");
        helper.succeed();
    }
}
