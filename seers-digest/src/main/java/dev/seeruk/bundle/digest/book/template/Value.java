package dev.seeruk.bundle.digest.book.template;

import dev.seeruk.bundle.core.stats.StatUnit;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;

import java.util.Locale;
import java.util.Optional;

/**
 * Something a book's templates can show, e.g. a player's name or a stat's total.
 */
public sealed interface Value {
    /**
     * Shown as it is.
     */
    record Text(Component text) implements Value {
        public static Text of(String text) {
            return new Text(Component.literal(text));
        }
    }

    /**
     * A number, shown in a unit (e.g. a distance in blocks) to some decimal places, with commas
     * between thousands.
     *
     * @param raw      The number as the stat counts it, e.g. centimetres for a distance.
     * @param display  The unit it's shown in, which says what kind of number it is.
     * @param decimals How many decimal places it's shown to.
     * @param previous The same number in the last issue, in the same raw unit, if there was one.
     */
    record Amount(double raw, Display display, int decimals, Optional<Double> previous) implements Value {
        /**
         * The number shown in the unit's usual way (see {@link Display#usual}), with no last-issue
         * value.
         */
        public static Amount of(long raw, StatUnit unit) {
            final var display = Display.usual(unit);
            return new Amount(raw, display, display.decimals, Optional.empty());
        }

        public static Amount count(long count) {
            return of(count, StatUnit.COUNT);
        }

        /**
         * The same number, with its value in the last issue.
         */
        public Amount withPrevious(double previous) {
            return new Amount(raw, display, decimals, Optional.of(previous));
        }

        /**
         * The number in the unit it's shown in.
         */
        public double value() {
            return raw / display.per;
        }

        /**
         * The number in the unit it's shown in, rounded to the places it's shown to.
         */
        public double rounded() {
            return round(value());
        }

        /**
         * The last issue's number in the unit it's shown in, rounded to the places it's shown to.
         */
        public Optional<Double> previousRounded() {
            return previous.map(previous -> round(previous / display.per));
        }

        private double round(double value) {
            final var scale = Math.pow(10, decimals);
            return Math.round(value * scale) / scale;
        }

        /**
         * The number as it's shown, e.g. {@code 1,204.5}, without zeroes at the end of its
         * decimals, so 142.0 hours reads as 142 hours.
         */
        public String shown() {
            final var shown = String.format(Locale.ROOT, "%,." + decimals + "f", value());
            final var trimmed = shown.contains(".") ? shown.replaceAll("\\.?0+$", "") : shown;
            return trimmed + display.suffix;
        }

        /**
         * Whether it reads well, which it doesn't if it's more than 0 but shown as 0.
         */
        public boolean readsWell() {
            return raw <= 0 || rounded() != 0;
        }
    }

    /**
     * A unit a number can be shown in, and the kinds of stat that can be shown in it.
     */
    enum Display {
        AS_IS(StatUnit.COUNT, 1, 0, ""),
        BLOCKS(StatUnit.DISTANCE, 100, 0, ""),
        KM(StatUnit.DISTANCE, 100_000, 1, ""),
        SECONDS(StatUnit.DURATION, SharedConstants.TICKS_PER_SECOND, 0, ""),
        MINUTES(StatUnit.DURATION, SharedConstants.TICKS_PER_SECOND * 60, 0, ""),
        HOURS(StatUnit.DURATION, SharedConstants.TICKS_PER_SECOND * 60 * 60, 1, ""),
        DAYS(StatUnit.DURATION, SharedConstants.TICKS_PER_SECOND * 60 * 60 * 24, 1, ""),
        // How many times one number fits in another, e.g. a distance per the moon's
        RATIO(StatUnit.COUNT, 1, 2, ""),
        PERCENT(StatUnit.COUNT, 1, 0, "%");

        final StatUnit unit;
        // How many of the stat's raw units make one of these
        final double per;
        // How many decimal places it's shown to, unless rounded otherwise
        final int decimals;
        // Shown after the number
        final String suffix;

        Display(StatUnit unit, double per, int decimals, String suffix) {
            this.unit = unit;
            this.per = per;
            this.decimals = decimals;
            this.suffix = suffix;
        }

        /**
         * How the unit's stats are usually shown: a count as it is, a distance in blocks, and a
         * duration in hours.
         */
        static Display usual(StatUnit unit) {
            return switch (unit) {
                case COUNT -> AS_IS;
                case DISTANCE -> BLOCKS;
                case DURATION -> HOURS;
            };
        }

        /**
         * Whether it shows a stat, rather than a ratio or percentage worked out from one.
         */
        boolean isStat() {
            return this != RATIO && this != PERCENT;
        }
    }
}
