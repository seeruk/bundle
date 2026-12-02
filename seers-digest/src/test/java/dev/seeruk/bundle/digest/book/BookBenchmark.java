package dev.seeruk.bundle.digest.book;

import dev.seeruk.bundle.core.benchmark.Benchmark;
import dev.seeruk.bundle.core.benchmark.BenchmarkTest;
import dev.seeruk.bundle.core.config.DistConfigs;
import dev.seeruk.bundle.core.config.ModConfig;
import dev.seeruk.bundle.digest.DigestConfig;
import dev.seeruk.bundle.digest.SeersDigest;
import dev.seeruk.bundle.digest.SyntheticIssues;
import dev.seeruk.bundle.digest.api.Issue;
import dev.seeruk.bundle.text.ReadableColours;
import dev.seeruk.bundle.text.TextTemplate;
import net.minecraft.SharedConstants;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.IntStream;

import static dev.seeruk.bundle.digest.SyntheticIssues.AT;
import static dev.seeruk.bundle.digest.SyntheticIssues.death;
import static dev.seeruk.bundle.digest.SyntheticIssues.issue;
import static dev.seeruk.bundle.digest.SyntheticIssues.players;

public class BookBenchmark {
    // Books are written, laid out, and have their colours made readable from the shipped config,
    // for issues of different sizes. Names and advancements are made up, as there's no server to
    // look them up on.

    private static final TextTemplate NAME_HOVER = TextTemplate.parse("Username: ${username}");

    // Shows every player by a nickname ("Nick<n>"), with their username ("Player<n>") on hover
    private static final Lookups LOOKUPS = lookups(id -> Component.literal(nickname(id)));

    // The same, with each nickname in a light gradient, a colour per character, as nicknames often
    // are, which the page's colours have to darken
    private static final Lookups GRADIENT_LOOKUPS = lookups(id -> gradient(nickname(id)));

    private static DigestConfig config;
    private static BookConfig book;

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        config = DistConfigs.read(SeersDigest.MOD_ID, ModConfig.CONFIG, DigestConfig.CODEC);
        book = DistConfigs.read(SeersDigest.MOD_ID, BookConfig.FILE, BookConfig.CODEC);
    }

    private static Lookups lookups(Function<UUID, Component> nicknames) {
        return new Lookups(
            id -> Lookups.name(
                nicknames.apply(id),
                Optional.of(nicknames.apply(id)),
                Optional.of("Player" + id.getLeastSignificantBits()),
                NAME_HOVER
            ),
            id -> Optional.of(new AdvancementInfo(Component.literal("Advancement " + id), AdvancementType.TASK, 2))
        );
    }

    private static String nickname(UUID id) {
        return "Nickname" + id.getLeastSignificantBits();
    }

    // The text with each character a step further from light yellow (#FFFF55) to light aqua
    // (#55FFFF)
    private static Component gradient(String text) {
        final var gradient = Component.empty();
        for (var index = 0; index < text.length(); index++) {
            final var step = index * 0xAA / text.length();
            final var colour = (0xFF - step) << 16 | 0xFF << 8 | (0x55 + step);
            gradient.append(Component.literal(text.substring(index, index + 1)).withColor(colour));
        }
        return gradient;
    }

    @BenchmarkTest
    void layingOutBooks() {
        // One player who ran around and died once
        final var one = players(1);
        final var quiet = issue(config, 6, one, new Issue.Moments(List.of(death(one.getFirst(), 0)), List.of(), List.of()));
        time("digest.book.quiet_issue", quiet, issue(config, 5, one, Issue.Moments.EMPTY));

        // A fresh world's first issue, where every advancement earned is also a server first
        final var ids = IntStream.range(0, 122).mapToObj(index -> "minecraft:story/a" + index).toList();
        final var firsts = new ArrayList<Issue.First>();
        ids.forEach(id -> firsts.add(new Issue.First(one.getFirst(), "advancement:" + id, AT)));
        final var fresh = issue(config, 1, one, new Issue.Moments(
            IntStream.range(0, 3).mapToObj(index -> death(one.getFirst(), index)).toList(),
            ids.stream().map(id -> new Issue.Earned(one.getFirst(), id, AT)).toList(),
            firsts
        ));
        time("digest.book.fresh_world_issue", fresh, issue(config, 0, one, Issue.Moments.EMPTY));

        // 40 active players, with lots of deaths and advancements
        final var busy = SyntheticIssues.busy(config, 12);
        final var previous = issue(config, 11, busy.activePlayers(), Issue.Moments.EMPTY);
        time("digest.book.busy_issue", busy, previous);

        // The same, with every nickname in a gradient
        time("digest.book.busy_issue_gradients", busy, previous, GRADIENT_LOOKUPS);
    }

    private static void time(String name, Issue issue, Issue previous) {
        time(name, issue, previous, LOOKUPS);
    }

    private static void time(String name, Issue issue, Issue previous, Lookups lookups) {
        Benchmark.time(name, () -> BookLayout
            .layOut(BookWriter.write(issue, Optional.of(previous), config, book, lookups))
            .pages().stream()
            .map(page -> ReadableColours.onLight(ReadableColours.BOOK_PAGE, page))
            .toList());
    }
}
