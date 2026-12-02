package dev.seeruk.bundle.digest;

import dev.seeruk.bundle.digest.api.Issue;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;

/**
 * Made-up issues for benchmarks, shaped like real ones. Players are numbered from 1.
 */
public final class SyntheticIssues {
    /** When every made-up issue was published. */
    public static final Instant AT = Instant.parse("2026-11-22T18:00:00Z");

    private SyntheticIssues() {}

    public static List<UUID> players(int count) {
        return IntStream.range(0, count).mapToObj(index -> new UUID(0, index + 1)).toList();
    }

    /**
     * An issue covering the week before {@link #AT}, where each player scored in every group, and
     * the given moments happened.
     *
     * @param config  The config whose groups the players scored in.
     * @param number  The issue's number.
     * @param players Who was active.
     * @param moments What happened.
     */
    public static Issue issue(DigestConfig config, int number, List<UUID> players, Issue.Moments moments) {
        final var groups = new HashMap<String, Issue.GroupResult>();
        for (final var group : config.groups()) {
            final var totals = players.stream()
                .map(player -> new Issue.PlayerTotal(player, 1_000 + player.getLeastSignificantBits() * 37))
                .toList();
            groups.put(group.id(), new Issue.GroupResult(totals.stream().mapToLong(Issue.PlayerTotal::value).sum(), totals));
        }
        return new Issue(number, "Seer's Digest", "The Editors", AT.minusSeconds(604_800), AT, groups, players, List.of(), moments);
    }

    /**
     * An issue where 40 players were active, with 150 deaths and 200 advancements between them.
     *
     * @param config The config whose groups the players scored in.
     * @param number The issue's number.
     */
    public static Issue busy(DigestConfig config, int number) {
        final var players = players(40);
        return issue(config, number, players, new Issue.Moments(
            IntStream.range(0, 150).mapToObj(index -> death(players.get(index % players.size()), index)).toList(),
            IntStream.range(0, 200)
                .mapToObj(index -> new Issue.Earned(players.get(index % players.size()), "minecraft:story/a" + index % 60, AT))
                .toList(),
            List.of()
        ));
    }

    /**
     * The player falling to their death, the given number of seconds after {@link #AT}.
     */
    public static Issue.Death death(UUID player, int index) {
        final var message = new Issue.DeathMessage("death.attack.fall", List.of(new Issue.DeathMessage.Arg.Player(player)));
        return new Issue.Death(player, "minecraft:fall", Optional.empty(), Optional.empty(), message, AT.plusSeconds(index));
    }
}
