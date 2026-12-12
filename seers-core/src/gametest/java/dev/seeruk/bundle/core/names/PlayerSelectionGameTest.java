package dev.seeruk.bundle.core.names;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.players.NameAndId;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import static dev.seeruk.bundle.core.testing.TestPlayers.player;

public class PlayerSelectionGameTest {
    @GameTest
    public void matchesPlayersByUuid(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        // The server has never seen either player
        final var id = UUID.randomUUID();
        final var selection = PlayerSelection.of(List.of(id.toString()));

        helper.assertTrue(selection.matches(server, id), "Should match the player");
        helper.assertFalse(selection.matches(server, UUID.randomUUID()), "Shouldn't match another player");
        helper.succeed();
    }

    @GameTest
    public void matchesOnlinePlayersByUsernameIgnoringCase(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var player = player(helper);
        final var other = player(helper);
        final var selection = PlayerSelection.of(List.of(player.getGameProfile().name().toUpperCase(Locale.ROOT)));

        helper.assertTrue(selection.matches(server, player.getUUID()), "Should match the player");
        helper.assertFalse(selection.matches(server, other.getUUID()), "Shouldn't match another player");
        helper.succeed();
    }

    @GameTest
    public void matchesOfflinePlayersByUsername(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var id = UUID.randomUUID();
        final var player = new NameAndId(id, "offline_" + id.toString().substring(0, 8));
        server.services().nameToIdCache().add(player);

        helper.assertTrue(
            PlayerSelection.of(List.of(player.name())).matches(server, id),
            "Should match the player"
        );
        helper.succeed();
    }

    @GameTest
    public void leaveOutOfKeepsEveryoneElse(GameTestHelper helper) {
        final var selected = UUID.randomUUID();
        final var other = UUID.randomUUID();
        final var selection = PlayerSelection.of(List.of(selected.toString()));

        helper.assertValueEqual(
            selection.leaveOutOf(helper.getLevel().getServer(), Map.of(selected, 1, other, 2)),
            Map.of(other, 2),
            "players left"
        );
        helper.succeed();
    }
}
