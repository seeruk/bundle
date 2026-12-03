package dev.seeruk.bundle.digest;

import dev.seeruk.bundle.digest.api.Issue;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.item.component.WrittenBookContent;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static dev.seeruk.bundle.digest.DigestFixtures.forgetBook;
import static dev.seeruk.bundle.digest.DigestFixtures.forgetSummary;

public class ArchiveGameTest {
    // The archive is shared by the whole test server, so each test adds its own issues after the
    // others'

    private static final Instant AT = Instant.parse("2026-11-21T18:00:00Z");

    private static Issue issue(MinecraftServer server) {
        return new Issue(Archive.nextIssueNumber(server), "Test Digest", "Tests", AT, AT, Map.of(), List.of(), List.of(), Issue.Moments.EMPTY);
    }

    private static WrittenBookContent book(String title) {
        return new WrittenBookContent(Filterable.passThrough(title), "Tests", 0, List.of(), true);
    }

    @GameTest
    public void keepsEachIssuesBookAsItWasAdded(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var first = issue(server);
        Archive.add(server, first, book("First"));
        final var second = issue(server);
        Archive.add(server, second, book("Second"));

        helper.assertValueEqual(Archive.book(server, first.number()), Optional.of(book("First")), "first");
        helper.assertValueEqual(Archive.book(server, second.number()), Optional.of(book("Second")), "second");
        helper.succeed();
    }

    @GameTest
    public void onlyAddedIssuesExist(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var added = issue(server);
        Archive.add(server, added, book("Added"));

        helper.assertTrue(Archive.exists(server, added.number()), "Added issue doesn't exist");
        helper.assertFalse(Archive.exists(server, added.number() + 1), "Next issue exists");
        helper.succeed();
    }

    @GameTest
    public void keepsEachIssueAndWhatsShownAboutIt(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var first = issue(server);
        Archive.add(server, first, book("First"));
        final var second = issue(server);
        Archive.add(server, second, book("Second"));

        final var summaries = Archive.summaries(server);
        helper.assertValueEqual(Archive.get(server, first.number()), Optional.of(first), "first");
        helper.assertValueEqual(Archive.latest(server), Optional.of(IssueSummary.of(second)), "latest");
        helper.assertValueEqual(
            summaries.subList(summaries.size() - 2, summaries.size()),
            List.of(IssueSummary.of(first), IssueSummary.of(second)),
            "last two summaries"
        );
        helper.assertValueEqual(Archive.nextIssueNumber(server), second.number() + 1, "next number");
        helper.succeed();
    }

    @GameTest
    public void addsNoBooksToIssuesThatHaveOne(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var issue = issue(server);
        Archive.add(server, issue, book("Published"));

        Archive.addMissingBooks(server, missing -> book("Laid out again"));

        helper.assertValueEqual(Archive.book(server, issue.number()), Optional.of(book("Published")), "book");
        helper.succeed();
    }

    @GameTest
    public void addsBooksForIssuesThatAreMissingThem(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var issue = issue(server);
        Archive.add(server, issue, book("Published"));
        forgetBook(helper, issue.number());

        Archive.addMissingBooks(server, missing -> book("Laid out again"));

        helper.assertValueEqual(Archive.book(server, issue.number()), Optional.of(book("Laid out again")), "book");
        helper.succeed();
    }

    @GameTest
    public void numbersIssuesAfterSavedIssuesMissingFromTheSummaries(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var issue = issue(server);
        Archive.add(server, issue, book("Published"));
        server.overworld().getDataStorage().saveAndJoin();
        forgetSummary(helper, issue.number());

        helper.assertValueEqual(Archive.nextIssueNumber(server), issue.number() + 1, "next number");
        helper.succeed();
    }

    @GameTest
    public void addsSummariesForSavedIssuesMissingFromThem(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var first = issue(server);
        Archive.add(server, first, book("First"));
        final var second = issue(server);
        Archive.add(server, second, book("Second"));
        server.overworld().getDataStorage().saveAndJoin();
        forgetSummary(helper, first.number());

        Archive.addMissingSummaries(server);

        final var summaries = Archive.summaries(server);
        helper.assertValueEqual(
            summaries.subList(summaries.size() - 2, summaries.size()),
            List.of(IssueSummary.of(first), IssueSummary.of(second)),
            "last two summaries"
        );
        helper.succeed();
    }
}
