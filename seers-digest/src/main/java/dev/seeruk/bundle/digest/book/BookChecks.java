package dev.seeruk.bundle.digest.book;

import dev.seeruk.bundle.digest.DigestConfig;
import dev.seeruk.bundle.digest.api.Issue;
import dev.seeruk.bundle.digest.api.Issue.DeathMessage;
import dev.seeruk.bundle.digest.api.Issue.GroupResult;
import dev.seeruk.bundle.digest.api.Issue.PlayerTotal;
import dev.seeruk.bundle.digest.book.BookConfig.Fixed;
import dev.seeruk.bundle.digest.book.BookConfig.Listed;
import dev.seeruk.bundle.digest.book.BookConfig.Variations;
import dev.seeruk.bundle.digest.book.ListItems.ListItem;
import dev.seeruk.bundle.digest.book.template.Value;
import dev.seeruk.bundle.digest.book.template.Value.Amount;
import dev.seeruk.bundle.digest.book.template.Value.Text;
import dev.seeruk.bundle.digest.book.template.Variables;
import dev.seeruk.bundle.text.TextTemplate;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.network.chat.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Checks a book's templates for placeholders that can never be shown, e.g. a value that doesn't
 * exist where it's used, or a filter that can't be used on it.
 */
public final class BookChecks {
    private static final UUID PLAYER = new UUID(0, 1);
    private static final Instant FELL = Instant.EPOCH;
    private static final Instant BITTEN = FELL.plusSeconds(1);
    private static final Instant BITTEN_AGAIN = FELL.plusSeconds(2);

    // An advancement of each frame, by ID
    private static final Map<String, AdvancementInfo> ADVANCEMENTS = Arrays.stream(AdvancementType.values())
        .collect(Collectors.toMap(
            frame -> "check:" + frame.getSerializedName(),
            frame -> new AdvancementInfo(Component.literal("Advancement"), frame, 0)
        ));

    private static final Lookups LOOKUPS = new Lookups(
        player -> Component.literal("Player"),
        id -> Optional.ofNullable(ADVANCEMENTS.get(id))
    );

    private BookChecks() {}

    /**
     * What's wrong with the book's templates, one problem per placeholder, e.g. {@code In section
     * deaths, ${message|km}: km needs a number, not text}. Each placeholder is checked with values
     * like an issue's, where every list has every kind of item, and every group has a leader.
     */
    public static List<String> problems(BookConfig book, DigestConfig config) {
        final var issue = sample(2, 2, config);
        final var base = BookWriter.variables(issue, Optional.of(sample(1, 1, config)), config, book, LOOKUPS.names());
        final var problems = new ArrayList<String>();

        check(problems, "the cover", book.cover().template(), List.of(base));
        final var contents = book.contents();
        final Map<String, Value> page = Map.of("page", Amount.count(1));
        check(problems, "the contents", contents.title(), List.of(base));
        check(
            problems,
            "the contents",
            contents.entry(),
            List.of(base.with(page).with(Map.of("section", Text.of("Section"))))
        );
        check(problems, "the contents", contents.hover(), List.of(base.with(page)));
        checkNameHover(problems, book.nameHover());

        for (final var section : book.sections()) {
            final var where = "section " + section.id();
            check(problems, where, section.title(), List.of(base));
            switch (section) {
                case Fixed fixed ->
                    fixed.entries().forEach(entry -> check(problems, where, entry.formats(), List.of(base)));
                case Listed listed -> checkListed(problems, where, listed, issue, config, base);
            }
        }
        return problems;
    }

    // Checks the `intro` and `more` with the list's values. Each keyed entry is checked with the
    // items that have its key, at any position, and the `default` entry with every item.
    private static void checkListed(
        List<String> problems,
        String where,
        Listed listed,
        Issue issue,
        DigestConfig config,
        Variables base
    ) {
        final var listVariables = base.with(Map.of("count", Amount.count(1)));
        listed.intro().ifPresent(intro -> check(problems, where, intro, List.of(listVariables)));
        listed.more().ifPresent(more -> check(
            problems,
            where,
            more,
            List.of(listVariables.with(Map.of("more", Amount.count(1))))
        ));

        final var items = ListItems.of(listed.source(), issue, config, LOOKUPS);
        check(problems, where, listed.entry().fallback(), itemVariables(listVariables, items));
        listed.entry().byKey().forEach((key, variations) -> {
            final var keyed = items.stream().filter(item -> item.keys().contains(key)).toList();
            check(problems, where, variations, itemVariables(listVariables, keyed));
        });
    }

