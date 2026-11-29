package dev.seeruk.bundle.digest;

import dev.seeruk.bundle.core.config.TestConfigs;
import dev.seeruk.bundle.core.stats.StatSelection;
import dev.seeruk.bundle.core.stats.StatUnit;
import dev.seeruk.bundle.core.testing.EventLog;
import dev.seeruk.bundle.digest.DigestConfig.StatGroup;
import dev.seeruk.bundle.digest.DistributionConfig.Announcement;
import dev.seeruk.bundle.digest.api.DigestEvents;
import dev.seeruk.bundle.digest.api.Issue;
import dev.seeruk.bundle.digest.book.BookConfig;
import dev.seeruk.bundle.text.TextTemplate;
import net.fabricmc.api.ModInitializer;
import net.minecraft.world.scores.Objective;

import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;

import static dev.seeruk.bundle.core.testing.TestTimes.DAILY;

/**
 * Shared helpers for Digest's GameTests. Starts recording published issues when the game starts,
 * so every test's issues are recorded.
 *
 * <p>The scoreboard, the archive, and every player are shared by every test on the server, so each
 * test uses its own period and objective, and only checks its own players.
 */
public final class DigestFixtures implements ModInitializer {
    private static final EventLog<Issue> PUBLISHED = new EventLog<>();

    @Override
    public void onInitialize() {
        DigestEvents.PUBLISHED.register((server, issue) -> PUBLISHED.record(issue));
    }

    /**
     * Every issue published with the given number.
     */
    public static List<Issue> publishedAs(int number) {
        return PUBLISHED.matching(issue -> issue.number() == number);
    }

    /**
     * A config whose issues are published every day at 18:00 (see {@code TestTimes.DAILY}), with
     * one group, called {@code test}, adding up the given objective's scores.
     */
    public static DigestConfig config(Objective objective) {
        return config(List.of(new StatGroup("test", StatSelection.of(List.of("scoreboard:" + objective.getName())), StatUnit.COUNT)));
    }

    /**
     * Like {@link #config(Objective)}, but with no groups, for tests that don't need any stats.
     */
    public static DigestConfig config() {
        return config(List.of());
    }

    private static DigestConfig config(List<StatGroup> groups) {
        return new DigestConfig(
            ZoneOffset.UTC,
            DAILY,
            new NightHours(LocalTime.MIDNIGHT, LocalTime.of(6, 0)),
            groups,
            List.of()
        );
    }

    /**
     * A distribution config where each player can take the given number of copies from lecterns,
     * announcing issues as "<title> #<number> is out" if {@code announce} is true.
     */
    public static DistributionConfig distribution(int copiesPerPlayer, boolean announce) {
        return new DistributionConfig(
            new Announcement(announce, TextTemplate.parse("${title} #${number} is out")),
            copiesPerPlayer
        );
    }

    /**
     * A book titled "Test Digest", whose cover is its title, period, number, and dates on one
     * line, with a Headlines section saying how many played this issue and the last, a Deaths
     * section with each death's message, an Advancements section with an entry per advancement,
     * and a Welcome section with an entry per new player, none of them with a page limit.
     */
    public static BookConfig book() {
        return TestConfigs.parse("""
            title: "Test Digest"
            author: "Tests"
            date_format: "d MMM yyyy"
            cover:
              template: "${title} ${issue.period} #${issue.number}: ${issue.dates}"
            contents:
              title: "Contents"
              entry: "${section} - ${page}"
              hover: "Go to page ${page}"
            continued: " (cont.)"
            sections:
            - id: headlines
              title: "Headlines"
              entries:
              - formats: ["${issue.active|plural:player} played"]
              - formats: ["${previous.issue.active|plural:player} played last time"]
            - id: deaths
              title: "Deaths"
              list: deaths
              entry: ["${message}"]
            - id: advancements
              title: "Advancements"
              list: advancements
              entry: ["${players} earned ${advancement}"]
            - id: welcome
              title: "Welcome"
              list: new_players
              entry: ["Welcome, ${player}!"]
            """, BookConfig.CODEC);
    }
}
