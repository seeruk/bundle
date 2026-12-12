package dev.seeruk.bundle.digest.book;

import dev.seeruk.bundle.digest.DigestConfig;
import dev.seeruk.bundle.digest.DigestConfig.StatGroup;
import dev.seeruk.bundle.digest.api.Issue;
import dev.seeruk.bundle.digest.book.BookConfig.Alignment;
import dev.seeruk.bundle.digest.book.BookConfig.Fixed;
import dev.seeruk.bundle.digest.book.BookConfig.Listed;
import dev.seeruk.bundle.digest.book.BookConfig.Section;
import dev.seeruk.bundle.digest.book.BookConfig.Variations;
import dev.seeruk.bundle.digest.book.ListItems.ListItem;
import dev.seeruk.bundle.digest.book.template.Filters;
import dev.seeruk.bundle.digest.book.template.Value;
import dev.seeruk.bundle.digest.book.template.Value.Amount;
import dev.seeruk.bundle.digest.book.template.Value.Text;
import dev.seeruk.bundle.digest.book.template.Variables;
import net.minecraft.network.chat.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * Writes issues' books from the book's config, filling in its templates for each issue.
 */
public final class BookWriter {
    // Where a list section's `intro` and `more` entry are in it, beside its items' indexes
    private static final int INTRO = -1;
    private static final int MORE = -2;

    private BookWriter() {}

    /**
     * Writes the issue's book: its cover, and each section that has something to say. Each entry
     * is written in one of its formats that reads well, which is always the same for an issue.
     *
     * @param issue    The issue the book is about.
     * @param previous The issue before it, if there was one.
     * @param config   Each group's unit, the comparisons, the schedule, and the time zone.
     * @param book     What the book says.
     * @param lookup   Gives players' names and advancements as they are now.
     */
    public static WrittenBook write(Issue issue, Optional<Issue> previous, DigestConfig config, BookConfig book, Lookups lookup) {
        final var variables = variables(issue, previous, config, book, lookup.names());
        final var sections = book.sections().stream()
            .flatMap(section -> write(section, issue, config, variables, lookup).stream())
            .toList();

        return new WrittenBook(
            variables.format(book.cover().template()),
            book.cover().align() == Alignment.CENTRE,
            sections,
            wording(book, variables)
        );
    }

    // The words the layout adds, filled in for the issue
    private static BookLayout.Wording wording(BookConfig book, Variables variables) {
        final var contents = book.contents();
        return new BookLayout.Wording(
            variables.format(contents.title()),
            book.continued(),
            (title, page) -> variables.with(Map.of("section", new Text(title), "page", Amount.count(page))).format(
                contents.entry()),
            page -> variables.with(Map.of("page", Amount.count(page))).format(contents.hover())
        );
    }

    private static Optional<BookSection> write(
        Section section,
        Issue issue,
        DigestConfig config,
        Variables variables,
        Lookups lookup
    ) {
        return switch (section) {
            case Fixed fixed -> fixedSection(fixed, issue, variables);
            case Listed listed ->
                listedSection(listed, issue, variables, ListItems.of(listed.source(), issue, config, lookup));
        };
    }

    // The section with each entry written in a format that reads well. Entries with no such format
    // are left out, and so is the section if none are left.
    private static Optional<BookSection> fixedSection(Fixed fixed, Issue issue, Variables variables) {
        final var entries = IntStream.range(0, fixed.entries().size())
            .mapToObj(index -> pick(fixed.entries().get(index).formats(), variables, issue, fixed.id(), index))
            .flatMap(Optional::stream)
            .toList();

        if (entries.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new BookSection(
            fixed.id(),
            title(fixed, variables),
            entries,
            fixed.maxPages(),
            left -> Optional.empty()
        ));
    }

    // The `intro`, an entry for each item up to the `limit`, and a `more` entry for any left out.
    // Nothing if no item's entry reads well, e.g. if the list is empty.
    private static Optional<BookSection> listedSection(Listed listed, Issue issue, Variables variables, List<ListItem> items) {
        final var shown = listed.limit() == 0 ? items : items.subList(0, Math.min(listed.limit(), items.size()));
        final var listVariables = variables.with(Map.of("count", Amount.count(items.size())));
        final var itemEntries = IntStream.range(0, shown.size())
            .mapToObj(index -> {
                final var item = shown.get(index);
                final var entry = listed.entry().forKeys(item.keys());
                return pick(entry, listVariables.with(item.values()), issue, listed.id(), index);
            })
            .flatMap(Optional::stream)
            .toList();
        if (itemEntries.isEmpty()) {
            return Optional.empty();
        }

        final var intro = listed.intro().flatMap(formats -> pick(formats, listVariables, issue, listed.id(), INTRO));
        // Items cut by the `limit`, and items whose entry doesn't read well, are left out before
        // the layout cuts any more
        final var leftOutBeforeLayout = items.size() - itemEntries.size();
        return Optional.of(new BookSection(
            listed.id(),
            title(listed, variables),
            Stream.concat(intro.stream(), itemEntries.stream()).toList(),
            listed.maxPages(),
            leftOutByLayout -> more(
                listed,
                listVariables,
                issue,
                Math.min(leftOutByLayout, itemEntries.size()) + leftOutBeforeLayout
            )
        ));
    }