    // Adds a problem for each placeholder in the name hover except `${username}`, its only value
    private static void checkNameHover(List<String> problems, TextTemplate nameHover) {
        nameHover.placeholders().stream()
            .distinct()
            .filter(placeholder -> !placeholder.equals("username"))
            .forEach(placeholder -> problems.add(
                "In the name hover, ${%s}: only ${username} can be used here".formatted(placeholder)
            ));
    }

    // The list's values, with each item's own added
    private static List<Variables> itemVariables(Variables listVariables, List<ListItem> items) {
        return items.stream().map(item -> listVariables.with(item.values())).toList();
    }

    // Checks each of the templates, as any of them can be picked
    private static void check(List<String> problems, String where, Variations variations, List<Variables> candidates) {
        variations.templates().forEach(template -> check(problems, where, template, candidates));
    }

    // Adds a problem for each placeholder that can't be shown with any of the candidates' values.
    // There are none if there are no candidates, e.g. for a ranking of a group that doesn't exist,
    // which is reported on its own.
    private static void check(List<String> problems, String where, TextTemplate template, List<Variables> candidates) {
        if (candidates.isEmpty()) {
            return;
        }

        for (final var placeholder : template.placeholders().stream().distinct().toList()) {
            final var found = candidates.stream().map(candidate -> candidate.problem(placeholder)).toList();
            if (found.stream().allMatch(Optional::isPresent)) {
                problems.add("In %s, ${%s}: %s".formatted(where, placeholder, found.getFirst().orElseThrow()));
            }
        }
    }

    // An issue where each group's total is its only player's score, `scale` times 1,000, and
    // there's a death, advancement, and first of every kind. Essentially, a very comprehensive
    // issue that covers as many bases as possible, to test configuration with.
    private static Issue sample(int number, long scale, DigestConfig config) {
        final var groups = config.groups().stream().collect(Collectors.toMap(
            DigestConfig.StatGroup::id,
            group -> new GroupResult(scale * 1_000, List.of(new PlayerTotal(PLAYER, scale * 1_000)))
        ));
        final var deaths = List.of(
            death("minecraft:fall", Optional.empty(), FELL),
            death("minecraft:mob_attack", Optional.of("minecraft:zombie"), BITTEN),
            death("minecraft:mob_attack", Optional.of("minecraft:zombie"), BITTEN_AGAIN)
        );
        final var advancements = ADVANCEMENTS.keySet().stream()
            .map(id -> new Issue.Earned(PLAYER, id, FELL))
            .toList();
        final var firsts = List.of(
            new Issue.First(PLAYER, "advancement:check:task", FELL),
            new Issue.First(PLAYER, "advancement:check:goal", FELL),
            new Issue.First(PLAYER, "advancement:check:challenge", FELL),
            new Issue.First(PLAYER, "cause_of_death:minecraft:fall", FELL),
            new Issue.First(PLAYER, "killer:minecraft:zombie", BITTEN),
            new Issue.First(PLAYER, "killer_cause:minecraft:mob_attack/minecraft:zombie", BITTEN_AGAIN)
        );

        return new Issue(
            number,
            "Title",
            "Author",
            FELL,
            BITTEN_AGAIN,
            groups,
            List.of(PLAYER),
            List.of(PLAYER),
            new Issue.Moments(deaths, advancements, firsts)
        );
    }

    private static Issue.Death death(String cause, Optional<String> killer, Instant at) {
        final var message = new DeathMessage("%s died", List.of(new DeathMessage.Arg.Player(PLAYER)));
        return new Issue.Death(PLAYER, cause, killer, Optional.empty(), message, at);
    }
}
