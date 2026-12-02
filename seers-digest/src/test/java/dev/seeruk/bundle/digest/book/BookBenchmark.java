package dev.seeruk.bundle.digest.book;

import dev.seeruk.bundle.core.benchmark.Benchmark;
import dev.seeruk.bundle.core.benchmark.BenchmarkTest;
import dev.seeruk.bundle.core.config.DistConfigs;
import dev.seeruk.bundle.core.config.ModConfig;
import dev.seeruk.bundle.digest.DigestConfig;
import dev.seeruk.bundle.digest.SeersDigest;
import dev.seeruk.bundle.digest.api.Issue;
import dev.seeruk.bundle.text.TextTemplate;
import net.minecraft.SharedConstants;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;

public class BookBenchmark {
    // Books are written and laid out from the shipped config, for issues of different sizes. Names
    // and advancements are made up, as there's no server to look them up on.

    private static final Instant AT = Instant.parse("2026-11-22T18:00:00Z");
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

    private static List<UUID> players(int count) {
        return IntStream.range(0, count).mapToObj(index -> new UUID(0, index + 1)).toList();
    }

    // An issue where each player scored in every group, and the given moments happened
    private static Issue issue(int number, List<UUID> players, Issue.Moments moments) {
        final var groups = new HashMap<String, Issue.GroupResult>();
        for (final var group : config.groups()) {
            final var totals = players.stream()
                .map(player -> new Issue.PlayerTotal(player, 1_000 + player.getLeastSignificantBits() * 37))
                .toList();
            groups.put(group.id(), new Issue.GroupResult(totals.stream().mapToLong(Issue.PlayerTotal::value).sum(), totals));
        }
        return new Issue(number, "Seer's Digest", "The Editors", AT.minusSeconds(604_800), AT, groups, players, List.of(), moments);
    }

    private static Issue.Death death(UUID player, int index) {
        final var message = new Issue.DeathMessage("death.attack.fall", List.of(new Issue.DeathMessage.Arg.Player(player)));
        return new Issue.Death(player, "minecraft:fall", Optional.empty(), Optional.empty(), message, AT.plusSeconds(index));
    }

    private static WrittenBook write(Issue issue, Issue previous) {
        return BookWriter.write(issue, Optional.of(previous), config, book, LOOKUPS);
    }

    @BenchmarkTest
    void layingOutBooks() {
        // One player who ran around and died once
        final var one = players(1);
        final var quiet = issue(6, one, new Issue.Moments(List.of(death(one.getFirst(), 0)), List.of(), List.of()));
        time("digest.book.quiet_issue", quiet, issue(5, one, Issue.Moments.EMPTY));

        // A fresh world's first issue, where every advancement earned is also a server first
        final var ids = IntStream.range(0, 122).mapToObj(index -> "minecraft:story/a" + index).toList();
        final var firsts = new ArrayList<Issue.First>();
        ids.forEach(id -> firsts.add(new Issue.First(one.getFirst(), "advancement:" + id, AT)));
        final var fresh = issue(1, one, new Issue.Moments(
            IntStream.range(0, 3).mapToObj(index -> death(one.getFirst(), index)).toList(),
            ids.stream().map(id -> new Issue.Earned(one.getFirst(), id, AT)).toList(),
            firsts
        ));
        time("digest.book.fresh_world_issue", fresh, issue(0, one, Issue.Moments.EMPTY));

        // 40 active players, with lots of deaths and advancements
        final var many = players(40);
        final var busy = issue(12, many, new Issue.Moments(
            IntStream.range(0, 150).mapToObj(index -> death(many.get(index % many.size()), index)).toList(),
            IntStream.range(0, 200)
                .mapToObj(index -> new Issue.Earned(many.get(index % many.size()), "minecraft:story/a" + index % 60, AT))
                .toList(),
            List.of()
        ));
        time("digest.book.busy_issue", busy, issue(11, many, Issue.Moments.EMPTY));
    }

    private static void time(String name, Issue issue, Issue previous) {
        Benchmark.time(name, () -> BookLayout.layOut(write(issue, previous)));
    }
}
