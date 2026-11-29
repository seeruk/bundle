package dev.seeruk.bundle.digest.book.template;

import dev.seeruk.bundle.digest.book.template.Value.Amount;
import dev.seeruk.bundle.digest.book.template.Value.Display;
import dev.seeruk.bundle.digest.book.template.Value.Text;

import java.util.Optional;

/**
 * Filters that change how a template shows a value, written after it, e.g.
 * {@code ${played.total|minutes|plural:minute}}. A filter that can't be used on its value gives
 * nothing, so the template it's in doesn't read well.
 */
public final class Filters {
    private Filters() {}

    /**
     * The value with the filter applied, e.g. {@code round:2}, or nothing if it's not a filter, or
     * can't be used on the value.
     */
    public static Optional<Value> apply(Value value, String filter) {
        final var parts = filter.strip().split(":", -1);
        return switch (parts[0]) {
            case "plural" -> plural(value, parts);
            case "agree" -> agree(value, parts);
            case "at_least" -> atLeast(value, parts);
            case "at_most" -> atMost(value, parts);
            case "round" -> round(value, parts);
            case "blocks" -> display(value, Display.BLOCKS);
            case "km" -> display(value, Display.KM);
            case "minutes" -> display(value, Display.MINUTES);
            case "hours" -> display(value, Display.HOURS);
            case "days" -> display(value, Display.DAYS);
            default -> Optional.empty();
        };
    }

    // e.g. `plural:player` for "1 player" or "3 players", and `plural:person:people` for
    // "3 people", by the number as it's shown, so 1.04 hours to 1 place is "1 hour"
    private static Optional<Value> plural(Value value, String[] parts) {
        if (!(value instanceof Amount amount) || parts.length < 2 || parts.length > 3 || parts[1].isEmpty() || !amount.readsWell()) {
            return Optional.empty();
        }

        final var plural = parts.length == 3 ? parts[2] : parts[1] + "s";
        return Optional.of(Text.of(amount.shown() + " " + (isOne(amount) ? parts[1] : plural)));
    }

    // e.g. `agree:was:were` for "was" if the number is 1, or "were" if it isn't, so the words
    // around a number can agree with it. Like `plural`, it goes by the number as it's shown.
    private static Optional<Value> agree(Value value, String[] parts) {
        if (!(value instanceof Amount amount) || parts.length != 3 || !amount.readsWell()) {
            return Optional.empty();
        }

        return Optional.of(Text.of(isOne(amount) ? parts[1] : parts[2]));
    }

    // Whether the number is shown as 1, so 1.04 hours to 1 place is one hour
    private static boolean isOne(Amount amount) {
        return Math.abs(amount.rounded()) == 1;
    }

    // e.g. `at_least:1`: the number if it's at least the bound, or nothing if not, so a format
    // isn't used when e.g. nobody joined. Like `plural`, it goes by the number as it's shown.
    private static Optional<Value> atLeast(Value value, String[] parts) {
        if (!(value instanceof Amount amount)) {
            return Optional.empty();
        }
        return bound(parts).filter(bound -> amount.rounded() >= bound).map(bound -> amount);
    }

    // e.g. `at_most:1`: the number if it's at most the bound, or nothing if not
    private static Optional<Value> atMost(Value value, String[] parts) {
        if (!(value instanceof Amount amount)) {
            return Optional.empty();
        }
        return bound(parts).filter(bound -> amount.rounded() <= bound).map(bound -> amount);
    }

    // The bound given to `at_least` or `at_most`, if it's a whole number
    private static Optional<Integer> bound(String[] parts) {
        if (parts.length != 2) {
            return Optional.empty();
        }

        try {
            return Optional.of(Integer.parseInt(parts[1]));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    private static Optional<Value> round(Value value, String[] parts) {
        if (!(value instanceof Amount amount) || parts.length != 2) {
            return Optional.empty();
        }

        try {
            final var decimals = Integer.parseInt(parts[1]);
            if (decimals < 0 || decimals > 6) {
                return Optional.empty();
            }
            return Optional.of(new Amount(amount.raw(), amount.display(), decimals));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    private static Optional<Value> display(Value value, Display display) {
        if (!(value instanceof Amount amount) || amount.display().unit != display.unit) {
            return Optional.empty();
        }
        return Optional.of(new Amount(amount.raw(), display, display.decimals));
    }
}
