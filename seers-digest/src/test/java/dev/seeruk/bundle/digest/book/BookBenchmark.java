package dev.seeruk.bundle.digest.book;

import dev.seeruk.bundle.core.benchmark.Benchmark;
import dev.seeruk.bundle.core.benchmark.BenchmarkTest;
import dev.seeruk.bundle.core.config.DistConfigs;
import dev.seeruk.bundle.core.config.ModConfig;
import dev.seeruk.bundle.digest.DigestConfig;
import dev.seeruk.bundle.digest.SeersDigest;
import dev.seeruk.bundle.digest.SyntheticIssues;
import dev.seeruk.bundle.digest.api.Issue;
import dev.seeruk.bundle.text.TextTemplate;
import net.minecraft.SharedConstants;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import static dev.seeruk.bundle.digest.SyntheticIssues.AT;
import static dev.seeruk.bundle.digest.SyntheticIssues.death;
import static dev.seeruk.bundle.digest.SyntheticIssues.issue;
import static dev.seeruk.bundle.digest.SyntheticIssues.players;

public class BookBenchmark {
    // Books are written and laid out from the shipped config, for issues of different sizes. Names
    // and advancements are made up, as there's no server to look them up on.

    private static final TextTemplate NAME_HOVER = TextTemplate.parse("Username: ${username}");

    // Shows every player by a nickname ("Nick<n>"), with their username ("Player<n>") on hover
    private static final Lookups LOOKUPS = new Lookups(
        id -> Lookups.name(
            Component.literal("Nick" + id.getLeastSignificantBits()),
            Optional.of(Component.literal("Nick" + id.getLeastSignificantBits())),
            Optional.of("Player" + id.getLeastSignificantBits()),
            NAME_HOVER
        ),
        id -> Optional.of(new AdvancementInfo(Component.literal("Advancement " + id), AdvancementType.TASK, 2))
    );

    private static DigestConfig config;
    private static BookConfig book;

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        config = DistConfigs.read(SeersDigest.MOD_ID, ModConfig.CONFIG, DigestConfig.CODEC);
        book = DistConfigs.read(SeersDigest.MOD_ID, BookConfig.FILE, BookConfig.CODEC);
    }

    private static WrittenBook write(Issue issue, Issue previous) {
        return BookWriter.write(issue, Optional.of(previous), config, book, LOOKUPS);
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
        time("digest.book.busy_issue", busy, issue(config, 11, busy.activePlayers(), Issue.Moments.EMPTY));
    }

    private static void time(String name, Issue issue, Issue previous) {
        Benchmark.time(name, () -> BookLayout.layOut(write(issue, previous)));
    }
}
