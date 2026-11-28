package dev.seeruk.bundle.digest.book;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * The items a list section has an entry for: one of the built-in lists, written as
 * {@code list: deaths}, or a group's players, highest first, written as {@code ranking: miner}.
 *
 * @param kind  Which list it is.
 * @param group The group, for {@link Kind#RANKING}.
 */
public record ListSource(Kind kind, Optional<String> group) {
    // Written as it is in config, with either key, both, or neither, until it's checked
    private record Written(Optional<Kind> list, Optional<String> ranking) {}

    // Read from the section's `list` or `ranking` key, which it needs one of, but not both. It's a
    // `MapCodec`, so its keys sit in the section's own map, beside `id` and `title`. Both keys are
    // read as they're written, then `flatXmap` converts that to a `ListSource` and back, with
    // `read` refusing both keys or neither.
    static final MapCodec<ListSource> MAP_CODEC = RecordCodecBuilder.<Written>mapCodec(instance -> instance.group(
        Kind.LIST_CODEC.optionalFieldOf("list").forGetter(Written::list),
        Codec.STRING.optionalFieldOf("ranking").forGetter(Written::ranking)
    ).apply(instance, Written::new)).flatXmap(ListSource::read, source -> DataResult.success(source.written()));

    private static DataResult<ListSource> read(Written written) {
        if (written.list().isPresent() && written.ranking().isPresent()) {
            return DataResult.error(() -> "A section can't have both a list and a ranking");
        }
        if (written.list().isEmpty() && written.ranking().isEmpty()) {
            return DataResult.error(() -> "A list section needs a list or a ranking");
        }
        return DataResult.success(written.ranking()
            .map(group -> new ListSource(Kind.RANKING, Optional.of(group)))
            .orElseGet(() -> new ListSource(written.list().orElseThrow(), Optional.empty())));
    }

    private Written written() {
        if (kind == Kind.RANKING) {
            return new Written(Optional.empty(), group);
        }
        return new Written(Optional.of(kind), Optional.empty());
    }

    public enum Kind {
        DEATHS,
        ADVANCEMENTS,
        FIRSTS,
        NEW_PLAYERS,
        LEADERS,
        /** A group's players, written with {@code ranking} rather than as a list. */
        RANKING;

        // The lists written with `list`, which are every kind but a ranking
        private static final Codec<Kind> LIST_CODEC = Codec.STRING.comapFlatMap(Kind::parse, Kind::written);

        private static DataResult<Kind> parse(String written) {
            return Arrays.stream(values())
                .filter(kind -> kind != RANKING && kind.written().equals(written))
                .findFirst()
                .map(DataResult::success)
                .orElseGet(() -> DataResult.error(() -> "Not a list: " + written + ". The lists are " + Arrays.stream(values())
                    .filter(kind -> kind != RANKING)
                    .map(Kind::written)
                    .collect(Collectors.joining(", "))));
        }

        private String written() {
            return name().toLowerCase(Locale.ROOT);
        }
    }
}
