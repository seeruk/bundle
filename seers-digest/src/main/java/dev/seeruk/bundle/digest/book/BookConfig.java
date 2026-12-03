package dev.seeruk.bundle.digest.book;

import com.mojang.datafixers.util.Either;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.seeruk.bundle.digest.DigestConfig.StatGroup;
import dev.seeruk.bundle.text.TextTemplate;
import net.minecraft.util.StringRepresentable;

import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * How each issue's book looks and what it says, from {@code book.yml}.
 *
 * @param title      The book's name. At most 25 characters.
 * @param author     Who the book is by.
 * @param dateFormat How {@code issue.from} and {@code issue.to} are shown, as a
 *                   {@link DateTimeFormatter} pattern.
 * @param cover      The cover page.
 * @param contents   The contents page.
 * @param continued  Added to a section's title on each page it carries on to, in the title's
 *                   style. It must be one line.
 * @param nameHover  A player's name's tooltip, with {@code ${username}}.
 * @param sections   The book's sections, in order.
 */
public record BookConfig(
    String title,
    String author,
    String dateFormat,
    Cover cover,
    Contents contents,
    String continued,
    TextTemplate nameHover,
    List<Section> sections
) {
    /** The name of the book's config file, i.e. {@code book.yml}. */
    public static final String FILE = "book";

    // Vanilla allows 32, less " #99999" for the issue's number in copies' titles
    private static final int MAX_TITLE_LENGTH = 25;

    private static final Pattern LINE_BREAK = Pattern.compile("\\R");

    private static final Codec<String> TITLE_CODEC = Codec.STRING.validate(title -> {
        if (title.length() > MAX_TITLE_LENGTH) {
            return DataResult.error(() -> "Book titles can be at most " + MAX_TITLE_LENGTH + " characters: " + title);
        }
        return DataResult.success(title);
    });

    private static final Codec<String> DATE_FORMAT_CODEC = Codec.STRING.validate(pattern -> {
        try {
            DateTimeFormatter.ofPattern(pattern, Locale.ROOT);
            return DataResult.success(pattern);
        } catch (IllegalArgumentException e) {
            return DataResult.error(() -> "Not a date format: " + pattern);
        }
    });

    private static final Codec<String> CONTINUED_CODEC = Codec.STRING.validate(continued -> {
        if (LINE_BREAK.matcher(continued).find()) {
            return DataResult.error(() -> "continued must be a single line");
        }
        return DataResult.success(continued);
    });

    public static final Codec<BookConfig> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        TITLE_CODEC.fieldOf("title").forGetter(BookConfig::title),
        Codec.STRING.fieldOf("author").forGetter(BookConfig::author),
        DATE_FORMAT_CODEC.fieldOf("date_format").forGetter(BookConfig::dateFormat),
        Cover.CODEC.fieldOf("cover").forGetter(BookConfig::cover),
        Contents.CODEC.fieldOf("contents").forGetter(BookConfig::contents),
        CONTINUED_CODEC.fieldOf("continued").forGetter(BookConfig::continued),
        TextTemplate.CODEC.fieldOf("name_hover").forGetter(BookConfig::nameHover),
        Section.CODEC.listOf().validate(BookConfig::uniqueIds).fieldOf("sections").forGetter(BookConfig::sections)
    ).apply(instance, BookConfig::new));

    private static DataResult<List<Section>> uniqueIds(List<Section> sections) {
        final var ids = new HashSet<String>();
        return sections.stream()
            .filter(section -> !ids.add(section.id()))
            .findFirst()
            .map(section -> DataResult.<List<Section>>error(() -> "Section ID used more than once: " + section.id()))
            .orElseGet(() -> DataResult.success(sections));
    }

    /**
     * Formats dates as the date format says.
     */
    public DateTimeFormatter dates() {
        return DateTimeFormatter.ofPattern(dateFormat, Locale.ROOT);
    }

    /**
     * The groups the book names (e.g. in {@code ranking: miner}) that aren't among the given ones.
     */
    public List<String> unknownGroups(List<StatGroup> groups) {
        final var ids = groups.stream().map(StatGroup::id).collect(Collectors.toSet());
        return sections.stream()
            .flatMap(section -> section instanceof Listed listed ? listed.groups() : Stream.empty())
            .filter(group -> !ids.contains(group))
            .distinct()
            .toList();
    }

    public enum Alignment implements StringRepresentable {
        LEFT("left"),
        CENTRE("centre");

        public static final Codec<Alignment> CODEC = StringRepresentable.fromEnum(Alignment::values);

        private final String name;

        Alignment(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }

    /**
     * @param align    How each of the cover's lines is aligned.
     * @param template What the cover says.
     */
    public record Cover(Alignment align, TextTemplate template) {
        public static final Codec<Cover> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Alignment.CODEC.optionalFieldOf("align", Alignment.LEFT).forGetter(Cover::align),
            TextTemplate.CODEC.fieldOf("template").forGetter(Cover::template)
        ).apply(instance, Cover::new));
    }

    /**
     * @param title The contents page's title.
     * @param entry Each section's entry, with {@code ${section}} for its title and {@code ${page}},
     *              without filters, for the page it starts on.
     * @param hover An entry's tooltip, with {@code ${page}}.
     */
    public record Contents(TextTemplate title, TextTemplate entry, TextTemplate hover) {
        // The layout measures entries with the widest page number before it knows the real ones
        // (see `BookLayout`), but a filter could show a smaller number wider, so none are allowed
        private static final Codec<TextTemplate> ENTRY_CODEC = TextTemplate.CODEC.validate(entry -> {
            if (entry.placeholders().stream().anyMatch(Contents::isFilteredPage)) {
                return DataResult.error(() -> "A contents entry's ${page} can't have filters: " + entry.template());
            }
            return DataResult.success(entry);
        });

        public static final Codec<Contents> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            TextTemplate.CODEC.fieldOf("title").forGetter(Contents::title),
            ENTRY_CODEC.fieldOf("entry").forGetter(Contents::entry),
            TextTemplate.CODEC.fieldOf("hover").forGetter(Contents::hover)
        ).apply(instance, Contents::new));

        // Whether the placeholder is the page with filters, e.g. `page|at_least:10`
        private static boolean isFilteredPage(String placeholder) {
            final var parts = placeholder.split("\\|", -1);
            return parts.length > 1 && parts[0].strip().equals("page");
        }
    }

    /**
     * The formats an entry can be written in, one of which is picked for each issue from those
     * that read well.
     */
    public record Variations(List<TextTemplate> templates) {
        public static final Codec<Variations> CODEC = TextTemplate.CODEC.listOf()
            .validate(templates -> {
                if (templates.isEmpty()) {
                    return DataResult.error(() -> "An entry needs at least one format");
                }
                return DataResult.success(templates);
            })
            .xmap(Variations::new, Variations::templates);
    }

    /**
     * How a list section writes its items. Either every item is written the same way, or (in lists
     * with {@link ListSource.Kind#keys()}) items can have formats of their own by key, e.g. by
     * group in the leaders list, with {@code default} for the keys that don't have their own.
     *
     * @param fallback The formats for items whose key has none of its own.
     * @param byKey    The keys with formats of their own. Empty if every item is written the same
     *                 way.
     */
    public record ListEntry(Variations fallback, Map<String, Variations> byKey) {
        /** The key for the formats of items whose key has none of its own. */
        public static final String DEFAULT = "default";

        // Reads an entry written as a list (the same formats for every item), or as a map of keys
        // to lists. `Codec.either` reads whichever shape it is, and `comapFlatMap` converts
        // that to a `ListEntry` and back: the first function decodes (and can fail), and the second
        // encodes. A map's `default` is split out as the `fallback`, and put back to encode it.
        public static final Codec<ListEntry> CODEC = Codec.either(
            Variations.CODEC,
            Codec.unboundedMap(Codec.STRING, Variations.CODEC)
        ).comapFlatMap(
            either -> either.map(
                variations -> DataResult.success(new ListEntry(variations, Map.of())),
                ListEntry::splitOutDefault
            ),
            entry -> entry.byKey.isEmpty() ? Either.left(entry.fallback) : Either.right(entry.withDefault())
        );

        // The entry for formats written by key, with the `default` split out as the `fallback`
        private static DataResult<ListEntry> splitOutDefault(Map<String, Variations> written) {
            final var fallback = written.get(DEFAULT);
            if (fallback == null) {
                return DataResult.error(() -> "An entry written by key needs a " + DEFAULT);
            }

            final var byKey = new HashMap<>(written);
            byKey.remove(DEFAULT);
            return DataResult.success(new ListEntry(fallback, Map.copyOf(byKey)));
        }

        // The formats by key as they're written, with the `fallback` put back in as the `default`
        private Map<String, Variations> withDefault() {
            final var written = new HashMap<>(byKey);
            written.put(DEFAULT, fallback);
            return written;
        }

        /**
         * The variations for an item with the keys, most specific first: the first key's with
         * formats of their own, or the {@code default}.
         */
        public Variations forKeys(List<String> keys) {
            return keys.stream()
                .flatMap(key -> Optional.ofNullable(byKey.get(key)).stream())
                .findFirst()
                .orElse(fallback);
        }
    }

    /**
     * One of the sections in {@code book.yml}, either with a fixed set of entries, or with an entry
     * for each item of a list or ranking.
     */
    public sealed interface Section permits Fixed, Listed {
        // Reads a section as listed if it has a `list` or `ranking` key, or as fixed if not. The
        // kind is picked before reading the rest, so errors only mention the kind of section it is.
        //
        // It's written by hand, as the built-in codecs can't pick by which keys are present. `ops`
        // reads the input whatever format it's in (e.g. parsed YAML). Decoding gives a `Pair` of
        // the value and any input left over, so `mapFirst(listed -> listed)` only changes the
        // value's type from `Listed` to `Section`. Encoding picks the codec by the section's type.
        Codec<Section> CODEC = new Codec<>() {
            @Override
            public <T> DataResult<Pair<Section, T>> decode(DynamicOps<T> ops, T input) {
                if (ops.get(input, "list").result().isPresent() || ops.get(input, "ranking").result().isPresent()) {
                    return Listed.CODEC.decode(ops, input).map(decoded -> decoded.mapFirst(listed -> listed));
                }
                return Fixed.CODEC.decode(ops, input).map(decoded -> decoded.mapFirst(fixed -> fixed));
            }

            @Override
            public <T> DataResult<T> encode(Section section, DynamicOps<T> ops, T prefix) {
                return switch (section) {
                    case Listed listed -> Listed.CODEC.encode(listed, ops, prefix);
                    case Fixed fixed -> Fixed.CODEC.encode(fixed, ops, prefix);
                };
            }
        };

        String id();

        TextTemplate title();

        /** The maximum number of pages this section can take, or 0 for as many as it needs. */
        int maxPages();
    }

    /**
     * A section that says the same things in every issue.
     *
     * @param id       Identifies the section, so it must be unique in the book.
     * @param title    The section's displayed title.
     * @param maxPages The most pages it can take, or 0 for as many as it needs.
     * @param entries  What it says, in order.
     */
    public record Fixed(String id, TextTemplate title, int maxPages, List<FixedEntry> entries)
        implements Section {
        static final Codec<Fixed> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("id").forGetter(Fixed::id),
            TextTemplate.CODEC.fieldOf("title").forGetter(Fixed::title),
            Codec.intRange(0, BookLayout.MAX_PAGES).optionalFieldOf("max_pages", 0).forGetter(Fixed::maxPages),
            FixedEntry.CODEC.listOf().fieldOf("entries").forGetter(Fixed::entries)
        ).apply(instance, Fixed::new));
    }

    /**
     * One of the things a fixed section says.
     *
     * @param formats The ways it can be written.
     */
    public record FixedEntry(Variations formats) {
        static final Codec<FixedEntry> CODEC = Variations.CODEC.fieldOf("formats")
            .xmap(FixedEntry::new, FixedEntry::formats)
            .codec();
    }

    /**
     * A section with an entry for each item of a list, or of a group's ranking.
     *
     * @param id       Identifies the section, so it must be unique in the book.
     * @param title    The section's displayed title.
     * @param maxPages The most pages it can take, or 0 for as many as it needs.
     * @param source   Which list or ranking it shows.
     * @param limit    The most items it shows, or 0 for all of them.
     * @param intro    What it says before the items.
     * @param entry    How each item is written.
     * @param more     What it says after the items, if any were left out.
     */
    public record Listed(
        String id,
        TextTemplate title,
        int maxPages,
        ListSource source,
        int limit,
        Optional<Variations> intro,
        ListEntry entry,
        Optional<Variations> more
    ) implements Section {
        static final Codec<Listed> CODEC = RecordCodecBuilder.<Listed>create(instance -> instance.group(
            Codec.STRING.fieldOf("id").forGetter(Listed::id),
            TextTemplate.CODEC.fieldOf("title").forGetter(Listed::title),
            Codec.intRange(0, BookLayout.MAX_PAGES).optionalFieldOf("max_pages", 0).forGetter(Listed::maxPages),
            ListSource.MAP_CODEC.forGetter(Listed::source),
            Codec.intRange(0, Integer.MAX_VALUE).optionalFieldOf("limit", 0).forGetter(Listed::limit),
            Variations.CODEC.optionalFieldOf("intro").forGetter(Listed::intro),
            ListEntry.CODEC.fieldOf("entry").forGetter(Listed::entry),
            Variations.CODEC.optionalFieldOf("more").forGetter(Listed::more)
        ).apply(instance, Listed::new)).validate(Listed::checkKeys);

        // Refuses keys the list's items can't have. The leaders list's keys are groups, which are
        // checked against config.yml's by `unknownGroups`.
        private static DataResult<Listed> checkKeys(Listed listed) {
            final var kind = listed.source.kind();
            final var unknown = listed.entry.byKey.keySet().stream()
                .filter(key -> kind != ListSource.Kind.LEADERS && !kind.keys().contains(key))
                .sorted()
                .toList();
            if (unknown.isEmpty()) {
                return DataResult.success(listed);
            }
            if (kind.keys().isEmpty()) {
                return DataResult.error(() -> "Section " + listed.id + "'s entry can't be written by key, as its list has no keys");
            }
            return DataResult.error(() -> "Section %s's entry has keys its list doesn't: %s. Its keys are %s".formatted(
                listed.id,
                String.join(", ", unknown),
                kind.keys().stream().sorted().collect(Collectors.joining(", "))
            ));
        }

        // The groups this section names
        private Stream<String> groups() {
            if (source.kind() != ListSource.Kind.LEADERS) {
                return source.group().stream();
            }
            return Stream.concat(source.group().stream(), entry.byKey.keySet().stream());
        }
    }
}
