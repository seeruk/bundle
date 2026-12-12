package dev.seeruk.bundle.digest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.seeruk.bundle.core.names.PlayerSelection;
import dev.seeruk.bundle.core.stats.StatSelection;
import dev.seeruk.bundle.core.stats.StatUnit;
import dev.seeruk.bundle.core.time.Schedule;
import dev.seeruk.bundle.core.time.TimeCodecs;
import dev.seeruk.bundle.digest.book.BookConfig.ListEntry;

import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * @param timezone        The time zone the schedule and night hours are in.
 * @param schedule        When each issue is published, covering everything since the one before.
 * @param nightHours      When players playing count as night owls.
 * @param excludedPlayers Players whose stats and moments are left out of issues.
 * @param groups          The stats each issue adds up, for every player who isn't excluded.
 * @param comparisons     Real things stats can be compared with, e.g. the distance to the moon.
 */
public record DigestConfig(
    ZoneId timezone,
    Schedule schedule,
    NightHours nightHours,
    PlayerSelection excludedPlayers,
    List<StatGroup> groups,
    List<Comparison> comparisons
) {
    public static final Codec<DigestConfig> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        TimeCodecs.ZONE.fieldOf("timezone").forGetter(DigestConfig::timezone),
        Schedule.CODEC.fieldOf("schedule").forGetter(DigestConfig::schedule),
        NightHours.CODEC.fieldOf("night_hours").forGetter(DigestConfig::nightHours),
        PlayerSelection.CODEC.fieldOf("excluded_players").forGetter(DigestConfig::excludedPlayers),
        StatGroup.CODEC.listOf()
            .validate(groups -> uniqueIds(groups, StatGroup::id, "Group"))
            .fieldOf("groups")
            .forGetter(DigestConfig::groups),
        Comparison.CODEC.listOf()
            .validate(comparisons -> uniqueIds(comparisons, Comparison::id, "Comparison"))
            .optionalFieldOf("comparisons", List.of())
            .forGetter(DigestConfig::comparisons)
    ).apply(instance, DigestConfig::new));

    /**
     * Whether any group counts the stat, by its name (see {@link StatSelection#matches}).
     */
    public boolean counts(String stat) {
        return groups.stream().anyMatch(group -> group.stats().matches(stat));
    }

    private static <T> DataResult<List<T>> uniqueIds(List<T> items, Function<T, String> id, String kind) {
        final var ids = new HashSet<String>();
        return items.stream()
            .filter(item -> !ids.add(id.apply(item)))
            .findFirst()
            .map(item -> DataResult.<List<T>>error(() -> kind + " ID used more than once: " + id.apply(item)))
            .orElseGet(() -> DataResult.success(items));
    }

    /**
     * Stats added up together for each player, e.g. every block they've mined.
     *
     * @param id    Names the group in templates. Only a-z, 0-9, and _.
     * @param stats The stats added up for each player.
     * @param unit  How its totals are shown.
     */
    public record StatGroup(String id, StatSelection stats, StatUnit unit) {
        // IDs the book uses for something else: `issue` for the issue's own values (e.g.
        // `${issue.number}`), and `default` for the leaders list's format for groups that have
        // none of their own
        private static final Map<String, String> RESERVED = Map.of(
            "issue", "templates use it for the issue",
            ListEntry.DEFAULT, "the book uses it for the default format"
        );

        // Template variables are written like `${miner.total}`, so IDs can't have dots or dashes
        private static final Codec<String> ID_CODEC = Codec.STRING.validate(id -> {
            if (!id.matches("[a-z0-9_]+")) {
                return DataResult.error(() -> "Group IDs can only use a-z, 0-9, and _: " + id);
            }
            if (RESERVED.containsKey(id)) {
                return DataResult.error(() -> "Groups can't be called " + id + ", as " + RESERVED.get(id));
            }
            return DataResult.success(id);
        });

        public static final Codec<StatGroup> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ID_CODEC.fieldOf("id").forGetter(StatGroup::id),
            StatSelection.CODEC.fieldOf("stats").forGetter(StatGroup::stats),
            StatUnit.CODEC.optionalFieldOf("unit", StatUnit.COUNT).forGetter(StatGroup::unit)
        ).apply(instance, StatGroup::new));
    }

    /**
     * Something real a stat can be compared with, e.g. the distance to the moon.
     *
     * @param id     Identifies the comparison, so it must be unique. Only a-z, 0-9, and _.
     * @param unit   The kind of stat it can be compared with.
     * @param amount How big it is: blocks for a distance, seconds for a duration, or as it is
     *               for a count.
     */
    public record Comparison(String id, StatUnit unit, double amount) {
        private static final Codec<String> ID_CODEC = Codec.STRING.validate(id -> {
            if (!id.matches("[a-z0-9_]+")) {
                return DataResult.error(() -> "Comparison IDs can only use a-z, 0-9, and _: " + id);
            }
            return DataResult.success(id);
        });

        private static final Codec<Double> AMOUNT_CODEC = Codec.DOUBLE.validate(amount -> {
            if (amount <= 0) {
                return DataResult.error(() -> "Comparisons' amounts must be more than 0: " + amount);
            }
            return DataResult.success(amount);
        });

        public static final Codec<Comparison> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ID_CODEC.fieldOf("id").forGetter(Comparison::id),
            StatUnit.CODEC.fieldOf("unit").forGetter(Comparison::unit),
            AMOUNT_CODEC.fieldOf("amount").forGetter(Comparison::amount)
        ).apply(instance, Comparison::new));
    }
}
