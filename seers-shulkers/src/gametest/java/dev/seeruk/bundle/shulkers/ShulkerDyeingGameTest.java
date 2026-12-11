package dev.seeruk.bundle.shulkers;

import dev.seeruk.bundle.shulkers.mixin.LivingEntityAccessor;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSwingAnimationPacket;
import net.minecraft.network.protocol.game.ServerboundClientTickEndPacket;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static dev.seeruk.bundle.core.testing.TestPlayers.player;
import static dev.seeruk.bundle.core.testing.TestPlayers.takePackets;

public class ShulkerDyeingGameTest {
    // Players whose uses are refused, as a claims mod would. Concurrent, as tests run alongside
    // each other.
    private static final Set<UUID> REFUSED = ConcurrentHashMap.newKeySet();

    static {
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
            REFUSED.contains(player.getUUID()) ? InteractionResult.FAIL : InteractionResult.PASS);
    }

    @GameTest
    public void dyesAShulkerAndUsesUpADye(GameTestHelper helper) {
        final var player = player(helper);
        final var shulker = shulker(helper);
        hold(player, new ItemStack(Items.DYE.red(), 2), ItemStack.EMPTY);

        rightClick(player, shulker);

        assertColour(helper, shulker, DyeColor.RED);
        helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "dyes left");
        helper.succeed();
    }

    @GameTest
    public void showsThePlayerTheirArmSwinging(GameTestHelper helper) {
        final var player = player(helper);
        hold(player, new ItemStack(Items.DYE.red()), ItemStack.EMPTY);

        rightClick(player, shulker(helper));

        final var hands = takePackets(player, ClientboundSwingAnimationPacket.class).stream()
            .filter(swing -> swing.entityId() == player.getId())
            .map(ClientboundSwingAnimationPacket::hand)
            .toList();
        helper.assertValueEqual(hands, List.of(InteractionHand.MAIN_HAND), "swings");
        helper.succeed();
    }

    @GameTest
    public void doesNotUseUpADyeInCreativeMode(GameTestHelper helper) {
        final var player = player(helper);
        final var shulker = shulker(helper);
        player.setGameMode(GameType.CREATIVE);
        hold(player, new ItemStack(Items.DYE.red(), 2), ItemStack.EMPTY);

        rightClick(player, shulker);

        assertColour(helper, shulker, DyeColor.RED);
        helper.assertValueEqual(player.getMainHandItem().getCount(), 2, "dyes left");
        helper.succeed();
    }

    @GameTest
    public void doesNotUseUpADyeOfTheColourTheShulkerAlreadyIs(GameTestHelper helper) {
        final var player = player(helper);
        final var shulker = shulker(helper);
        shulker.setComponent(DataComponents.SHULKER_COLOR, DyeColor.RED);
        hold(player, new ItemStack(Items.DYE.red(), 2), ItemStack.EMPTY);

        rightClick(player, shulker);

        assertColour(helper, shulker, DyeColor.RED);
        helper.assertValueEqual(player.getMainHandItem().getCount(), 2, "dyes left");
        helper.succeed();
    }

    @GameTest
    public void doesNotDyeForSpectators(GameTestHelper helper) {
        final var player = player(helper);
        final var shulker = shulker(helper);
        player.setGameMode(GameType.SPECTATOR);
        hold(player, new ItemStack(Items.DYE.red()), ItemStack.EMPTY);

        rightClick(player, shulker);

        helper.assertValueEqual(shulker.getVariant(), Optional.empty(), "colour");
        helper.succeed();
    }

    @GameTest
    public void doesNotDyeADeadShulker(GameTestHelper helper) {
        final var player = player(helper);
        final var shulker = shulker(helper);
        shulker.setHealth(0);
        hold(player, new ItemStack(Items.DYE.red()), ItemStack.EMPTY);

        rightClick(player, shulker);

        helper.assertValueEqual(shulker.getVariant(), Optional.empty(), "colour");
        helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "dyes left");
        helper.succeed();
    }

    @GameTest
    public void doesNotDyeWhenAnotherModRefusesTheUse(GameTestHelper helper) {
        final var player = player(helper);
        final var shulker = shulker(helper);
        REFUSED.add(player.getUUID());
        hold(player, new ItemStack(Items.DYE.red()), ItemStack.EMPTY);

        rightClick(player, shulker);

        helper.assertValueEqual(shulker.getVariant(), Optional.empty(), "colour");
        helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "dyes left");
        helper.succeed();
    }

    @GameTest
    public void countsTowardsAdvancementsForUsingTheLastDye(GameTestHelper helper) {
        final var player = player(helper);
        final var shulker = shulker(helper);
        final var advancement = helper.getLevel().getServer().getAdvancements()
            .get(Identifier.fromNamespaceAndPath("seers-shulkers-gametest", "use_red_dye_on_shulker"));
        hold(player, new ItemStack(Items.DYE.red()), ItemStack.EMPTY);

        rightClick(player, shulker);

        helper.assertTrue(player.getMainHandItem().isEmpty(), "The last dye should be used up");
        helper.assertTrue(player.getAdvancements().getOrStartProgress(advancement).isDone(), "It should be done");
        helper.succeed();
    }

    @GameTest
    public void leavesNameTagsToVanilla(GameTestHelper helper) {
        final var player = player(helper);
        final var shulker = shulker(helper);
        hold(player, nameTag(), ItemStack.EMPTY);

        rightClick(player, shulker);

        helper.assertTrue(shulker.hasCustomName(), "A name tag should still name the shulker");
        helper.assertValueEqual(shulker.getVariant(), Optional.empty(), "colour");
        helper.succeed();
    }

    @GameTest
    public void doesNotTakeUsesOfOtherItems(GameTestHelper helper) {
        final var player = player(helper);
        final var shulker = shulker(helper);
        hold(player, new ItemStack(Items.STICK), ItemStack.EMPTY);

        final var result = player.interactOn(shulker, InteractionHand.MAIN_HAND, Vec3.ZERO);

        helper.assertValueEqual(result, InteractionResult.PASS, "interaction result");
        helper.assertValueEqual(shulker.getVariant(), Optional.empty(), "colour");
        helper.succeed();
    }

    @GameTest
    public void dyesWithTheOffHandWhenTheMainHandHasNoDye(GameTestHelper helper) {
        final var player = player(helper);
        final var shulker = shulker(helper);
        hold(player, new ItemStack(Items.STICK), new ItemStack(Items.DYE.blue(), 2));

        rightClick(player, shulker);

        assertColour(helper, shulker, DyeColor.BLUE);
        helper.assertValueEqual(player.getOffhandItem().getCount(), 1, "off-hand dyes left");
        helper.succeed();
    }

    @GameTest
    public void dyesWithTheOffHandOnceTheMainHandsDyesHaveRunOut(GameTestHelper helper) {
        final var player = player(helper);
        final var shulker = shulker(helper);
        hold(player, new ItemStack(Items.DYE.red()), new ItemStack(Items.DYE.blue()));

        rightClick(player, shulker);
        assertColour(helper, shulker, DyeColor.RED);

        rightClick(player, shulker);
        assertColour(helper, shulker, DyeColor.BLUE);
        helper.succeed();
    }

    @GameTest
    public void doesNotUseTheOffHandsDyeWhenTheMainHandsIsTheShulkersColour(GameTestHelper helper) {
        final var player = player(helper);
        final var shulker = shulker(helper);
        shulker.setComponent(DataComponents.SHULKER_COLOR, DyeColor.RED);
        hold(player, new ItemStack(Items.DYE.red()), new ItemStack(Items.DYE.blue()));

        rightClick(player, shulker);

        assertColour(helper, shulker, DyeColor.RED);
        helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "main hand dyes left");
        helper.assertValueEqual(player.getOffhandItem().getCount(), 1, "off-hand dyes left");
        helper.succeed();
    }

    @GameTest
    public void doesNotUseAnOffHandNameTagWhenTheMainHandHasADye(GameTestHelper helper) {
        final var player = player(helper);
        final var shulker = shulker(helper);
        hold(player, new ItemStack(Items.DYE.red()), nameTag());

        rightClick(player, shulker);

        assertColour(helper, shulker, DyeColor.RED);
        helper.assertFalse(shulker.hasCustomName(), "The off hand's name tag shouldn't be used");
        helper.assertValueEqual(player.getOffhandItem().getCount(), 1, "name tags left");
        helper.succeed();
    }

    @GameTest
    public void doesNotThrowAnOffHandEnderPearlWhenTheMainHandHasADye(GameTestHelper helper) {
        final var player = player(helper);
        final var shulker = shulker(helper);
        hold(player, new ItemStack(Items.DYE.red()), new ItemStack(Items.ENDER_PEARL, 2));
        takePackets(player, ClientboundContainerSetContentPacket.class);

        rightClick(player, shulker);

        assertColour(helper, shulker, DyeColor.RED);
        helper.assertValueEqual(player.getOffhandItem().getCount(), 2, "ender pearls left");
        final var shown = takePackets(player, ClientboundContainerSetContentPacket.class).stream()
            .filter(packet -> packet.containerId() == InventoryMenu.CONTAINER_ID)
            .map(packet -> packet.items().get(InventoryMenu.SHIELD_SLOT).getCount())
            .toList();
        helper.assertValueEqual(shown, List.of(2), "ender pearls shown to the player");
        helper.succeed();
    }

    @GameTest
    public void lowersAnOffHandShieldTheClientRaised(GameTestHelper helper) {
        final var player = player(helper);
        hold(player, new ItemStack(Items.DYE.red()), new ItemStack(Items.SHIELD));
        takePackets(player, ClientboundSetEntityDataPacket.class);

        rightClick(player, shulker(helper));

        helper.assertFalse(player.isUsingItem(), "The shield shouldn't be raised");
        // Clients lower it when they're sent flags that say nothing's being used
        final var flags = SynchedEntityData.DataValue.create(LivingEntityAccessor.getLivingEntityFlags(), (byte) 0);
        helper.succeedWhen(() -> helper.assertTrue(
            takePackets(player, ClientboundSetEntityDataPacket.class).stream()
                .anyMatch(packet -> packet.id() == player.getId() && packet.packedItems().contains(flags)),
            "The client should be told that nothing's being used"
        ));
    }

    @GameTest
    public void throwsAnOffHandSnowballOnTheNextClick(GameTestHelper helper) {
        final var player = player(helper);
        hold(player, new ItemStack(Items.DYE.red()), new ItemStack(Items.SNOWBALL, 2));

        rightClick(player, shulker(helper));
        helper.assertValueEqual(player.getOffhandItem().getCount(), 2, "snowballs left after dyeing");

        useItem(player, InteractionHand.OFF_HAND);
        helper.assertValueEqual(player.getOffhandItem().getCount(), 1, "snowballs left");
        helper.succeed();
    }

    @GameTest
    public void throwsAnOffHandSnowballWhenTheDyeIsRefused(GameTestHelper helper) {
        final var player = player(helper);
        REFUSED.add(player.getUUID());
        hold(player, new ItemStack(Items.DYE.red()), new ItemStack(Items.SNOWBALL, 2));

        rightClick(player, shulker(helper));

        helper.assertValueEqual(player.getOffhandItem().getCount(), 1, "snowballs left");
        helper.succeed();
    }

    @GameTest(maxTicks = 80)
    public void usesTheOffHandAgainIfTheClientNeverEndsItsTick(GameTestHelper helper) {
        final var player = player(helper);
        hold(player, new ItemStack(Items.DYE.red()), new ItemStack(Items.SNOWBALL, 2));

        useHands(player, shulker(helper));
        helper.assertValueEqual(player.getOffhandItem().getCount(), 2, "snowballs left after dyeing");

        helper.runAfterDelay(50, () -> {
            useItem(player, InteractionHand.OFF_HAND);
            helper.assertValueEqual(player.getOffhandItem().getCount(), 1, "snowballs left");
            helper.succeed();
        });
    }

    private static Shulker shulker(GameTestHelper helper) {
        return helper.spawn(EntityTypes.SHULKER, new BlockPos(1, 1, 1));
    }

    private static ItemStack nameTag() {
        final var nameTag = new ItemStack(Items.NAME_TAG);
        nameTag.set(DataComponents.CUSTOM_NAME, Component.literal("Shelly"));
        return nameTag;
    }

    private static void hold(ServerPlayer player, ItemStack mainHand, ItemStack offHand) {
        player.setItemInHand(InteractionHand.MAIN_HAND, mainHand);
        player.setItemInHand(InteractionHand.OFF_HAND, offHand);
    }

    // Sends what a Vanilla client does for a click, up to the end of its tick
    private static void rightClick(ServerPlayer player, Shulker shulker) {
        useHands(player, shulker);
        player.connection.handleClientTickEnd(ServerboundClientTickEndPacket.INSTANCE);
    }

    // Uses each hand, on the shulker and then by itself, as Vanilla clients don't know that the
    // main hand's dye did anything
    private static void useHands(ServerPlayer player, Shulker shulker) {
        player.setPos(shulker.position());
        for (final var hand : InteractionHand.values()) {
            player.connection.handleInteract(new ServerboundInteractPacket(shulker.getId(), hand, Vec3.ZERO, false));
            useItem(player, hand);
        }
    }

    private static void useItem(ServerPlayer player, InteractionHand hand) {
        player.connection.handleUseItem(new ServerboundUseItemPacket(hand, 0, player.getYRot(), player.getXRot()));
    }

    private static void assertColour(GameTestHelper helper, Shulker shulker, DyeColor colour) {
        helper.assertValueEqual(shulker.getVariant(), Optional.of(colour), "colour");
    }
}
