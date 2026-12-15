package dev.seeruk.bundle.core.names;

import dev.seeruk.bundle.core.mixin.CachedUserNameToIdResolverAccessor;
import dev.seeruk.bundle.core.mixin.GameProfileInfoAccessor;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.ChatFormatting;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.players.CachedUserNameToIdResolver;
import net.minecraft.server.players.NameAndId;

import java.io.IOException;
import java.nio.file.Files;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import static dev.seeruk.bundle.core.testing.TestNames.rename;
import static dev.seeruk.bundle.core.testing.TestPlayers.player;

public class PlayerNamesGameTest {
    private static NameAndId offline() {
        final var id = UUID.randomUUID();
        return new NameAndId(id, "offline_" + id.toString().substring(0, 8));
    }

    @GameTest
    public void displayNameIsUsernameForOnlinePlayers(GameTestHelper helper) {
        final var player = player(helper);

        final var name = PlayerNames.displayName(helper.getLevel().getServer(), player.getUUID());
        helper.assertValueEqual(name.getString(), player.getGameProfile().name(), "display name");
        helper.succeed();
    }

    @GameTest
    public void displayNameIsLastSeenUsernameForOfflinePlayers(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var player = offline();
        server.services().nameToIdCache().add(player);

        helper.assertValueEqual(
            PlayerNames.displayName(server, player.id()).getString(),
            player.name(),
            "display name"
        );
        helper.succeed();
    }

    @GameTest
    public void displayNameIsUuidForUnknownPlayers(GameTestHelper helper) {
        final var id = UUID.randomUUID();

        helper.assertValueEqual(
            PlayerNames.displayName(helper.getLevel().getServer(), id).getString(),
            id.toString(),
            "display name"
        );
        helper.succeed();
    }

    @GameTest
    public void displayNameUsesNameFromListeners(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var player = offline();
        server.services().nameToIdCache().add(player);
        rename(player.id(), Component.literal("Renamed"));

        helper.assertValueEqual(PlayerNames.displayName(server, player.id()).getString(), "Renamed", "display name");
        helper.succeed();
    }

    @GameTest
    public void displayNameIsStyledForOfflinePlayersTeams(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var scoreboard = server.getScoreboard();
        final var player = offline();
        final var team = scoreboard.addPlayerTeam("core_" + player.id().toString().substring(0, 8));
        server.services().nameToIdCache().add(player);
        rename(player.id(), Component.literal("Renamed"));

        try {
            team.setPlayerPrefix(Component.literal("[T] "));
            scoreboard.addPlayerToTeam(player.name(), team);

            helper.assertValueEqual(
                PlayerNames.displayName(server, player.id()).getString(),
                "[T] Renamed",
                "display name"
            );
        } finally {
            scoreboard.removePlayerTeam(team);
        }

        helper.succeed();
    }

    @GameTest
    public void displayNameDoesNothingWhenHoveredOrClicked(GameTestHelper helper) {
        final var player = player(helper);
        final var style = PlayerNames.displayName(helper.getLevel().getServer(), player.getUUID()).getStyle();

        helper.assertTrue(style.getHoverEvent() == null, "Display name has a hover event");
        helper.assertTrue(style.getClickEvent() == null, "Display name has a click event");
        helper.succeed();
    }

    @GameTest
    public void usernameIfRenamedIsUsernameOfPlayersShownByAnotherName(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var player = offline();
        server.services().nameToIdCache().add(player);
        rename(player.id(), Component.literal("Renamed"));

        helper.assertValueEqual(
            PlayerNames.usernameIfRenamed(server, player.id()),
            Optional.of(player.name()),
            "username"
        );
        helper.succeed();
    }

    @GameTest
    public void usernameIfRenamedIsEmptyForPlayersShownByTheirUsername(GameTestHelper helper) {
        final var player = player(helper);

        helper.assertTrue(
            PlayerNames.usernameIfRenamed(helper.getLevel().getServer(), player.getUUID()).isEmpty(),
            "Shouldn't have a username"
        );
        helper.succeed();
    }

    @GameTest
    public void usernameIfRenamedIsEmptyForPlayersShownByTheirUsernameRestyled(GameTestHelper helper) {
        final var player = player(helper);
        rename(player.getUUID(), Component.literal(player.getGameProfile().name()).withStyle(ChatFormatting.RED));

        helper.assertTrue(
            PlayerNames.usernameIfRenamed(helper.getLevel().getServer(), player.getUUID()).isEmpty(),
            "Shouldn't have a username"
        );
        helper.succeed();
    }

    @GameTest
    public void usernameIfRenamedIsEmptyForUnknownUsernames(GameTestHelper helper) {
        final var id = UUID.randomUUID();
        rename(id, Component.literal("Renamed"));

        helper.assertTrue(
            PlayerNames.usernameIfRenamed(helper.getLevel().getServer(), id).isEmpty(),
            "Shouldn't have a username"
        );
        helper.succeed();
    }

    @GameTest
    public void vanillasProfileCacheCanBeReadByUsername(GameTestHelper helper) throws IOException {
        // The GameTest server has its own resolver, so Vanilla's cache is made here
        final var folder = Files.createTempDirectory("seers-core-gametest");
        final var cache = new CachedUserNameToIdResolver(null, folder.resolve("usercache.json").toFile());
        final var player = offline();

        try {
            cache.add(player);
            final var profile = ((CachedUserNameToIdResolverAccessor) cache).getProfilesByName()
                .get(player.name().toLowerCase(Locale.ROOT));

            helper.assertValueEqual(((GameProfileInfoAccessor) profile).getNameAndId(), player, "profile");
        } finally {
            Files.deleteIfExists(folder.resolve("usercache.json"));
            Files.deleteIfExists(folder);
        }

        helper.succeed();
    }
}
