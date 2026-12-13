package dev.seeruk.bundle.leashables;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.decoration.LeashFenceKnotEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import static dev.seeruk.bundle.core.testing.TestPlayers.player;

public class LeashableVillagersGameTest {
    private static final BlockPos FENCE = new BlockPos(1, 1, 1);
    private static final BlockPos VILLAGER = new BlockPos(3, 1, 3);
    private static final BlockPos CORNER = new BlockPos(7, 1, 7);

    @GameTest
    public void usingALeadLeashesAVillagerInsteadOfTrading(GameTestHelper helper) {
        final var villager = farmer(helper);
        final var player = playerWithLeads(helper, villager);

        use(player, villager);

        helper.assertTrue(villager.getLeashHolder() == player, "The player should be leading the villager");
        helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "leads left");
        helper.assertFalse(player.containerMenu instanceof MerchantMenu, "The trading screen shouldn't open");
        helper.succeed();
    }

    @GameTest
    public void usingALeadLeashesABabyVillager(GameTestHelper helper) {
        final var villager = farmer(helper);
        villager.setBaby(true);
        final var player = playerWithLeads(helper, villager);

        use(player, villager);

        helper.assertTrue(villager.getLeashHolder() == player, "The player should be leading the villager");
        helper.succeed();
    }

    @GameTest
    public void usingALeashedVillagerAgainGivesTheLeadBack(GameTestHelper helper) {
        final var villager = farmer(helper);
        final var player = playerWithLeads(helper, villager);

        use(player, villager);
        use(player, villager);

        helper.assertFalse(villager.isLeashed(), "The villager should be let go");
        helper.assertItemEntityPresent(Items.LEAD);
        helper.succeed();
    }

    @GameTest
    public void villagersTiedToAFenceStillTrade(GameTestHelper helper) {
        final var villager = farmer(helper);
        final var player = playerWithLeads(helper, villager);
        tieToFence(helper, player, villager);

        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        use(player, villager);
        helper.assertTrue(player.containerMenu instanceof MerchantMenu, "The trading screen should open");
        helper.succeed();
    }

    @GameTest
    public void usingALeadOnAVillagerTiedToAFenceLeadsItAgain(GameTestHelper helper) {
        final var villager = farmer(helper);
        final var player = playerWithLeads(helper, villager);
        tieToFence(helper, player, villager);

        use(player, villager);

        helper.assertTrue(villager.getLeashHolder() == player, "The player should be leading the villager");
        helper.assertFalse(player.containerMenu instanceof MerchantMenu, "The trading screen shouldn't open");
        helper.succeed();
    }

    @GameTest(maxTicks = 400)
    public void leadsKeepVillagersFromWalkingElsewhere(GameTestHelper helper) {
        final var villager = villagerTiedToFence(helper, VILLAGER);
        final var knot = villager.getLeashHolder();

        // Villagers' brains pick where to walk without checking for a lead (e.g. to go to bed).
        // This does the same, by telling the villager to walk to the corner every tick.
        final var corner = new WalkTarget(helper.absolutePos(CORNER), 0.5F, 0);
        helper.onEachTick(() -> villager.getBrain().setMemory(MemoryModuleType.WALK_TARGET, corner));

        helper.runAfterDelay(150, () -> {
            helper.assertTrue(villager.getLeashHolder() == knot, "The villager should still be tied up");
            helper.assertTrue(villager.distanceTo(knot) < 4, "The villager should stay near the fence");

            // The villager gets to the corner once it's let go, so it was the lead that stopped it
            villager.removeLeash();
            helper.succeedWhen(() -> helper.assertEntityPresent(EntityTypes.VILLAGER, CORNER));
        });
    }

    @GameTest(maxTicks = 200)
    public void leashedVillagersWalkAtTheirUsualSpeed(GameTestHelper helper) {
        // 4 blocks from the fence, so the villager walks closer, but isn't pulled along by the lead
        final var villager = villagerTiedToFence(helper, new BlockPos(1, 1, 5));
        final var knot = villager.getLeashHolder();

        // Villagers usually walk at just under 0.14 blocks a tick
        helper.onEachTick(() -> helper.assertTrue(
            villager.getKnownSpeed().horizontalDistance() < 0.15,
            "The villager shouldn't walk faster than usual"
        ));
        // Mobs on leads stop walking once they're about 3 blocks away
        helper.succeedWhen(() -> helper.assertTrue(
            villager.distanceTo(knot) < 3.5,
            "The villager should walk towards the fence"
        ));
    }

    @GameTest
    public void wanderingTradersCannotBeLeashed(GameTestHelper helper) {
        final var trader = helper.spawnWithNoFreeWill(EntityTypes.WANDERING_TRADER, VILLAGER);
        final var player = playerWithLeads(helper, trader);

        use(player, trader);

        helper.assertFalse(trader.isLeashed(), "The wandering trader shouldn't be leashed");
        helper.assertValueEqual(player.getMainHandItem().getCount(), 2, "leads left");
        helper.succeed();
    }

    // A villager with something to trade, as ones without a job never open the trading screen
    private static Villager farmer(GameTestHelper helper) {
        final var villager = helper.spawnWithNoFreeWill(EntityTypes.VILLAGER, VILLAGER);
        villager.setVillagerData(villager.getVillagerData().withProfession(
            villager.registryAccess(),
            VillagerProfession.FARMER
        ));
        return villager;
    }

    // A villager on a stone floor, tied to a fence
    private static Villager villagerTiedToFence(GameTestHelper helper, BlockPos pos) {
        for (final var floor : BlockPos.betweenClosed(BlockPos.ZERO, CORNER.below())) {
            helper.setBlock(floor, Blocks.STONE);
        }

        final var villager = helper.spawn(EntityTypes.VILLAGER, pos);
        tieToFence(helper, playerWithLeads(helper, villager), villager);
        return villager;
    }

    // Ties the villager to a fence as a player would, with one of the leads they're holding
    private static void tieToFence(GameTestHelper helper, ServerPlayer player, Villager villager) {
        helper.setBlock(FENCE, Blocks.OAK_FENCE);

        use(player, villager);
        helper.useBlock(FENCE, player);

        helper.assertTrue(villager.getLeashHolder() instanceof LeashFenceKnotEntity, "The villager should be tied up");
    }

    // A player holding 2 leads, above the mob so that they don't push each other
    private static ServerPlayer playerWithLeads(GameTestHelper helper, Mob mob) {
        final var player = player(helper);
        player.setPos(mob.position().add(0, 3, 0));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.LEAD, 2));
        return player;
    }

    private static void use(ServerPlayer player, Mob mob) {
        player.interactOn(mob, InteractionHand.MAIN_HAND, Vec3.ZERO);
    }
}
