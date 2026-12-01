package dev.seeruk.bundle.digest.command;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.seeruk.bundle.digest.Archive;
import dev.seeruk.bundle.digest.Moments;
import dev.seeruk.bundle.digest.SeersDigest;
import dev.seeruk.bundle.digest.api.Issue;
import dev.seeruk.bundle.digest.lectern.DigestLecterns;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.VillagerProfession;

import net.minecraft.world.item.component.WrittenBookContent;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static dev.seeruk.bundle.core.testing.TestCommands.adminSource;
import static dev.seeruk.bundle.core.testing.TestCommands.execute;
import static dev.seeruk.bundle.core.testing.TestCommands.executeAsAdmin;
import static dev.seeruk.bundle.core.testing.TestPlayers.player;
import static dev.seeruk.bundle.core.testing.TestPlayers.systemMessages;
import static dev.seeruk.bundle.digest.DigestFixtures.LECTERN;
import static dev.seeruk.bundle.digest.DigestFixtures.playerFacingLectern;
import static dev.seeruk.bundle.digest.DigestFixtures.playerFacingVillager;
import static dev.seeruk.bundle.digest.DigestFixtures.villager;

public class DigestCommandGameTest {
    // The command uses the server's config and schedule, which other tests don't touch

    // Archives an issue where only the player was active, returning its number
    private static int archive(GameTestHelper helper, ServerPlayer player) {
        final var server = helper.getLevel().getServer();
        final var number = Archive.nextIssueNumber(server);
        final var at = Instant.parse("2026-11-22T18:00:00Z");
        Archive.add(
            server,
            new Issue(number, "Test Digest", "Tests", at, at, Map.of(), List.of(player.getUUID()), List.of(), Issue.Moments.EMPTY),
            WrittenBookContent.EMPTY
        );
        return number;
    }

    // The cover of the book the player was given, as plain text
    private static String cover(ServerPlayer player) {
        return player.getInventory().getNonEquipmentItems().stream()
            .map(stack -> stack.get(DataComponents.WRITTEN_BOOK_CONTENT))
            .filter(Objects::nonNull)
            .findFirst()
            .map(content -> content.pages().getFirst().raw().getString())
            .orElse("");
    }

    @GameTest
    public void registersNameAndNamespacedName(GameTestHelper helper) {
        final var root = helper.getLevel().getServer().getCommands().getDispatcher().getRoot();

        helper.assertTrue(root.getChild(DigestCommand.NAME) != null, "Command not registered as " + DigestCommand.NAME);
        helper.assertTrue(
            root.getChild(SeersDigest.MOD_ID + ":" + DigestCommand.NAME) != null,
            "Command not registered as " + SeersDigest.MOD_ID + ":" + DigestCommand.NAME
        );
        helper.succeed();
    }

    @GameTest
    public void publishPublishesWhatHappened(GameTestHelper helper) throws CommandSyntaxException {
        final var server = helper.getLevel().getServer();
        final var player = player(helper);
        // Publishing once first makes sure the server's issue has started, as publishing before
        // it has only starts it. Dying after that makes the player active in the next one.
        executeAsAdmin(helper, player, DigestCommand.NAME + " publish");
        Moments.recordDeath(
            player,
            helper.getLevel().damageSources().fall(),
            Component.literal("Fell"),
            Clock.systemUTC()
        );

        helper.assertValueEqual(executeAsAdmin(helper, player, DigestCommand.NAME + " publish"), 1, "result");
        final var died = Archive.latest(server).orElseThrow().moments().deaths().stream().map(Issue.Death::player).toList();
        helper.assertValueEqual(died, List.of(player.getUUID()), "died in the published issue");
        helper.succeed();
    }

    @GameTest
    public void listShowsEachIssue(GameTestHelper helper) throws CommandSyntaxException {
        final var player = player(helper);
        final var number = archive(helper, player);

        // Run without suppressing what it says, so it can be read
        final var dispatcher = helper.getLevel().getServer().getCommands().getDispatcher();
        helper.assertValueEqual(dispatcher.execute(DigestCommand.NAME + " list", adminSource(player)), 1, "result");
        final var messages = systemMessages(player);
        helper.assertTrue(
            messages.stream().anyMatch(message -> message.contains("#" + number + ": ")),
            "Issue #" + number + " wasn't listed: " + messages
        );
        helper.succeed();
    }

    @GameTest
    public void bookGivesTheNumberedIssue(GameTestHelper helper) throws CommandSyntaxException {
        final var player = player(helper);
        final var number = archive(helper, player);
        // So the numbered issue isn't the latest
        archive(helper, player);

        helper.assertValueEqual(executeAsAdmin(helper, player, DigestCommand.NAME + " book " + number), 1, "result");
        helper.assertTrue(cover(player).contains("issue #" + number), "Wrong issue given: " + cover(player));
        helper.succeed();
    }

