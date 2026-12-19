package dev.seeruk.bundle.leaders;

import dev.seeruk.bundle.core.names.PlayerNames;
import dev.seeruk.bundle.leaders.Leaderboard.Standing;
import dev.seeruk.bundle.leaders.LeadersConfig.Board;
import dev.seeruk.bundle.leaders.LeadersConfig.Category;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.server.MinecraftServer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.stream.IntStream;

/**
 * Chat messages for whoever asked to see a category's board.
 */
public final class BoardMessages {
    private BoardMessages() {}

    /**
     * The category's board as of the last refresh, as one message: the header, then the
     * category's top players, a line each, or the board's {@code empty} line if nobody's ranked.
     * The viewer's line is wrapped in {@code ownLine}, and added at the end if they're ranked
     * below the top players.
     *
     * @param server   The server.
     * @param board    The config's {@code board} settings.
     * @param category The category to show.
     * @param viewer   The player who asked to see the board, if it wasn't e.g. the console.
     */
    public static Component of(MinecraftServer server, Board board, Category category, Optional<UUID> viewer) {
        final var standings = Leaders.board(category.id());
        final var lines = new ArrayList<Component>();
        lines.add(board.header().format(Map.of("category", category.displayTitle())));
        if (standings.isEmpty()) {
            lines.add(board.empty().format(Map.of("category", category.displayTitle())));
        } else {
            lines.addAll(topLines(server, board, category, standings, viewer));
        }
        return ComponentUtils.formatList(lines, Component.literal("\n"));
    }

    /**
     * The message saying there's no category with the ID.
     */
    public static Component unknownCategory(Board board, String id) {
        return board.unknownCategory().format(Map.of("category", Component.literal(id)));
    }

    // A line for each of the top players, then the viewer's if they're ranked below them
    private static List<Component> topLines(
        MinecraftServer server,
        Board board,
        Category category,
        List<Standing> standings,
        Optional<UUID> viewer
    ) {
        final var lines = new ArrayList<Component>();
        final var top = Math.min(board.size(), standings.size());
        for (var index = 0; index < top; index++) {
            lines.add(line(server, board, category, standings.get(index), index + 1, viewer));
        }
        indexBelow(standings, top, viewer).ifPresent(index ->
            lines.add(line(server, board, category, standings.get(index), index + 1, viewer)));
        return lines;
    }

    // The line for the player at the rank, wrapped in `ownLine` if they're the viewer
    private static Component line(
        MinecraftServer server,
        Board board,
        Category category,
        Standing standing,
        int rank,
        Optional<UUID> viewer
    ) {
        final var values = new HashMap<String, Component>();
        values.put("rank", Component.literal(String.valueOf(rank)));
        values.put("player", PlayerNames.displayName(server, standing.player()));
        values.put("value", Component.literal(category.unit().format(standing.value())));
        values.put("category", category.displayTitle());
        final var description = category.boardDescription().orElse(category.description()).format(values);
        values.put("description", description);
        final var line = board.line().format(values);
        if (!viewer.equals(Optional.of(standing.player()))) {
            return line;
        }

        values.put("line", line);
        return board.ownLine().format(values);
    }

    // Where the viewer is on the board, if they're on it after the first `top` players
    private static OptionalInt indexBelow(List<Standing> standings, int top, Optional<UUID> viewer) {
        if (viewer.isEmpty()) {
            return OptionalInt.empty();
        }
        return IntStream.range(top, standings.size())
            .filter(index -> standings.get(index).player().equals(viewer.get()))
            .findFirst();
    }
}
