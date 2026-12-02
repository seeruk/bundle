package dev.seeruk.bundle.digest.book.template;

import dev.seeruk.bundle.digest.book.template.Value.Amount;
import dev.seeruk.bundle.digest.book.template.Value.Text;
import dev.seeruk.bundle.text.TextTemplate;
import net.minecraft.network.chat.Component;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * The values a book's templates can show, by name, e.g. {@code miner.total}. Each list item adds
 * its own on top of these (see {@link #with}).
 */
public final class Variables {
    // The values added on top of `below`, which are looked up first. They're stacked rather than
    // copied, as the book's values are many, and each list item only adds a few.
    private final Map<String, Value> values;
    private final Optional<Variables> below;
    private final Filters filters;

    public Variables(Map<String, Value> values, Filters filters) {
        this(values, Optional.empty(), filters);
    }

    private Variables(Map<String, Value> values, Optional<Variables> below, Filters filters) {
        this.values = Map.copyOf(values);
        this.below = below;
        this.filters = filters;
    }

    /**
     * These values, with the given ones added, replacing any with the same names.
     */
    public Variables with(Map<String, Value> added) {
        return new Variables(added, Optional.of(this), filters);
    }

    /**
     * The template filled in, if every one of its placeholders reads well (see {@link #fill}).
     */
    public Optional<Component> formatIfReadable(TextTemplate template) {
        final var filled = filled(template);
        if (filled.size() != template.placeholders().stream().distinct().count()) {
            return Optional.empty();
        }
        return Optional.of(template.format(filled));
    }

    /**
     * The template filled in, leaving any placeholder that doesn't read well (see {@link #fill})
     * as it's written, so a mistake shows where it is.
     */
    public Component format(TextTemplate template) {
        return template.format(filled(template));
    }

    // What each of the template's placeholders shows, for those that read well
    private Map<String, Component> filled(TextTemplate template) {
        final var filled = new HashMap<String, Component>();
        template.placeholders().forEach(placeholder -> fill(placeholder).ifPresent(value -> filled.put(
            placeholder,
            value
        )));
        return filled;
    }

    /**
     * What a placeholder shows, e.g. {@code miner.total|plural:block}, or nothing if it doesn't
     * read well: it names no value, has a filter that can't be used, or shows a number that's
     * more than 0 as 0.
     */
    public Optional<Component> fill(String placeholder) {
        final var parts = placeholder.split("\\|", -1);
        var value = value(parts[0].strip());
        for (var index = 1; index < parts.length && value.isPresent(); index++) {
            value = switch (filters.apply(value.get(), parts[index])) {
                case Filters.Result.Applied applied -> Optional.of(applied.value());
                case Filters.Result.Unreadable unreadable -> Optional.empty();
                case Filters.Result.Refused refused -> Optional.empty();
            };
        }

        return value.flatMap(found -> switch (found) {
            case Text text -> Optional.of(text.text());
            case Amount amount ->
                amount.readsWell() ? Optional.of(Component.literal(amount.shown())) : Optional.empty();
        });
    }

    /**
     * Why the placeholder can never be shown, if it can't: it names no value, or has a filter that
     * can't be used on it. A filter that doesn't read well for these values is passed over, so
     * the filters after it are still checked.
     */
    public Optional<String> problem(String placeholder) {
        final var parts = placeholder.split("\\|", -1);
        final var name = parts[0].strip();
        final var found = value(name);
        if (found.isEmpty()) {
            return Optional.of("there's nothing called " + name);
        }

        var value = found.get();
        for (var index = 1; index < parts.length; index++) {
            switch (filters.apply(value, parts[index])) {
                case Filters.Result.Applied applied -> value = applied.value();
                case Filters.Result.Unreadable unreadable -> {}
                case Filters.Result.Refused refused -> {
                    return Optional.of(refused.reason());
                }
            }
        }
        return Optional.empty();
    }

    // The named value, from the values added last that have it
    private Optional<Value> value(String name) {
        final var value = values.get(name);
        if (value != null) {
            return Optional.of(value);
        }
        return below.flatMap(variables -> variables.value(name));
    }
}
