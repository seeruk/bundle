package dev.seeruk.bundle.digest.book;

import dev.seeruk.bundle.core.config.TestConfigs;
import dev.seeruk.bundle.core.names.PlayerSelection;
import dev.seeruk.bundle.core.stats.StatSelection;
import dev.seeruk.bundle.core.stats.StatUnit;
import dev.seeruk.bundle.core.testing.TextChunks;
import dev.seeruk.bundle.core.time.Schedule;
import dev.seeruk.bundle.digest.DigestConfig;
import dev.seeruk.bundle.digest.DigestConfig.Comparison;
import dev.seeruk.bundle.digest.DigestConfig.StatGroup;
import dev.seeruk.bundle.digest.NightHours;
import dev.seeruk.bundle.digest.api.Issue;
import dev.seeruk.bundle.digest.api.Issue.GroupResult;
import dev.seeruk.bundle.digest.api.Issue.PlayerTotal;
import dev.seeruk.bundle.text.TextTemplate;
import net.minecraft.SharedConstants;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class BookWriterTest {
    private static final UUID SEER = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID ALEX = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final Instant STARTED = Instant.parse("2026-11-16T18:00:00Z");
    private static final Instant ENDED = Instant.parse("2026-11-23T18:00:00Z");

    private static final DigestConfig CONFIG = new DigestConfig(
        ZoneOffset.UTC,
        Schedule.daily(LocalTime.of(18, 0)),
        new NightHours(LocalTime.MIDNIGHT, LocalTime.of(6, 0)),
        PlayerSelection.of(List.of()),
        List.of(
            new StatGroup("miner", StatSelection.of(List.of("mined")), StatUnit.COUNT),
            new StatGroup("night_owl", StatSelection.of(List.of("night")), StatUnit.DURATION),
            new StatGroup("angler", StatSelection.of(List.of("fish")), StatUnit.COUNT)
        ),
        List.of(new Comparison("pool_volume", StatUnit.COUNT, 2_500))
    );

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static Issue issue(int number, Map<String, GroupResult> groups, List<UUID> newPlayers, Issue.Moments moments) {
        return new Issue(number, "Seer's Digest", "The Editors", STARTED, ENDED, groups, List.of(SEER, ALEX), newPlayers, moments);
    }

    private static Issue issue() {
        return issue(1);
    }

    private static Issue issue(int number) {
        return issue(number, Map.of(), List.of(), Issue.Moments.EMPTY);
    }

    // Advancements as the server has them, by ID
    private static final Map<String, AdvancementInfo> ADVANCEMENTS = Map.of(
        "test:challenge", advancement("Challenge", AdvancementType.CHALLENGE, 0),
        "test:goal", advancement("Goal", AdvancementType.GOAL, 1),
        "test:shallow_task", advancement("Shallow task", AdvancementType.TASK, 1),
        "test:deep_task", advancement("Deep task", AdvancementType.TASK, 3)
    );

    private static AdvancementInfo advancement(String title, AdvancementType frame, int depth) {
        return new AdvancementInfo(Component.literal(title), frame, depth);
    }

    // A death message whose key isn't translated, so it's used as the format, e.g. "%s fell"
    private static Issue.DeathMessage message(String format, UUID... players) {
        return new Issue.DeathMessage(
            format,
            Arrays.stream(players).<Issue.DeathMessage.Arg>map(Issue.DeathMessage.Arg.Player::new).toList()
        );
    }

    private static Issue.Death death(UUID player, String cause, Optional<String> killer, Instant at) {
        return new Issue.Death(player, cause, killer, Optional.empty(), message("%s died", player), at);
    }

    private static Issue.Death death(UUID player, Optional<String> killer, Instant at) {
        return death(player, "minecraft:fall", killer, at);
    }

    // Deaths of different causes, so each is its own item
    private static Issue.Moments deaths(int count) {
        final var deaths = IntStream.range(0, count)
            .mapToObj(index -> death(SEER, "test:cause_" + index, Optional.empty(), STARTED))
            .toList();
        return new Issue.Moments(deaths, List.of(), List.of());
    }

    // A book written in YAML, as in `book.yml`, with the given sections (as a YAML list)
    private static BookConfig book(String sections) {
        return book("${title} by ${author}\\n${issue.period} #${issue.number}, ${issue.dates}", sections);
    }

    private static BookConfig book(String cover, String sections) {
        return TestConfigs.parse(
            """
                title: "Seer's Digest"
                author: "The Editors"
                date_format: "d MMM yyyy"
                cover:
                  align: centre
                  template: "%s"
                contents:
                  title: "Contents"
                  entry: "${section} - ${page}"
                  hover: "Go to page ${page}"
                continued: " (cont.)"
                name_hover: "Username: ${username}"
                sections:
                %s""".formatted(cover, sections.indent(2)), BookConfig.CODEC
        );
    }

    // A fixed section with each entry's formats (as YAML lists)
    private static String fixed(String... entries) {
        return """
            - id: fixed
              title: "Fixed"
              entries:
            """ + String.join("\n", Arrays.stream(entries).map(entry -> "  - formats: " + entry).toList());
    }

    // A list section with an `intro` that counts its items, and a `more` entry. Its source is
    // written as in `book.yml`, e.g. `list: deaths` or `ranking: miner`.
    private static String listed(String source, int limit, String entry) {
        return """
            - id: listed
              title: "Listed"
              %s
              limit: %d
              intro: ["${count|plural:item}"]
              entry: %s
              more: ["${more} more"]""".formatted(source, limit, entry);
    }

    private static WrittenBook write(Issue issue, BookConfig book) {
        return write(issue, Optional.empty(), book);
    }

    private static WrittenBook write(Issue issue, Optional<Issue> previous, BookConfig book) {
        final var lookup = new Lookups(
            id -> Component.literal(id.equals(SEER) ? "Seer" : "Alex"),
            id -> Optional.ofNullable(ADVANCEMENTS.get(id))
        );
        return BookWriter.write(issue, previous, CONFIG, book, lookup);
    }

    // The first section's entries, as plain text
    private static List<String> entries(WrittenBook written) {
        return written.sections().getFirst().entries().stream().map(Component::getString).toList();
    }

    @Test
    void fillsInTheCover() {
        final var written = write(issue(), book("[]"));

        assertEquals("Seer's Digest by The Editors\nDaily #1, 16 to 23 Nov 2026", written.cover().getString());
        assertTrue(written.centredCover(), "Cover wasn't centred");
    }

    @Test
    void writesDatesAsTheDateFormatSays() {
        final var book = book("${issue.from} to ${issue.to}", "[]");

        assertEquals("16 Nov 2026 to 23 Nov 2026", write(issue(), book).cover().getString());
    }

    @Test
    void leavesCoverPlaceholdersThatDoNotReadWellAsWritten() {
        final var book = book("${title} #${issue.numbr}", "[]");

        assertEquals("Seer's Digest #${issue.numbr}", write(issue(), book).cover().getString());
    }

    @Test
    void fillsInTitles() {
        final var written = write(
            issue(), book("""
                - id: news
                  title: "${issue.period} news"
                  entries: [{formats: ["Hi"]}]""")
        ).sections().getFirst();

        assertEquals("Daily news", written.title().getString());
    }

    @Test
    void fillsInTheContentsWording() {
        final var wording = write(issue(), book("[]")).wording();

        assertEquals("Contents", wording.contents().getString());
        assertEquals(" (cont.)", wording.continued());
        assertEquals("Fixed - 3", wording.entry().apply(Component.literal("Fixed"), 3).getString());
        assertEquals("Go to page 3", wording.goTo().apply(3).getString());
    }

    @Test
    void writesEachEntryInAFormatThatReadsWell() {
        final var written = write(issue(), book(fixed("[\"${nobody}\", \"${issue.active|plural:player} played\"]")));

        assertEquals(List.of("2 players played"), entries(written));
    }

    @Test
    void picksTheSameFormatEveryTimeForTheSameIssue() {
        final var book = book(fixed("[\"One\", \"Two\", \"Three\"]"));

        // Across many issues, so it can't pass by chance
        final var first = IntStream.rangeClosed(1, 50).mapToObj(number -> entries(write(issue(number), book))).toList();
        final var second = IntStream.rangeClosed(1, 50).mapToObj(number -> entries(write(
            issue(number),
            book
        ))).toList();

        assertEquals(first, second);
    }

    @Test
    void picksFromEveryFormatThatReadsWell() {
        final var book = book(fixed("[\"One\", \"Two\", \"Three\", \"${nobody}\"]"));
        final var picked = new HashSet<String>();
        IntStream.rangeClosed(1, 50).forEach(number -> picked.addAll(entries(write(issue(number), book))));

        assertEquals(new HashSet<>(List.of("One", "Two", "Three")), picked);
    }

    @Test
    void leavesOutEntriesAndSectionsWithNothingThatReadsWell() {
        final var written = write(
            issue(), book(fixed("[\"${nobody}\"]") + """
                
                - id: other
                  title: "Other"
                  entries: [{formats: ["Kept"]}, {formats: ["${nobody}"]}]""")
        );

        assertEquals(1, written.sections().size());
        assertEquals(List.of("Kept"), entries(written));
    }

    @Test
    void writesAnEntryForEachItemAfterTheIntro() {
        final var written = write(
            issue(1, Map.of(), List.of(), deaths(2)),
            book(listed("list: deaths", 0, "[\"${player} died\"]"))
        );

        assertEquals(List.of("2 items", "Seer died", "Seer died"), entries(written));
    }

    @Test
    void leavesOutListsWithNoItems() {
        assertEquals(List.of(), write(issue(), book(listed("list: deaths", 0, "[\"${player}\"]"))).sections());
    }

    @Test
    void countsItemsLeftOutByTheLimitAndTheLayout() {
        final var more = write(
            issue(1, Map.of(), List.of(), deaths(5)),
            book(listed("list: deaths", 2, "[\"${player}\"]"))
        )
            .sections().getFirst().more();

        assertEquals(Optional.of("3 more"), more.apply(0).map(Component::getString));
        assertEquals(Optional.of("4 more"), more.apply(1).map(Component::getString));
        // The intro was left out too, which isn't an item
        assertEquals(Optional.of("5 more"), more.apply(3).map(Component::getString));
    }

    @Test
    void countsItemsThatCantBeWrittenAsLeftOut() {
        // Only the zombie's death has a killer to write
        final var deaths = new Issue.Moments(
            List.of(
                death(SEER, Optional.of("minecraft:zombie"), STARTED),
                death(ALEX, Optional.empty(), STARTED)
            ), List.of(), List.of()
        );
        final var section = write(
            issue(1, Map.of(), List.of(), deaths),
            book(listed("list: deaths", 0, "[\"${player} was killed by ${killer}\"]"))
        )
            .sections().getFirst();

        assertEquals(
            List.of("2 items", "Seer was killed by Zombie"),
            section.entries().stream().map(Component::getString).toList()
        );
        assertEquals(Optional.of("1 more"), section.more().apply(0).map(Component::getString));
    }

    @Test
    void leavesOutListsWhereNoItemCanBeWritten() {
        final var written = write(
            issue(1, Map.of(), List.of(), deaths(2)),
            book(listed("list: deaths", 0, "[\"${player} was killed by ${killer}\"]"))
        );

        assertEquals(List.of(), written.sections());
    }

    @Test
    void saysNothingMoreIfNothingWasLeftOut() {
        final var more = write(
            issue(1, Map.of(), List.of(), deaths(2)),
            book(listed("list: deaths", 0, "[\"${player}\"]"))
        )
            .sections().getFirst().more();

        assertEquals(Optional.empty(), more.apply(0));
    }

    @Test
    void writesLeadersInEachGroupsOwnFormatOrTheDefault() {
        final var groups = Map.of(
            "miner", new GroupResult(5, List.of(new PlayerTotal(SEER, 5))),
            "night_owl", new GroupResult(72_000, List.of(new PlayerTotal(ALEX, 72_000))),
            "angler", GroupResult.EMPTY
        );
        final var entry = "{miner: [\"${player} mined ${value|plural:block}\"], default: [\"${group}: ${player}, ${value}\"]}";
        final var written = write(
            issue(1, groups, List.of(), Issue.Moments.EMPTY),
            book(listed("list: leaders", 0, entry))
        );

        // In the config's order, leaving out groups nobody scored in
        assertEquals(List.of("2 items", "Seer mined 5 blocks", "Night owl: Alex, 1"), entries(written));
    }

    @Test
    void movesALeaderBehindTheNextLedBySomeoneElseIfTheirPlayerLedTheOneBefore() {
        final var groups = Map.of(
            "miner", new GroupResult(5, List.of(new PlayerTotal(SEER, 5))),
            "night_owl", new GroupResult(72_000, List.of(new PlayerTotal(SEER, 72_000))),
            "angler", new GroupResult(3, List.of(new PlayerTotal(ALEX, 3)))
        );
        final var written = write(
            issue(1, groups, List.of(), Issue.Moments.EMPTY),
            book(listed("list: leaders", 0, "[\"${group}: ${player}\"]"))
        );

        assertEquals(List.of("3 items", "Miner: Seer", "Angler: Alex", "Night owl: Seer"), entries(written));
    }

    @Test
    void keepsLeadersInTheConfigsOrderOnceOnlyOnePlayerHasLeadsLeft() {
        final var groups = Map.of(
            "miner", new GroupResult(5, List.of(new PlayerTotal(ALEX, 5))),
            "night_owl", new GroupResult(72_000, List.of(new PlayerTotal(SEER, 72_000))),
            "angler", new GroupResult(3, List.of(new PlayerTotal(SEER, 3)))
        );
        final var written = write(
            issue(1, groups, List.of(), Issue.Moments.EMPTY),
            book(listed("list: leaders", 0, "[\"${group}: ${player}\"]"))
        );

        assertEquals(List.of("3 items", "Miner: Alex", "Night owl: Seer", "Angler: Seer"), entries(written));
    }

    @Test
    void ranksAGroupsPlayers() {
        final var groups = Map.of(
            "miner",
            new GroupResult(8, List.of(new PlayerTotal(ALEX, 5), new PlayerTotal(SEER, 3)))
        );
        final var written = write(
            issue(1, groups, List.of(), Issue.Moments.EMPTY),
            book(listed("ranking: miner", 0, "[\"${rank}. ${player}, ${value}\"]"))
        );

        assertEquals(List.of("2 items", "1. Alex, 5", "2. Seer, 3"), entries(written));
    }

    @Test
    void givesGroupsTheirLeadersAndTotals() {
        final var groups = Map.of(
            "miner",
            new GroupResult(8, List.of(new PlayerTotal(ALEX, 5), new PlayerTotal(SEER, 3)))
        );
        final var written = write(
            issue(1, groups, List.of(), Issue.Moments.EMPTY),
            book(fixed(
                "[\"${miner.leader} led ${miner.players} with ${miner.leader.value} of ${miner.total}\"]",
                "[\"${angler.leader}\"]"
            ))
        );

        assertEquals(List.of("Alex led 2 with 5 of 8"), entries(written));
    }

    @Test
    void keepsNamesHoversInTemplates() {
        final var nickname = Component.literal("Seer");
        final var hover = TextTemplate.parse("Username: ${username}");
        final var lookup = new Lookups(
            id -> Lookups.name(nickname, Optional.of("Alex"), hover),
            id -> Optional.empty()
        );
        final var groups = Map.of("miner", new GroupResult(5, List.of(new PlayerTotal(SEER, 5))));
        final var written = BookWriter.write(
            issue(1, groups, List.of(), Issue.Moments.EMPTY),
            Optional.empty(),
            CONFIG,
            book(fixed("[\"<bold>${miner.leader}</bold> led\"]")),
            lookup
        );

        final var entry = written.sections().getFirst().entries().getFirst();
        final var hovers = TextChunks.chunks(entry).stream()
            .filter(chunk -> chunk.text().contains("Seer"))
            .map(chunk -> TextChunks.hoverText(chunk.style()).orElse("none"))
            .toList();
        assertEquals(List.of("Username: Alex"), hovers);
    }

    @Test
    void groupsEachPlayersDeathsOfAKindMostTimesFirst() {
        final var deaths = List.of(
            death(SEER, Optional.of("minecraft:skeleton"), STARTED),
            death(ALEX, Optional.of("minecraft:zombie"), STARTED),
            death(ALEX, Optional.of("minecraft:zombie"), STARTED),
            // Another player's, and another killer's, aren't the same kind
            death(SEER, Optional.of("minecraft:zombie"), STARTED),
            death(ALEX, Optional.of("minecraft:skeleton"), STARTED),
            death(ALEX, Optional.of("minecraft:zombie"), STARTED)
        );
        final var moments = new Issue.Moments(deaths, List.of(), List.of());
        final var written = write(
            issue(1, Map.of(), List.of(), moments),
            book(listed("list: deaths", 0, "[\"${player}, ${killer}, ${times}\"]"))
        );

        // Ties stay in the order they first happened
        assertEquals(
            List.of("4 items", "Alex, Zombie, 3", "Seer, Skeleton, 1", "Seer, Zombie, 1", "Alex, Skeleton, 1"),
            entries(written)
        );
    }

    @Test
    void writesSingleAndRepeatedDeathsInTheirOwnFormats() {
        final var deaths = List.of(
            death(SEER, Optional.empty(), STARTED),
            death(ALEX, Optional.empty(), STARTED),
            death(ALEX, Optional.empty(), STARTED)
        );
        final var moments = new Issue.Moments(deaths, List.of(), List.of());
        final var entry = "{once: [\"${player} once\"], default: [\"${player} ${times} times\"]}";
        final var written = write(issue(1, Map.of(), List.of(), moments), book(listed("list: deaths", 0, entry)));

        assertEquals(List.of("2 items", "Alex 2 times", "Seer once"), entries(written));
    }

    @Test
    void writesDeathMessagesWithPlayersNamesAsTheyAreNow() {
        final var death = new Issue.Death(
            SEER,
            "minecraft:player_attack",
            Optional.of("minecraft:player"),
            Optional.of(ALEX),
            message("%s was beaten by %s", SEER, ALEX),
            STARTED
        );
        final var moments = new Issue.Moments(List.of(death), List.of(), List.of());
        final var written = write(
            issue(1, Map.of(), List.of(), moments),
            book(listed("list: deaths", 0, "[\"${message} (${killer})\"]"))
        );

        // A player who killed them is named, rather than called a player
        assertEquals(List.of("1 item", "Seer was beaten by Alex (Alex)"), entries(written));
    }

    @Test
    void writesEachAdvancementOnceWithEveryoneWhoEarnedItRankedByFrameThenDepth() {
        final var earned = List.of(
            new Issue.Earned(SEER, "test:shallow_task", STARTED),
            new Issue.Earned(SEER, "test:deep_task", STARTED),
            new Issue.Earned(ALEX, "test:goal", STARTED),
            new Issue.Earned(SEER, "test:challenge", STARTED),
            new Issue.Earned(ALEX, "test:shallow_task", STARTED),
            // No longer on the server
            new Issue.Earned(ALEX, "test:removed", STARTED)
        );
        final var moments = new Issue.Moments(List.of(), earned, List.of());
        final var entry = "{challenge: [\"${players} beat ${advancement}\"], default: [\"${players} earned ${advancement}\"]}";
        final var written = write(issue(1, Map.of(), List.of(), moments), book(listed("list: advancements", 0, entry)));

        assertEquals(
            List.of(
                "4 items",
                "Seer beat Challenge",
                "Alex earned Goal",
                "Seer earned Deep task",
                "Seer and Alex earned Shallow task"
            ),
            entries(written)
        );
    }

    @Test
    void writesEachFirstInItsKindsFormat() {
        final var shot = ENDED.minusSeconds(2);
        final var knocked = ENDED.minusSeconds(1);
        final var deaths = List.of(
            new Issue.Death(
                ALEX,
                "minecraft:arrow",
                Optional.of("minecraft:skeleton"),
                Optional.empty(),
                message("%s was shot", ALEX),
                shot
            ),
            new Issue.Death(
                ALEX,
                "minecraft:fall",
                Optional.of("minecraft:skeleton"),
                Optional.empty(),
                message("%s was knocked off", ALEX),
                knocked
            ),
            death(SEER, Optional.empty(), ENDED)
        );
        final var firsts = List.of(
            new Issue.First(SEER, "advancement:test:goal", STARTED),
            new Issue.First(ALEX, "killer:minecraft:skeleton", shot),
            new Issue.First(ALEX, "killer_cause:minecraft:fall/minecraft:skeleton", knocked),
            new Issue.First(SEER, "cause_of_death:minecraft:fall", ENDED)
        );
        final var moments = new Issue.Moments(deaths, List.of(), firsts);
        final var entry = """
            {advancement: ["${player} first earned ${advancement}"], killer: ["${player} first met ${killer}"], \
            killer_cause: ["${message}, new for ${killer}"], default: ["${message} first"]}""";
        final var written = write(issue(1, Map.of(), List.of(), moments), book(listed("list: firsts", 0, entry)));

        assertEquals(
            List.of(
                "4 items",
                "Seer first earned Goal",
                "Seer died first",
                "Alex was knocked off, new for Skeleton",
                "Alex first met Skeleton"
            ),
            entries(written)
        );
    }

    @Test
    void listsChallengeFirstsFirstThenAdvancementAndDeathFirstsInTurnNewestFirst() {
        final var alexDied = STARTED.plusSeconds(2);
        final var seerDied = STARTED.plusSeconds(5);
        final var deaths = List.of(
            death(ALEX, "test:cause_a", Optional.empty(), alexDied),
            death(SEER, "test:cause_b", Optional.empty(), seerDied)
        );
        final var firsts = List.of(
            new Issue.First(SEER, "advancement:test:challenge", STARTED),
            new Issue.First(SEER, "advancement:test:shallow_task", STARTED.plusSeconds(1)),
            new Issue.First(ALEX, "cause_of_death:test:cause_a", alexDied),
            new Issue.First(ALEX, "advancement:test:goal", STARTED.plusSeconds(3)),
            new Issue.First(ALEX, "advancement:test:deep_task", STARTED.plusSeconds(4)),
            new Issue.First(SEER, "cause_of_death:test:cause_b", seerDied)
        );
        final var moments = new Issue.Moments(deaths, List.of(), firsts);
        final var entry = """
            {challenge: ["${player} beat ${advancement}"], advancement: ["${player} earned ${advancement}"], \
            default: ["${message}"]}""";
        final var written = write(issue(1, Map.of(), List.of(), moments), book(listed("list: firsts", 0, entry)));

        assertEquals(
            List.of(
                "6 items",
                "Seer beat Challenge",
                "Alex earned Deep task",
                "Seer died",
                "Alex earned Goal",
                "Alex died",
                "Seer earned Shallow task"
            ),
            entries(written)
        );
    }

    @Test
    void writesAdvancementFirstsInTheirFramesFormatOrTheAdvancementFormat() {
        final var firsts = List.of(
            new Issue.First(SEER, "advancement:test:challenge", STARTED),
            new Issue.First(ALEX, "advancement:test:goal", STARTED)
        );
        final var moments = new Issue.Moments(List.of(), List.of(), firsts);
        final var entry = """
            {challenge: ["${player} first beat ${advancement}"], advancement: ["${player} first earned ${advancement}"], \
            default: ["${player} did something"]}""";
        final var written = write(issue(1, Map.of(), List.of(), moments), book(listed("list: firsts", 0, entry)));

        assertEquals(
            List.of("2 items", "Seer first beat Challenge", "Alex first earned Goal"),
            entries(written)
        );
    }

    // An issue where Seer mined the given number of blocks
    private static Issue mined(int number, long blocks) {
        final var miner = new GroupResult(blocks, List.of(new PlayerTotal(SEER, blocks)));
        return issue(number, Map.of("miner", miner), List.of(), Issue.Moments.EMPTY);
    }

    @Test
    void showsTheLastIssuesValues() {
        final var book = book(fixed(
            "[\"${previous.miner.leader} mined ${previous.miner.total} in issue ${previous.issue.number}\"]"));

        final var written = write(mined(2, 150), Optional.of(mined(1, 100)), book);

        assertEquals(List.of("Seer mined 100 in issue 1"), entries(written));
    }

    @Test
    void comparesNumbersWithTheLastIssues() {
        final var book = book(fixed("[\"Mining was ${miner.total|direction:up:down} ${miner.total|change|percent}\"]"));

        final var written = write(mined(2, 150), Optional.of(mined(1, 100)), book);

        assertEquals(List.of("Mining was up 50%"), entries(written));
    }

    @Test
    void leavesOutComparisonsWithTheLastIssueInTheFirst() {
        final var book = book(fixed(
            "[\"${miner.total|change} more than last time\"]",
            "[\"${previous.miner.total} last time\"]",
            "[\"${miner.total} this time\"]"
        ));

        final var written = write(mined(1, 150), book);

        assertEquals(List.of("150 this time"), entries(written));
    }

    @Test
    void leavesOutComparisonsForAGroupTheLastIssueDidntHave() {
        // As if `miner` was added to the config since issue 1 was published
        final var book = book(fixed(
            "[\"${miner.total|change} more than last time\"]",
            "[\"${previous.miner.total} last time\"]",
            "[\"${miner.total} this time\"]"
        ));

        final var written = write(mined(2, 150), Optional.of(issue(1, Map.of(), List.of(), Issue.Moments.EMPTY)), book);

        assertEquals(List.of("150 this time"), entries(written));
    }

    @Test
    void comparesNumbersWithTheConfigsComparisons() {
        final var book = book(fixed("[\"${miner.total|per:pool_volume} pools\"]"));

        final var written = write(mined(1, 5_000), book);

        assertEquals(List.of("2 pools"), entries(written));
    }
}