    @GameTest
    public void bookGivesTheLatestIssueWithoutANumber(GameTestHelper helper) throws CommandSyntaxException {
        final var player = player(helper);
        final var number = archive(helper, player);

        helper.assertValueEqual(executeAsAdmin(helper, player, DigestCommand.NAME + " book"), 1, "result");
        helper.assertTrue(cover(player).contains("issue #" + number), "Wrong issue given: " + cover(player));
        helper.succeed();
    }

    @GameTest
    public void bookFailsForAnIssueThatDoesNotExist(GameTestHelper helper) throws CommandSyntaxException {
        final var player = player(helper);
        final var number = Archive.nextIssueNumber(helper.getLevel().getServer()) + 1000;

        helper.assertValueEqual(executeAsAdmin(helper, player, DigestCommand.NAME + " book " + number), 0, "result");
        helper.assertTrue(player.getInventory().isEmpty(), "A book was given");
        helper.succeed();
    }

    @GameTest
    public void lecternAddAndRemoveMarkTheLecternInSight(GameTestHelper helper) throws CommandSyntaxException {
        final var player = playerFacingLectern(helper);
        final var pos = helper.absolutePos(LECTERN);

        helper.assertValueEqual(executeAsAdmin(helper, player, DigestCommand.NAME + " lectern add"), 1, "add result");
        helper.assertTrue(DigestLecterns.isMarked(helper.getLevel(), pos), "Lectern wasn't marked");
        helper.assertValueEqual(
            executeAsAdmin(helper, player, DigestCommand.NAME + " lectern remove"),
            1,
            "remove result"
        );
        helper.assertFalse(DigestLecterns.isMarked(helper.getLevel(), pos), "Lectern is still marked");
        helper.succeed();
    }

    @GameTest
    public void lecternAddAndRemoveFailWithoutALecternInSight(GameTestHelper helper) throws CommandSyntaxException {
        final var player = player(helper);
        // Looking straight up, at nothing
        player.setXRot(-90);

        helper.assertValueEqual(executeAsAdmin(helper, player, DigestCommand.NAME + " lectern add"), 0, "add result");
        helper.assertValueEqual(
            executeAsAdmin(helper, player, DigestCommand.NAME + " lectern remove"),
            0,
            "remove result"
        );
        helper.succeed();
    }

    @GameTest
    public void shopAddAndRemoveChangeTheVillagerInSight(GameTestHelper helper) throws CommandSyntaxException {
        final var villager = villager(helper);
        final var player = playerFacingVillager(helper);

        // The server's own config has the shipped shops
        helper.assertValueEqual(
            executeAsAdmin(helper, player, DigestCommand.NAME + " shop add newsie"),
            1,
            "add result"
        );
        helper.assertTrue(
            villager.getVillagerData().profession().is(VillagerProfession.LIBRARIAN),
            "Villager wasn't dressed for the shop"
        );
        helper.assertValueEqual(
            executeAsAdmin(helper, player, DigestCommand.NAME + " shop remove"),
            1,
            "remove result"
        );
        helper.assertTrue(
            villager.getVillagerData().profession().is(VillagerProfession.NONE),
            "Villager still has a job"
        );
        helper.succeed();
    }

    @GameTest
    public void shopAddFailsForAShopThatDoesNotExist(GameTestHelper helper) throws CommandSyntaxException {
        villager(helper);
        final var player = playerFacingVillager(helper);

        helper.assertValueEqual(executeAsAdmin(helper, player, DigestCommand.NAME + " shop add nobody"), 0, "result");
        helper.succeed();
    }

    @GameTest
    public void shopAddAndRemoveFailWithoutAVillagerInSight(GameTestHelper helper) throws CommandSyntaxException {
        final var player = player(helper);
        // Looking straight up, at nothing
        player.setXRot(-90);

        helper.assertValueEqual(
            executeAsAdmin(helper, player, DigestCommand.NAME + " shop add newsie"),
            0,
            "add result"
        );
        helper.assertValueEqual(
            executeAsAdmin(helper, player, DigestCommand.NAME + " shop remove"),
            0,
            "remove result"
        );
        helper.succeed();
    }

    @GameTest
    public void isOnlyForAdmins(GameTestHelper helper) {
        final var player = player(helper);

        try {
            execute(helper, player, DigestCommand.NAME + " list");
            helper.fail("Non-admin could use the command");
        } catch (CommandSyntaxException e) {
            // Expected
        }

        helper.succeed();
    }
}
