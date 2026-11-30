package dev.seeruk.bundle.digest.book.template;

import dev.seeruk.bundle.core.stats.StatUnit;
import dev.seeruk.bundle.digest.DigestConfig.Comparison;
import dev.seeruk.bundle.digest.book.template.Value.Amount;
import dev.seeruk.bundle.digest.book.template.Value.Display;
import dev.seeruk.bundle.digest.book.template.Value.Text;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.IntPredicate;
import java.util.stream.Collectors;

/**
 * Filters that change how a template shows a value, written after it, e.g.
 * {@code ${played.total|minutes|plural:minute}}.
 */
public final class Filters {
    private final Map<String, Comparison> comparisons;

    /**
     * @param comparisons What {@code per} can compare values with.
     */
    public Filters(List<Comparison> comparisons) {
        this.comparisons = comparisons.stream().collect(Collectors.toUnmodifiableMap(
            Comparison::id,
            Function.identity()
        ));
    }

    /**
     * What a filter gives for a value.
     */
    public sealed interface Result {
        /** The value with the filter applied. */
        record Applied(Value value) implements Result {}

        /** Nothing, as the filter's result for this value doesn't read well, e.g. "0 players". */
        record Unreadable() implements Result {}

        /**
         * Nothing, as the filter can't be used here, whatever the value is, e.g. an unknown
         * filter, {@code km} on a duration, or {@code plural} without a word.
         *
         * @param reason Why it can't be used.
         */
        record Refused(String reason) implements Result {}
    }

    /**
     * The value with the filter applied, e.g. {@code round:2}.
     */
    public Result apply(Value value, String filter) {
        final var parts = filter.strip().split(":", -1);
        final var name = parts[0];
        if (!(value instanceof Amount amount)) {
            return new Result.Refused(name + " needs a number, not text");
        }

        return switch (name) {
            case "plural" -> plural(amount, parts);
            case "agree" -> agree(amount, parts);
            case "at_least" -> bounded(amount, parts, bound -> amount.rounded() >= bound);
            case "at_most" -> bounded(amount, parts, bound -> amount.rounded() <= bound);
            case "round" -> round(amount, parts);
            case "blocks" -> display(amount, name, Display.BLOCKS);
            case "km" -> display(amount, name, Display.KM);
            case "seconds" -> display(amount, name, Display.SECONDS);
            case "minutes" -> display(amount, name, Display.MINUTES);
            case "hours" -> display(amount, name, Display.HOURS);
            case "days" -> display(amount, name, Display.DAYS);
            case "per" -> per(amount, parts);
            case "percent" -> percent(amount, parts);
            case "change" -> change(amount, parts);
            case "direction" -> direction(amount, parts);
            default -> new Result.Refused("there's no filter called " + name);
        };
    }

    // e.g. `plural:player` for "1 player" or "3 players", and `plural:person:people` for
    // "3 people", by the number as it's shown, so 1.04 hours to 1 place is "1 hour"
    private static Result plural(Amount amount, String[] parts) {
        if (parts.length < 2 || parts.length > 3 || parts[1].isEmpty()) {
            return new Result.Refused("plural needs a word, e.g. plural:player");
        }
        if (!amount.readsWell()) {
            return new Result.Unreadable();
        }

        final var plural = parts.length == 3 ? parts[2] : parts[1] + "s";
        return new Result.Applied(Text.of(amount.shown() + " " + (isOne(amount) ? parts[1] : plural)));
    }

    // e.g. `agree:was:were` for "was" if the number is 1, or "were" if it isn't, so the words
    // around a number can agree with it. Like `plural`, it goes by the number as it's shown.
    private static Result agree(Amount amount, String[] parts) {
        if (parts.length != 3) {
            return new Result.Refused("agree needs two words, e.g. agree:was:were");
        }
        if (!amount.readsWell()) {
            return new Result.Unreadable();
        }

        return new Result.Applied(Text.of(isOne(amount) ? parts[1] : parts[2]));
    }

    // Whether the number is shown as 1, so 1.04 hours to 1 place is one hour
    private static boolean isOne(Amount amount) {
        return Math.abs(amount.rounded()) == 1;
    }

    // e.g. `at_least:1`: the number if it's within the bound, so a format isn't used when e.g.
    // nobody joined. Like `plural`, it goes by the number as it's shown.
    private static Result bounded(Amount amount, String[] parts, IntPredicate within) {
        final var refused = new Result.Refused(parts[0] + " needs a whole number, e.g. " + parts[0] + ":1");
        if (parts.length != 2) {
            return refused;
        }

        try {
            final var bound = Integer.parseInt(parts[1]);
            return within.test(bound) ? new Result.Applied(amount) : new Result.Unreadable();
        } catch (NumberFormatException e) {
            return refused;
        }
    }

