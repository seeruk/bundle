package dev.seeruk.bundle.digest.book;

import dev.seeruk.bundle.digest.DigestConfig;
import dev.seeruk.bundle.digest.api.Issue;
import dev.seeruk.bundle.digest.api.Issue.DeathMessage.Arg;
import dev.seeruk.bundle.digest.api.Issue.PlayerTotal;
import dev.seeruk.bundle.digest.book.template.Value;
import dev.seeruk.bundle.digest.book.template.Value.Amount;
import dev.seeruk.bundle.digest.book.template.Value.Text;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * The items of the lists a book's sections can show (see {@link ListSource}), each with the values
 * its entry can show.
 */
final class ListItems {
    // Advancements' frames, from the highest ranked
    private static final List<AdvancementType> FRAME_RANKS = List.of(
        AdvancementType.CHALLENGE,
        AdvancementType.GOAL,
        AdvancementType.TASK
    );

    private ListItems() {}

    /**
     * One item of a list.
     *
     * @param keys   What kind of item it is, by its list's keys (see
     *               {@link ListSource.Kind#keys()}), most specific first: its group for leaders and
     *               rankings, {@code once} for deaths that happened once, its frame for
     *               advancements, and its kind for firsts, after its frame for advancements.
     * @param values Its values, by name.
     */
    record ListItem(List<String> keys, Map<String, Value> values) {}

    /**
     * The list's items, in its order.
     */
    static List<ListItem> of(ListSource source, Issue issue, DigestConfig config, Lookups lookup) {
        final var moments = issue.moments();
        final var names = lookup.names();
        return switch (source.kind()) {
            case DEATHS -> deaths(moments.deaths(), names);
            case ADVANCEMENTS -> advancements(moments.advancements(), lookup);
            case FIRSTS -> firsts(moments, lookup);
            case NEW_PLAYERS -> issue.newPlayers().stream().map(player -> item(player(player, names))).toList();
            case LEADERS -> inTurns(leaders(config.groups(), issue)).stream()
                .map(led -> leader(led, names))
                .toList();
            case RANKING -> config.groups().stream()
                .filter(group -> source.group().orElseThrow().equals(group.id()))
                .findFirst()
                .map(group -> ranking(group, issue, names))
                .orElse(List.of());
        };
    }

    // One item for each kind of death each player had, i.e. by the same cause and killer, with
    // how many times they had it, and the first one's message. They're ranked by how many times,
    // most first, then by which happened first.
    private static List<ListItem> deaths(List<Issue.Death> deaths, Function<UUID, Component> names) {
        record Kind(UUID player, String cause, Optional<String> killer, Optional<UUID> killerPlayer) {}
        final var byKind = deaths.stream().collect(Collectors.groupingBy(
            death -> new Kind(death.player(), death.cause(), death.killer(), death.killerPlayer()),
            LinkedHashMap::new,
            Collectors.toList()
        ));

        // Stable, so kinds with as many deaths stay in the order they first happened
        return byKind.values().stream()
            .sorted(Comparator.comparingInt((List<Issue.Death> kind) -> kind.size()).reversed())
            .map(kind -> {
                final var values = death(kind.getFirst(), names);
                values.put("times", Amount.count(kind.size()));
                return new ListItem(kind.size() == 1 ? List.of("once") : List.of(), values);
            })
            .toList();
    }

    // A death's player, message, and killer, if something killed them
    private static Map<String, Value> death(Issue.Death death, Function<UUID, Component> names) {
        final var values = player(death.player(), names);
        values.put("message", new Text(message(death.message(), names)));
        killer(death, names).ifPresent(killer -> values.put("killer", new Text(killer)));
        return values;
    }

    // The death message, with players' names as they are now
    private static Component message(Issue.DeathMessage message, Function<UUID, Component> names) {
        final var args = message.args().stream().map(arg -> switch (arg) {
            case Arg.Player player -> names.apply(player.player());
            case Arg.Text text -> text.text();
        }).toArray();
        return Component.translatable(message.key(), args);
    }

    // The player's name if a player killed them, or the name of the kind of entity that did
    private static Optional<Component> killer(Issue.Death death, Function<UUID, Component> names) {
        if (death.killerPlayer().isPresent()) {
            return death.killerPlayer().map(names);
        }
        return death.killer()
            .flatMap(type -> Optional.ofNullable(Identifier.tryParse(type)))
            .map(type -> Component.translatable(Util.makeDescriptionId("entity", type)));
    }

    // One item for each advancement earned, with everyone who earned it, in the order they did.
    // They're ranked by frame, then by depth, deepest first, then by who earned them first.
    // Advancements that no longer exist are left out, as there's nothing to show for them.
    private static List<ListItem> advancements(List<Issue.Earned> earned, Lookups lookup) {
        final var byAdvancement = earned.stream().collect(Collectors.groupingBy(
            Issue.Earned::advancement,
            LinkedHashMap::new,
            Collectors.mapping(Issue.Earned::player, Collectors.toCollection(LinkedHashSet::new))
        ));

        record Ranked(AdvancementInfo info, Set<UUID> players) {}

        // Stable, so ties stay in the order they were first earned
        return byAdvancement.entrySet().stream()
            .flatMap(entry -> lookup.advancements().apply(entry.getKey())
                .map(info -> new Ranked(info, entry.getValue()))
                .stream())
            .sorted(Comparator.comparingInt((Ranked item) -> FRAME_RANKS.indexOf(item.info.frame()))
                .thenComparing(item -> item.info.depth(), Comparator.reverseOrder()))
            .map(item -> {
                final var values = new HashMap<String, Value>();
                values.put("advancement", new Text(item.info.title()));
                values.put("players", new Text(joined(item.players.stream().map(lookup.names()).toList())));
                return new ListItem(List.of(item.info.frame().getSerializedName()), values);
            })
            .toList();
    }

