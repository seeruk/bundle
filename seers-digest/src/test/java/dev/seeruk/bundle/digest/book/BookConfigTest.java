package dev.seeruk.bundle.digest.book;

import com.mojang.serialization.DataResult;
import com.mojang.serialization.JavaOps;
import dev.seeruk.bundle.core.config.DistConfigs;
import dev.seeruk.bundle.core.config.ModConfig;
import dev.seeruk.bundle.core.stats.StatSelection;
import dev.seeruk.bundle.core.stats.StatUnit;
import dev.seeruk.bundle.digest.DigestConfig;
import dev.seeruk.bundle.digest.DigestConfig.StatGroup;
import dev.seeruk.bundle.digest.SeersDigest;
import dev.seeruk.bundle.digest.book.BookConfig.Fixed;
import dev.seeruk.bundle.digest.book.BookConfig.Listed;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class BookConfigTest {
    private static final Map<String, Object> FIXED = Map.of(
        "id",
        "headlines",
        "title",
        "Headlines",
        "entries",
        List.of(Map.of("formats", List.of("Hi")))
    );

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    // A valid book, with the given settings replacing its own
    private static DataResult<BookConfig> parse(Map<String, Object> settings) {
        final var book = new HashMap<String, Object>(Map.of(
            "title", "Seer's Digest",
            "author", "The Editors",
            "date_format", "d MMM yyyy",
            "cover", Map.of("template", "${title}"),
            "contents", Map.of("title", "Contents", "entry", "${section} - ${page}", "hover", "Go to page ${page}"),
            "continued", " (cont.)",
            "name_hover", "Username: ${username}",
            "sections", List.of(FIXED)
        ));
        book.putAll(settings);
        return BookConfig.CODEC.parse(JavaOps.INSTANCE, book);
    }

    private static DataResult<BookConfig> parseSection(Map<String, Object> section) {
        return parse(Map.of("sections", List.of(section)));
    }

    private static Map<String, Object> ranking(String group, Object entry) {
        return Map.of("id", "ranking", "title", "Ranking", "ranking", group, "entry", entry);
    }

    private static Map<String, Object> listed(String list, Object entry) {
        return Map.of("id", "listed", "title", "Listed", "list", list, "entry", entry);
    }

    private static StatGroup group(String id) {
        return new StatGroup(id, StatSelection.of(List.of("minecraft.mined:*")), StatUnit.COUNT);
    }

    @Test
    void readsTheShippedBookWhichOnlyNamesTheShippedGroups() {
        final var config = DistConfigs.read(SeersDigest.MOD_ID, ModConfig.CONFIG, DigestConfig.CODEC);
        final var book = DistConfigs.read(SeersDigest.MOD_ID, BookConfig.FILE, BookConfig.CODEC);

        assertEquals(List.of(), book.unknownGroups(config.groups()));
    }

    @Test
    void refusesFiltersOnThePageInContentsEntries() {
        for (final var entry : List.of("${section} - ${page|at_least:100}", "${section} - ${ page | round }")) {
            final var result = parse(Map.of(
                "contents", Map.of("title", "Contents", "entry", entry, "hover", "Go to page ${page}")
            ));

            assertTrue(result.error().orElseThrow().message().contains("${page} can't have filters"), entry);
        }
    }

    @Test
    void readsContentsEntriesWithAPlainPageAndHoversWithFilters() {
        final var contents = parse(Map.of(
            "contents", Map.of("title", "Contents", "entry", "${section} - ${ page }", "hover", "${page|at_least:100}")
        )).getOrThrow().contents();

        assertEquals("${section} - ${ page }", contents.entry().template());
        assertEquals("${page|at_least:100}", contents.hover().template());
    }

    @Test
    void refusesLineBreaksInTheContinuationLabel() {
        for (final var breakText : List.of("\n", "\r", "\r\n", "\u000B", "\f", "\u0085", "\u2028", "\u2029")) {
            final var result = parse(Map.of("continued", " (continued" + breakText + "here)"));

            assertTrue(result.error().orElseThrow().message().contains("continued must be a single line"));
        }
    }

    @Test
    void readsFixedSectionsWithTheirDefaults() {
        final var section = assertInstanceOf(Fixed.class, parse(Map.of()).getOrThrow().sections().getFirst());

        assertEquals("headlines", section.id());
        assertEquals(0, section.maxPages());
        assertEquals("Hi", section.entries().getFirst().formats().templates().getFirst().template());
    }

    @Test
    void readsListSections() {
        final var section = new HashMap<>(listed("deaths", List.of("${player} died")));
        section.putAll(Map.of(
            "max_pages",
            3,
            "limit",
            10,
            "intro",
            List.of("Deaths"),
            "more",
            List.of("${more} more")
        ));
        final var listed = assertInstanceOf(Listed.class, parseSection(section).getOrThrow().sections().getFirst());

        assertEquals(new ListSource(ListSource.Kind.DEATHS, Optional.empty()), listed.source());
        assertEquals(3, listed.maxPages());
        assertEquals(10, listed.limit());
        assertTrue(listed.intro().isPresent(), "Intro wasn't read");
        assertTrue(listed.more().isPresent(), "More wasn't read");
    }

    @Test
    void readsAGroupsRanking() {
        final var listed = assertInstanceOf(
            Listed.class,
            parseSection(ranking("miner", List.of("${player}"))).getOrThrow().sections().getFirst()
        );

        assertEquals(new ListSource(ListSource.Kind.RANKING, Optional.of("miner")), listed.source());
    }

    @Test
    void refusesListsThatDoNotExist() {
        assertTrue(parseSection(listed("everything", List.of("${player}"))).isError());
        // Rankings use the `ranking` key, not `list: ranking`
        assertTrue(parseSection(listed("ranking", List.of("${player}"))).isError());
    }

    @Test
    void refusesSectionsWithBothAListAndARanking() {
        final var section = new HashMap<>(listed("deaths", List.of("${player}")));
        section.put("ranking", "miner");

        assertTrue(parseSection(section).isError());
    }

    @Test
    void readsLeadersWrittenForEachGroup() {
        final var entry = Map.of("miner", List.of("${player} mined"), "default", List.of("${player}"));
        final var listed = assertInstanceOf(
            Listed.class,
            parseSection(listed("leaders", entry)).getOrThrow().sections().getFirst()
        );

        assertEquals("${player} mined", listed.entry().forKeys(List.of("miner")).templates().getFirst().template());
        assertEquals("${player}", listed.entry().forKeys(List.of("angler")).templates().getFirst().template());
    }

    @Test
    void readsDeathsAdvancementsAndFirstsWrittenForTheirKeys() {
        final var advancements = listed(
            "advancements",
            Map.of("challenge", List.of("${players}"), "default", List.of("${players}"))
        );
        final var firsts = listed("firsts", Map.of("killer", List.of("${killer}"), "default", List.of("${player}")));
        final var deaths = listed("deaths", Map.of("once", List.of("${message}"), "default", List.of("${message}")));

        assertTrue(parseSection(advancements).isSuccess(), "Advancements by frame weren't read");
        assertTrue(parseSection(firsts).isSuccess(), "Firsts by kind weren't read");
        assertTrue(parseSection(deaths).isSuccess(), "Deaths by once weren't read");
    }

    @Test
    void refusesKeysTheListsItemsCantHave() {
        assertTrue(parseSection(listed(
            "advancements",
            Map.of("miner", List.of("${players}"), "default", List.of("${players}"))
        )).isError());
    }

    @Test
    void refusesEntriesWrittenByKeyWithoutADefault() {
        assertTrue(parseSection(listed("leaders", Map.of("miner", List.of("${player}")))).isError());
    }

    @Test
    void refusesEntriesWrittenByKeyForListsWithNoKeys() {
        final var entry = Map.of("miner", List.of("${player}"), "default", List.of("${player}"));

        assertTrue(parseSection(listed("new_players", entry)).isError());
    }

    @Test
    void reportsMistakesOnlyForTheKindOfSectionTheyreIn() {
        final var error = parseSection(Map.of("id", "fixed", "title", "Fixed")).error().orElseThrow().message();

        assertTrue(error.contains("entries"), "Error doesn't say what's missing: " + error);
        assertFalse(error.contains("list"), "Error is about a list section too: " + error);
    }

    @Test
    void refusesEntriesWithNoFormats() {
        assertTrue(parseSection(Map.of(
            "id",
            "empty",
            "title",
            "Empty",
            "entries",
            List.of(Map.of("formats", List.of()))
        )).isError());
    }

    @Test
    void refusesSectionIdsUsedMoreThanOnce() {
        assertTrue(parse(Map.of("sections", List.of(FIXED, FIXED))).isError());
    }

    @Test
    void refusesBookTitlesWithoutRoomForTheIssueNumber() {
        assertTrue(parse(Map.of("title", "a".repeat(25))).isSuccess());
        assertTrue(parse(Map.of("title", "a".repeat(26))).isError());
    }

    @Test
    void refusesDateFormatsThatAreNotDateFormats() {
        assertTrue(parse(Map.of("date_format", "d MMM {")).isError());
    }

    @Test
    void listsTheGroupsItNamesThatAreNotGiven() {
        final var leaders = listed(
            "leaders",
            Map.of("miner", List.of("${player}"), "angler", List.of("${player}"), "default", List.of("${player}"))
        );
        final var book = parse(Map.of(
            "sections",
            List.of(leaders, ranking("farmer", List.of("${player}")))
        )).getOrThrow();

        assertEquals(List.of("farmer"), book.unknownGroups(List.of(group("miner"), group("angler"))));
    }
}