    private static Result round(Amount amount, String[] parts) {
        final var refused = new Result.Refused("round needs a number of places from 0 to 6, e.g. round:2");
        if (parts.length != 2) {
            return refused;
        }

        try {
            final var decimals = Integer.parseInt(parts[1]);
            if (decimals < 0 || decimals > 6) {
                return refused;
            }
            return new Result.Applied(new Amount(amount.raw(), amount.display(), decimals, amount.previous()));
        } catch (NumberFormatException e) {
            return refused;
        }
    }

    private static Result display(Amount amount, String name, Display display) {
        if (amount.display().unit != display.unit || !amount.display().isStat()) {
            return new Result.Refused(name + " needs " + kind(display.unit) + ", not " + kind(amount.display()));
        }
        return new Result.Applied(new Amount(amount.raw(), display, display.decimals, amount.previous()));
    }

    // e.g. `per:moon` for how many times the number fits the comparison's amount, e.g. 0.04 for a
    // distance that's 4% of the way to the moon
    private Result per(Amount amount, String[] parts) {
        if (parts.length != 2 || parts[1].isEmpty()) {
            return new Result.Refused("per needs a comparison, e.g. per:moon");
        }
        final var comparison = comparisons.get(parts[1]);
        if (comparison == null) {
            return new Result.Refused("there's no comparison called " + parts[1]);
        }
        if (amount.display().unit != comparison.unit() || !amount.display().isStat()) {
            return new Result.Refused("per:" + comparison.id() + " needs " + kind(comparison.unit()) + ", not " + kind(
                amount.display()));
        }

        final var compared = comparison.amount() * comparisonDisplay(comparison.unit()).per;
        return new Result.Applied(new Amount(
            amount.raw() / compared,
            Display.RATIO,
            Display.RATIO.decimals,
            Optional.empty()
        ));
    }

    // The unit comparisons' amounts are in: blocks (metres) for a distance, and seconds for a
    // duration
    private static Display comparisonDisplay(StatUnit unit) {
        return switch (unit) {
            case COUNT -> Display.AS_IS;
            case DISTANCE -> Display.BLOCKS;
            case DURATION -> Display.SECONDS;
        };
    }

    // A ratio from `per` as a percentage, e.g. 4% for 0.04, or any other number as a percentage of
    // its last issue's, e.g. 12% after `change` for a total that went from 100 to 112
    private static Result percent(Amount amount, String[] parts) {
        if (parts.length != 1) {
            return new Result.Refused("percent doesn't take anything after it");
        }
        if (amount.display() == Display.PERCENT) {
            return new Result.Refused("percent can't be used on a percentage");
        }
        if (amount.display() == Display.RATIO) {
            return percentage(amount.raw() * 100);
        }

        final var previous = amount.previous().orElse(0.0);
        if (previous == 0) {
            return new Result.Unreadable();
        }
        return percentage(amount.raw() / previous * 100);
    }

    private static Result percentage(double percent) {
        return new Result.Applied(new Amount(percent, Display.PERCENT, Display.PERCENT.decimals, Optional.empty()));
    }

    // How much the number changed since the last issue, without a sign, in the same unit. It keeps
    // the last issue's number, so `percent` after it gives the change as a percentage.
    private static Result change(Amount amount, String[] parts) {
        if (parts.length != 1) {
            return new Result.Refused("change doesn't take anything after it");
        }
        if (!amount.display().isStat()) {
            return new Result.Refused("change needs a stat, not " + kind(amount.display()));
        }
        if (amount.previous().isEmpty()) {
            return new Result.Unreadable();
        }

        final var previous = amount.previous().get();
        return new Result.Applied(new Amount(
            Math.abs(amount.raw() - previous),
            amount.display(),
            amount.decimals(),
            amount.previous()
        ));
    }

    // e.g. `direction:up:down` for "up" if the number went up since the last issue, or "down" if it
    // went down, by the numbers as they're shown. If it's the same, it's the third word, or
    // nothing if there isn't one.
    private static Result direction(Amount amount, String[] parts) {
        if (parts.length < 3 || parts.length > 4) {
            return new Result.Refused(
                "direction needs two or three words, e.g. direction:up:down or direction:up:down:level");
        }
        if (!amount.display().isStat()) {
            return new Result.Refused("direction needs a stat, not " + kind(amount.display()));
        }
        if (amount.previous().isEmpty()) {
            return new Result.Unreadable();
        }

        final var difference = Double.compare(amount.rounded(), amount.previousRounded().orElseThrow());
        if (difference > 0) {
            return new Result.Applied(Text.of(parts[1]));
        }
        if (difference < 0) {
            return new Result.Applied(Text.of(parts[2]));
        }
        if (parts.length == 4) {
            return new Result.Applied(Text.of(parts[3]));
        }
        return new Result.Unreadable();
    }

    // What kind of number the display shows, e.g. "a distance"
    private static String kind(Display display) {
        return switch (display) {
            case RATIO -> "a ratio";
            case PERCENT -> "a percentage";
            default -> kind(display.unit);
        };
    }

    private static String kind(StatUnit unit) {
        return "a " + unit.getSerializedName();
    }
}