    // One item for each first, newest first, with challenges before the rest. The other
    // advancements and the deaths take turns, so a section cut short still shows some of each.
    private static List<ListItem> firsts(Issue.Moments moments, Lookups lookup) {
        final var challenges = new ArrayList<ListItem>();
        final var advancements = new ArrayList<ListItem>();
        final var deaths = new ArrayList<ListItem>();
        moments.firsts().stream()
            .sorted(Comparator.comparing(Issue.First::at).reversed())
            .flatMap(first -> first(first, moments.deaths(), lookup).stream())
            .forEach(item -> {
                if (item.keys().contains(AdvancementType.CHALLENGE.getSerializedName())) {
                    challenges.add(item);
                } else if (item.keys().contains("advancement")) {
                    advancements.add(item);
                } else {
                    deaths.add(item);
                }
            });

        final var items = new ArrayList<>(challenges);
        items.addAll(alternated(advancements, deaths));
        return List.copyOf(items);
    }

    // The items of both lists, taking one from each in turn, then the rest of the longer one
    private static List<ListItem> alternated(List<ListItem> one, List<ListItem> other) {
        final var items = new ArrayList<ListItem>();
        for (var index = 0; index < Math.max(one.size(), other.size()); index++) {
            if (index < one.size()) {
                items.add(one.get(index));
            }
            if (index < other.size()) {
                items.add(other.get(index));
            }
        }
        return items;
    }

    // A first's player, and what it was about: the advancement, or the death it came from. Left
    // out if that advancement no longer exists, that death can't be found, or `what` has no kind.
    private static Optional<ListItem> first(Issue.First first, List<Issue.Death> deaths, Lookups lookup) {
        final var separator = first.what().indexOf(':');
        if (separator < 0) {
            return Optional.empty();
        }
        final var kind = first.what().substring(0, separator);
        final var about = first.what().substring(separator + 1);

        return switch (kind) {
            case "advancement" -> lookup.advancements().apply(about).map(info -> {
                final var values = player(first.player(), lookup.names());
                values.put("advancement", new Text(info.title()));
                return new ListItem(List.of(info.frame().getSerializedName(), kind), values);
            });
            // The death and its first were recorded at the same instant
            case "killer", "killer_cause", "cause_of_death" -> deaths.stream()
                .filter(death -> death.player().equals(first.player()) && death.at().equals(first.at()))
                .findFirst()
                .map(death -> new ListItem(List.of(kind), death(death, lookup.names())));
            default -> Optional.empty();
        };
    }

    // The names as a list, e.g. "Seer, Alex, and Steve", or "Seer and Alex" for two
    private static Component joined(List<Component> names) {
        final var joined = Component.empty();
        for (var index = 0; index < names.size(); index++) {
            joined.append(separator(index, names.size()));
            joined.append(names.get(index));
        }
        return joined;
    }

    // What goes before the name at the index in a list of that many names
    private static String separator(int index, int count) {
        if (index == 0) {
            return "";
        }
        if (index < count - 1) {
            return ", ";
        }
        if (count == 2) {
            return " and ";
        }
        return ", and ";
    }

    // A group, and the player who scored the most in it
    private record Led(DigestConfig.StatGroup group, PlayerTotal leader) {}

    // Each group's leader, in the config's order, for groups anyone scored in
    private static List<Led> leaders(List<DigestConfig.StatGroup> groups, Issue issue) {
        return groups.stream()
            .flatMap(group -> issue.group(group.id()).players().stream()
                .findFirst()
                .map(leader -> new Led(group, leader))
                .stream())
            .toList();
    }

    // The leaders, each the next in order led by a different player from the one before, if there
    // is one, so one player's leads are spread out, rather than all in a row
    private static List<Led> inTurns(List<Led> leaders) {
        final var remaining = new ArrayList<>(leaders);
        final var ordered = new ArrayList<Led>();
        while (!remaining.isEmpty()) {
            final var next = remaining.stream()
                .filter(led -> ordered.isEmpty() || !led.leader().player().equals(ordered.getLast().leader().player()))
                .findFirst()
                .orElse(remaining.getFirst());
            remaining.remove(next);
            ordered.add(next);
        }
        return ordered;
    }

    // The group's leader, and their total
    private static ListItem leader(Led led, Function<UUID, Component> names) {
        final var values = player(led.leader().player(), names);
        values.put("group", Text.of(readable(led.group().id())));
        values.put("value", Amount.of(led.leader().value(), led.group().unit()));
        return new ListItem(List.of(led.group().id()), values);
    }

    // The group's players, highest first, with their ranks
    private static List<ListItem> ranking(DigestConfig.StatGroup group, Issue issue, Function<UUID, Component> names) {
        final var players = issue.group(group.id()).players();
        return IntStream.range(0, players.size()).mapToObj(index -> {
            final var values = player(players.get(index).player(), names);
            values.put("rank", Amount.count(index + 1));
            values.put("value", Amount.of(players.get(index).value(), group.unit()));
            return new ListItem(List.of(group.id()), values);
        }).toList();
    }

    // The player's name, in a map the item's other values can be added to
    private static Map<String, Value> player(UUID player, Function<UUID, Component> names) {
        final var values = new HashMap<String, Value>();
        values.put("player", new Text(names.apply(player)));
        return values;
    }

    private static ListItem item(Map<String, Value> values) {
        return new ListItem(List.of(), values);
    }

    // A group's ID as words, e.g. "Night owl" for `night_owl`
    private static String readable(String id) {
        final var words = id.replace('_', ' ');
        return words.isEmpty() ? words : Character.toUpperCase(words.charAt(0)) + words.substring(1);
    }
}
