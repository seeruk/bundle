package dev.seeruk.bundle.digest.book;

import com.mojang.serialization.JavaOps;
import dev.seeruk.bundle.core.config.DistConfigs;
import dev.seeruk.bundle.core.config.ModConfig;
import dev.seeruk.bundle.core.names.PlayerSelection;
import dev.seeruk.bundle.core.stats.StatSelection;
import dev.seeruk.bundle.core.stats.StatUnit;
import dev.seeruk.bundle.core.time.Schedule;
import dev.seeruk.bundle.digest.DigestConfig;
import dev.seeruk.bundle.digest.DigestConfig.Comparison;
import dev.seeruk.bundle.digest.DigestConfig.StatGroup;
import dev.seeruk.bundle.digest.NightHours;
import dev.seeruk.bundle.digest.SeersDigest;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class BookChecksTest {
    private static final DigestConfig CONFIG = new DigestConfig(
        ZoneOffset.UTC,
        Schedule.daily(LocalTime.of(18, 0)),
        new NightHours(LocalTime.MIDNIGHT, LocalTime.of(6, 0)),
        PlayerSelection.of(List.of()),
        List.of(
            new StatGroup("miner", StatSelection.of(List.of("mined")), StatUnit.COUNT),
            new StatGroup("night_owl", StatSelection.of(List.of("night")), StatUnit.DURATION)
        ),
        List.of(new Comparison("pool_volume", StatUnit.COUNT, 2_500))
    );

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    // A book with the given sections, and the given settings replacing its own
    private static BookConfig book(List<Map<String, Object>> sections, Map<String, Object> settings) {
        final var book = new HashMap<String, Object>(Map.of(
            "title", "Seer's Digest",
            "author", "The Editors",
            "date_format", "d MMM yyyy",
            "cover", Map.of("template", "${title} #${issue.number}"),
            "contents", Map.of("title", "Contents", "entry", "${section} - ${page}", "hover", "Go to page ${page}"),
            "continued", " (cont.)",
            "name_hover", "Username: ${username}",
            "sections", sections
        ));
        book.putAll(settings);
        return BookConfig.CODEC.parse(JavaOps.INSTANCE, book).getOrThrow();
    }

    private static List<String> problems(Map<String, Object> section) {
        return BookChecks.problems(book(List.of(section), Map.of()), CONFIG);
    }

    private static Map<String, Object> fixed(String format) {
        return Map.of("id", "fixed", "title", "Fixed", "entries", List.of(Map.of("formats", List.of(format))));
    }

    private static Map<String, Object> listed(String list, Object entry) {
        return Map.of("id", "listed", "title", "Listed", "list", list, "entry", entry);
    }

    @Test
    void findsNothingWrongWithTheShippedBookAndConfig() {
        final var config = DistConfigs.read(SeersDigest.MOD_ID, ModConfig.CONFIG, DigestConfig.CODEC);
        final var book = DistConfigs.read(SeersDigest.MOD_ID, BookConfig.FILE, BookConfig.CODEC);

        assertEquals(List.of(), BookChecks.problems(book, config));
    }

    @Test
    void findsNothingWrongWithEveryKindOfValue() {
        final var problems = problems(fixed(
            "${title} ${issue.dates} ${miner.leader} ${night_owl.leader.value|minutes} ${previous.miner.total|change}"
        ));

        assertEquals(List.of(), problems);
    }

    @Test
    void findsValuesThatDoNotExist() {
        assertEquals(
            List.of("In section fixed, ${minr.total}: there's nothing called minr.total"),
            problems(fixed("${minr.total}"))
        );
    }

    @Test
    void findsFiltersThatCannotBeUsed() {
        assertEquals(
            List.of("In section fixed, ${miner.total|per:moon}: there's no comparison called moon"),
            problems(fixed("${miner.total|per:moon}"))
        );
    }

    @Test
    void findsValuesWhereTheyDoNotExist() {
        final var book = book(List.of(), Map.of("cover", Map.of("template", "${page}")));

        assertEquals(List.of("In the cover, ${page}: there's nothing called page"), BookChecks.problems(book, CONFIG));
    }

    @Test
    void findsValuesOtherThanTheUsernameInTheNameHover() {
        final var book = book(List.of(), Map.of("name_hover", "${username} of ${title}"));

        assertEquals(
            List.of("In the name hover, ${title}: only ${username} can be used here"),
            BookChecks.problems(book, CONFIG)
        );
    }

    @Test
    void findsListValuesOutsideTheirList() {
        assertEquals(
            List.of("In section listed, ${killer}: there's nothing called killer"),
            problems(listed("new_players", List.of("${player} ${killer}")))
        );
    }

    @Test
    void checksEachKeyWithItsOwnItems() {
        final var entry = Map.of("killer", List.of("${advancement}"), "default", List.of("${advancement}"));

        assertEquals(
            List.of("In section listed, ${advancement}: there's nothing called advancement"),
            problems(listed("firsts", entry))
        );
    }

    @Test
    void findsNothingWrongWithDefaultsThatOnlyFitSomeItems() {
        assertEquals(List.of(), problems(listed("leaders", List.of("${value|hours}"))));
    }

    @Test
    void checksRankingsWithTheirGroupsUnit() {
        final var ranking = Map.<String, Object>of(
            "id",
            "ranking",
            "title",
            "Ranking",
            "ranking",
            "miner",
            "entry",
            List.of("${value|hours}")
        );

        assertEquals(
            List.of("In section ranking, ${value|hours}: hours needs a duration, not a count"),
            problems(ranking)
        );
    }
}
