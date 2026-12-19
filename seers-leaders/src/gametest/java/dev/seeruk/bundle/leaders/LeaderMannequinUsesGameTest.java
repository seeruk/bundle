package dev.seeruk.bundle.leaders;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.seeruk.bundle.core.api.PlayerClientEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static dev.seeruk.bundle.core.testing.TestCommands.executeAsAdmin;
import static dev.seeruk.bundle.core.testing.TestPlayers.takeSystemMessages;
import static dev.seeruk.bundle.leaders.LeadersFixtures.mannequinsOnBlock;
import static dev.seeruk.bundle.leaders.LeadersFixtures.playerFacingBlock;

public class LeaderMannequinUsesGameTest {
    // A leader mannequin for the server config's default `miner` category, as using one runs the
    // server's own handler, with the server's config. Earlier messages are taken, e.g. other tests'
    // players joining.
    private static Mannequin placedMiner(GameTestHelper helper, ServerPlayer player) throws CommandSyntaxException {
        executeAsAdmin(helper, player, "leaders place miner");
        takeSystemMessages(player);
        return mannequinsOnBlock(helper).getFirst();
    }

    private static InteractionResult use(
        GameTestHelper helper,
        ServerPlayer player,
        Mannequin mannequin,
        InteractionHand hand
    ) {
        return UseEntityCallback.EVENT.invoker().interact(player, helper.getLevel(), hand, mannequin, null);
    }

    private static InteractionResult useItem(GameTestHelper helper, ServerPlayer player, InteractionHand hand) {
        return UseItemCallback.EVENT.invoker().interact(player, helper.getLevel(), hand);
    }

    @GameTest
    public void usingALeaderMannequinShowsItsBoardOnce(GameTestHelper helper) throws CommandSyntaxException {
        final var player = playerFacingBlock(helper);
        final var mannequin = placedMiner(helper, player);

        // A Vanilla client uses it with each hand in turn, so this checks only the main hand
        // shows the board
        final var mainHand = use(helper, player, mannequin, InteractionHand.MAIN_HAND);
        final var offHand = use(helper, player, mannequin, InteractionHand.OFF_HAND);

        helper.assertValueEqual(mainHand, InteractionResult.SUCCESS, "main hand result");
        helper.assertValueEqual(offHand, InteractionResult.SUCCESS, "off hand result");
        final var messages = takeSystemMessages(player);
        helper.assertValueEqual(messages.size(), 1, "messages");
        helper.assertTrue(messages.getFirst().contains("Miner"), "Should show the Miner board: " + messages);
        helper.succeed();
    }

    @GameTest
    public void holdingUseOnALeaderMannequinShowsItsBoardOnce(GameTestHelper helper) throws CommandSyntaxException {
        final var player = playerFacingBlock(helper);
        final var mannequin = placedMiner(helper, player);

        use(helper, player, mannequin, InteractionHand.MAIN_HAND);
        use(helper, player, mannequin, InteractionHand.MAIN_HAND);

        helper.assertValueEqual(takeSystemMessages(player).size(), 1, "messages");
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void usingALeaderMannequinAgainShowsItsBoardAgain(GameTestHelper helper) throws CommandSyntaxException {
        final var player = playerFacingBlock(helper);
        final var mannequin = placedMiner(helper, player);
        use(helper, player, mannequin, InteractionHand.MAIN_HAND);
        takeSystemMessages(player);

        final var again = LeaderMannequins.HELD_USE_TICKS * 2;
        helper.runAfterDelay(again, () -> use(helper, player, mannequin, InteractionHand.MAIN_HAND));
        // A message sent after the test's first tick only reaches the test player's connection on
        // the tick after. Other tests' players join and leave meanwhile, so only boards count.
        helper.runAfterDelay(again + 1, () -> {
            final var boards = takeSystemMessages(player).stream().filter(message -> message.contains("Miner"));
            helper.assertValueEqual(boards.count(), 1L, "boards");
            helper.succeed();
        });
    }

    @GameTest
    public void usingAnItemInTheSameClickIsRefused(GameTestHelper helper) throws CommandSyntaxException {
        final var player = playerFacingBlock(helper);
        final var mannequin = placedMiner(helper, player);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.ENDER_PEARL));
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.ENDER_PEARL));

        // A Vanilla client goes on to use the item in each hand after using the mannequin with it
        use(helper, player, mannequin, InteractionHand.MAIN_HAND);
        final var mainHand = useItem(helper, player, InteractionHand.MAIN_HAND);
        use(helper, player, mannequin, InteractionHand.OFF_HAND);
        final var offHand = useItem(helper, player, InteractionHand.OFF_HAND);

        helper.assertValueEqual(mainHand, InteractionResult.FAIL, "main hand item result");
        helper.assertValueEqual(offHand, InteractionResult.FAIL, "off hand item result");
        helper.succeed();
    }

    @GameTest
    public void usingAnItemInTheNextClickIsAllowed(GameTestHelper helper) throws CommandSyntaxException {
        final var player = playerFacingBlock(helper);
        final var mannequin = placedMiner(helper, player);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.ENDER_PEARL));
        use(helper, player, mannequin, InteractionHand.MAIN_HAND);

        PlayerClientEvents.TICK_ENDED.invoker().onTickEnded(player);

        helper.assertValueEqual(useItem(helper, player, InteractionHand.MAIN_HAND), InteractionResult.PASS, "result");
        helper.succeed();
    }
}