    // The `more` entry, saying how many items were left out in all, or nothing if none were. The
    // layout cuts entries from the end, so it only cuts the `intro` after every item, and the
    // `intro` isn't counted as one.
    private static Optional<Component> more(Listed listed, Variables listVariables, Issue issue, int leftOut) {
        if (leftOut == 0) {
            return Optional.empty();
        }
        return listed.more().flatMap(more -> pick(
            more,
            listVariables.with(Map.of("more", Amount.count(leftOut))),
            issue,
            listed.id(),
            MORE
        ));
    }

    private static Component title(Section section, Variables variables) {
        return variables.format(section.title());
    }

    // One of the entry's formats that reads well, picked by the issue and where the entry is in
    // its section, so the same issue always picks the same format
    private static Optional<Component> pick(
        Variations variations,
        Variables variables,
        Issue issue,
        String section,
        int position
    ) {
        final var readable = variations.templates().stream()
            .map(variables::formatIfReadable)
            .flatMap(Optional::stream)
            .toList();
        if (readable.isEmpty()) {
            return Optional.empty();
        }

        final var random = new Random(Objects.hash(issue.number(), section, position));
        return Optional.of(readable.get(random.nextInt(readable.size())));
    }

    /**
     * The values every template can show: the issue's title and author, its other values, and the
     * previous issue's as {@code previous.*}. Each of the issue's numbers has its previous one too,
     * for filters like {@code change}.
     */
    static Variables variables(
        Issue issue,
        Optional<Issue> previous,
        DigestConfig config,
        BookConfig book,
        Function<UUID, Component> names
    ) {
        final var values = new HashMap<String, Value>();
        values.put("title", Text.of(issue.title()));
        values.put("author", Text.of(issue.author()));

        final var current = new HashMap<>(issueValues(issue, config, book));
        current.putAll(groupValues(issue, config.groups(), names));
        final var before = new HashMap<String, Value>();
        previous.ifPresent(last -> {
            before.putAll(issueValues(last, config, book));
            before.putAll(groupValues(last, groupsIn(last, config), names));
        });
        current.forEach((name, value) -> values.put(name, withPrevious(value, before.get(name))));
        before.forEach((name, value) -> values.put("previous." + name, value));

        return new Variables(values, new Filters(config.comparisons()));
    }

    // The number with its value in the previous issue, if both are numbers
    private static Value withPrevious(Value value, Value previous) {
        if (value instanceof Amount amount && previous instanceof Amount before) {
            return amount.withPrevious(before.raw());
        }
        return value;
    }

    // The config's groups the issue has results for. A group added since the issue was published
    // has no previous values, rather than looking like it went up from nothing.
    private static List<StatGroup> groupsIn(Issue issue, DigestConfig config) {
        return config.groups().stream().filter(group -> issue.groups().containsKey(group.id())).toList();
    }

    // The issue's own values, e.g. `issue.number`
    private static Map<String, Value> issueValues(Issue issue, DigestConfig config, BookConfig book) {
        final var dates = book.dates().withZone(config.timezone());
        final var values = new HashMap<String, Value>();
        values.put("issue.number", Amount.count(issue.number()));
        values.put("issue.dates", Text.of(IssueDates.between(issue.started(), issue.ended(), config.timezone())));
        values.put("issue.from", Text.of(dates.format(issue.started())));
        values.put("issue.to", Text.of(dates.format(issue.ended())));
        values.put(
            "issue.period", Text.of(switch (config.schedule().every()) {
                case DAY -> "Daily";
                case WEEK -> "Weekly";
                case MONTH -> "Monthly";
            })
        );
        values.put("issue.active", Amount.count(issue.activePlayers().size()));
        values.put("issue.new", Amount.count(issue.newPlayers().size()));
        values.put("issue.deaths", Amount.count(issue.moments().deaths().size()));
        values.put("issue.advancements", Amount.count(issue.moments().advancements().size()));
        values.put("issue.firsts", Amount.count(issue.moments().firsts().size()));
        return values;
    }

    // Each of the groups' values in the issue, e.g. `miner.total`
    private static Map<String, Value> groupValues(
        Issue issue,
        List<StatGroup> groups,
        Function<UUID, Component> names
    ) {
        final var values = new HashMap<String, Value>();
        for (final var group : groups) {
            final var result = issue.group(group.id());
            values.put(group.id() + ".total", Amount.of(result.total(), group.unit()));
            values.put(group.id() + ".players", Amount.count(result.players().size()));
            result.players().stream().findFirst().ifPresent(leader -> {
                values.put(group.id() + ".leader", new Text(names.apply(leader.player())));
                values.put(group.id() + ".leader.value", Amount.of(leader.value(), group.unit()));
            });
        }
        return values;
    }
}
