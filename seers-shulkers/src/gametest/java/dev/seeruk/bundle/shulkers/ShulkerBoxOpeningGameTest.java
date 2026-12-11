package dev.seeruk.bundle.shulkers;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMaps;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.advancements.predicates.ItemPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.HashedStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.network.protocol.game.ClientboundSetCursorItemPacket;
import net.minecraft.network.protocol.game.ClientboundSetPlayerInventoryPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.stats.Stats;
import net.minecraft.world.LockCode;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.SeededContainerLoot;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import static dev.seeruk.bundle.core.testing.TestPlayers.player;
import static dev.seeruk.bundle.core.testing.TestPlayers.takePackets;

public class ShulkerBoxOpeningGameTest {
    // Slots in the player's inventory. The box is selected, so it's in their main hand.
    private static final int BOX = 0;
    private static final int OTHER = 1;

    private static final int LEFT = AbstractContainerMenu.CONTAINER_CLICK_PRIMARY;
    private static final int RIGHT = AbstractContainerMenu.CONTAINER_CLICK_SECONDARY;
    private static final int OUTSIDE = AbstractContainerMenu.SLOT_CLICKED_OUTSIDE;

    @GameTest
    public void opensABoxWithItemsInTheirOwnSlots(GameTestHelper helper) {
        final var player = playerWithBox(helper, ItemStack.EMPTY, diamonds(5));
        takePackets(player, ClientboundOpenScreenPacket.class);

        clickInventory(player, BOX, RIGHT, ContainerInput.PICKUP);

        assertOpen(helper, player);
        helper.assertTrue(player.containerMenu.getSlot(0).getItem().isEmpty(), "The first slot should be empty");
        helper.assertValueEqual(player.containerMenu.getSlot(1).getItem().getCount(), 5, "diamonds shown");
        final var screens = takePackets(player, ClientboundOpenScreenPacket.class).stream()
            .map(ClientboundOpenScreenPacket::getType)
            .toList();
        helper.assertValueEqual(screens, List.of(MenuType.SHULKER_BOX), "screens opened");
        helper.succeed();
    }

    @GameTest
    public void titlesADyedBoxLikeAPlacedOne(GameTestHelper helper) {
        final var player = playerWithBox(helper);
        player.getInventory().setItem(BOX, new ItemStack(Items.DYED_SHULKER_BOX.red()));
        takePackets(player, ClientboundOpenScreenPacket.class);

        clickInventory(player, BOX, RIGHT, ContainerInput.PICKUP);

        final var screens = takePackets(player, ClientboundOpenScreenPacket.class);
        helper.assertValueEqual(
            screens.getFirst().getTitle(),
            Component.translatable("container.shulkerBox"),
            "title"
        );
        helper.succeed();
    }

    @GameTest
    public void titlesABoxWithItsCustomName(GameTestHelper helper) {
        final var player = playerWithBox(helper);
        item(player, BOX).set(DataComponents.CUSTOM_NAME, Component.literal("Tools"));
        takePackets(player, ClientboundOpenScreenPacket.class);

        clickInventory(player, BOX, RIGHT, ContainerInput.PICKUP);

        final var screens = takePackets(player, ClientboundOpenScreenPacket.class);
        helper.assertValueEqual(screens.getFirst().getTitle(), Component.literal("Tools"), "title");
        helper.succeed();
    }

    @GameTest
    public void opensABoxInTheOffHand(GameTestHelper helper) {
        final var player = playerWithBox(helper);
        player.getInventory().setItem(Inventory.SLOT_OFFHAND, box(diamonds(5)));

        clickInventory(player, Inventory.SLOT_OFFHAND, RIGHT, ContainerInput.PICKUP);

        assertOpen(helper, player);
        helper.assertValueEqual(player.containerMenu.getSlot(0).getItem().getCount(), 5, "diamonds shown");
        helper.succeed();
    }

    @GameTest
    public void countsTowardsShulkerBoxesOpened(GameTestHelper helper) {
        final var player = playerWithBox(helper);

        clickInventory(player, BOX, RIGHT, ContainerInput.PICKUP);

        final var opened = player.getStats().getValue(Stats.CUSTOM.get(Stats.OPEN_SHULKER_BOX));
        helper.assertValueEqual(opened, 1, "shulker boxes opened");
        helper.succeed();
    }

    @GameTest
    public void playsTheBoxsSounds(GameTestHelper helper) {
        final var player = playerWithBox(helper);
        takePackets(player, ClientboundSoundPacket.class);

        clickInventory(player, BOX, RIGHT, ContainerInput.PICKUP);
        assertSounds(helper, player, SoundEvents.SHULKER_BOX_OPEN);

        close(player, player.containerMenu.containerId);
        assertSounds(helper, player, SoundEvents.SHULKER_BOX_CLOSE);
        helper.succeed();
    }

    @GameTest
    public void showsTheBoxBackInItsSlotWhenItOpens(GameTestHelper helper) {
        final var player = playerWithBox(helper);
        takePackets(player, ClientboundContainerSetContentPacket.class);

        clickInventory(player, BOX, RIGHT, ContainerInput.PICKUP);

        final var shown = takePackets(player, ClientboundContainerSetContentPacket.class).getFirst();
        helper.assertValueEqual(shown.containerId(), InventoryMenu.CONTAINER_ID, "first menu updated");
        helper.assertTrue(
            shown.items().get(InventoryMenu.USE_ROW_SLOT_START + BOX).is(Items.SHULKER_BOX),
            "The box should be shown in its slot"
        );
        helper.assertTrue(shown.carriedItem().isEmpty(), "The cursor should be shown as empty");
        helper.succeed();
    }

    @GameTest
    public void opensWithoutClosingTheClientsScreenFirst(GameTestHelper helper) {
        final var player = playerWithBox(helper);
        player.getInventory().setItem(OTHER, box());
        takePackets(player, ClientboundContainerClosePacket.class);

        clickInventory(player, BOX, RIGHT, ContainerInput.PICKUP);
        assertOpen(helper, player, BOX);
        clickInventory(player, OTHER, RIGHT, ContainerInput.PICKUP);
        assertOpen(helper, player, OTHER);

        final var closes = takePackets(player, ClientboundContainerClosePacket.class);
        helper.assertValueEqual(closes.size(), 0, "closes, which would move the mouse");
        helper.succeed();
    }

    @GameTest
    public void returnsItemsFromTheCraftingGrid(GameTestHelper helper) {
        final var player = playerWithBox(helper);
        player.inventoryMenu.getSlot(InventoryMenu.CRAFT_SLOT_START).set(diamonds(5));

        clickInventory(player, BOX, RIGHT, ContainerInput.PICKUP);

        assertOpen(helper, player);
        helper.assertValueEqual(diamondsIn(player), 5, "diamonds in the inventory");
        helper.succeed();
    }

    @GameTest
    public void leavesShiftRightClicksToVanilla(GameTestHelper helper) {
        final var player = playerWithBox(helper, diamonds(5));

        clickInventory(player, BOX, RIGHT, ContainerInput.QUICK_MOVE);

        assertNotOpen(helper, player);
        helper.assertTrue(item(player, BOX).isEmpty(), "The box should be moved out of the hotbar");
        assertDiamonds(helper, player, 5);
        helper.succeed();
    }

    @GameTest
    public void leavesLeftClicksToVanilla(GameTestHelper helper) {
        final var player = playerWithBox(helper, diamonds(5));

        clickInventory(player, BOX, LEFT, ContainerInput.PICKUP);

        assertPickedUp(helper, player);
        helper.succeed();
    }

    @GameTest
    public void leavesOtherItemsToVanilla(GameTestHelper helper) {
        final var player = playerWithBox(helper);
        player.getInventory().setItem(OTHER, diamonds(5));

        clickInventory(player, OTHER, RIGHT, ContainerInput.PICKUP);

        assertNotOpen(helper, player);
        helper.assertValueEqual(player.containerMenu.getCarried().getCount(), 3, "diamonds picked up");
        helper.succeed();
    }

    @GameTest
    public void doesNotOpenWithSomethingOnTheCursor(GameTestHelper helper) {
        final var player = playerWithBox(helper);
        player.containerMenu.setCarried(diamonds(5));

        clickInventory(player, BOX, RIGHT, ContainerInput.PICKUP);

        assertNotOpen(helper, player);
        assertDiamonds(helper, player, 5);
        helper.succeed();
    }

    @GameTest
    public void doesNotOpenABoxInTheCraftingGrid(GameTestHelper helper) {
        final var player = playerWithBox(helper);
        player.inventoryMenu.getSlot(InventoryMenu.CRAFT_SLOT_START).set(box(diamonds(5)));

        click(player, InventoryMenu.CRAFT_SLOT_START, RIGHT, ContainerInput.PICKUP);

        assertPickedUp(helper, player);
        helper.assertValueEqual(diamondsIn(player.containerMenu.getCarried()), 5, "diamonds in the box picked up");
        helper.succeed();
    }

    @GameTest
    public void doesNotOpenFromAChestsScreen(GameTestHelper helper) {
        final var player = playerWithBox(helper);
        player.openMenu(new SimpleMenuProvider(
            (id, inventory, owner) -> ChestMenu.threeRows(id, inventory),
            Component.literal("Chest")
        ));

        clickInventory(player, BOX, RIGHT, ContainerInput.PICKUP);

        assertPickedUp(helper, player);
        helper.assertTrue(player.containerMenu instanceof ChestMenu, "The chest should still be open");
        helper.succeed();
    }

    @GameTest
    public void doesNotOpenForSpectators(GameTestHelper helper) {
        final var player = playerWithBox(helper);
        player.setGameMode(GameType.SPECTATOR);

        clickInventory(player, BOX, RIGHT, ContainerInput.PICKUP);

        assertNotOpen(helper, player);
        helper.succeed();
    }

    @GameTest
    public void doesNotOpenAStackOfBoxes(GameTestHelper helper) {
        final var player = playerWithBox(helper);
        item(player, BOX).setCount(2);

        clickInventory(player, BOX, RIGHT, ContainerInput.PICKUP);

        assertPickedUp(helper, player);
        helper.succeed();
    }

    @GameTest
    public void doesNotOpenALockedBox(GameTestHelper helper) {
        final var player = playerWithBox(helper);
        item(player, BOX).set(DataComponents.LOCK, new LockCode(ItemPredicate.Builder.item().build()));

        clickInventory(player, BOX, RIGHT, ContainerInput.PICKUP);

        assertPickedUp(helper, player);
        helper.succeed();
    }

    @GameTest
    public void doesNotOpenABoxWithLootThatHasNotBeenRolled(GameTestHelper helper) {
        final var player = playerWithBox(helper);
        item(player, BOX).set(
            DataComponents.CONTAINER_LOOT,
            new SeededContainerLoot(BuiltInLootTables.SIMPLE_DUNGEON, 0)
        );

        clickInventory(player, BOX, RIGHT, ContainerInput.PICKUP);

        assertPickedUp(helper, player);
        helper.succeed();
    }

    @GameTest
    public void savesWhatIsPutInStraightAway(GameTestHelper helper) {
        final var player = playerWithOpenBox(helper);
        player.getInventory().setItem(OTHER, diamonds(5));

        clickInventory(player, OTHER, LEFT, ContainerInput.PICKUP);
        click(player, 3, LEFT, ContainerInput.PICKUP);

        final var saved = contents(item(player, BOX)).itemCopies().map(ItemStack::getCount).toList();
        helper.assertValueEqual(saved, List.of(0, 0, 0, 5), "items in each of the box's slots");
        assertDiamonds(helper, player, 5);
        helper.succeed();
    }

    @GameTest
    public void savesWhatIsTakenOutStraightAway(GameTestHelper helper) {
        final var player = playerWithOpenBox(helper, diamonds(5));

        click(player, 0, RIGHT, ContainerInput.PICKUP);

        assertInBox(helper, player, 2);
        assertDiamonds(helper, player, 5);
        helper.succeed();
    }

    @GameTest
    public void savesShiftClicksStraightAway(GameTestHelper helper) {
        final var player = playerWithOpenBox(helper);
        player.getInventory().setItem(OTHER, diamonds(5));

        clickInventory(player, OTHER, LEFT, ContainerInput.QUICK_MOVE);
        assertInBox(helper, player, 5);
        assertDiamonds(helper, player, 5);

        click(player, 0, LEFT, ContainerInput.QUICK_MOVE);
        assertInBox(helper, player, 0);
        assertDiamonds(helper, player, 5);
        helper.succeed();
    }

    @GameTest
    public void savesDragsStraightAway(GameTestHelper helper) {
        final var player = playerWithOpenBox(helper);
        player.containerMenu.setCarried(diamonds(6));

        final var type = AbstractContainerMenu.QUICKCRAFT_TYPE_GREEDY;
        drag(player, OUTSIDE, AbstractContainerMenu.QUICKCRAFT_HEADER_START, type);
        drag(player, 0, AbstractContainerMenu.QUICKCRAFT_HEADER_CONTINUE, type);
        drag(player, 1, AbstractContainerMenu.QUICKCRAFT_HEADER_CONTINUE, type);
        drag(player, OUTSIDE, AbstractContainerMenu.QUICKCRAFT_HEADER_END, type);

        assertInBox(helper, player, 2);
        assertDiamonds(helper, player, 6);
        helper.succeed();
    }

    @GameTest
    public void savesNumberKeySwapsStraightAway(GameTestHelper helper) {
        final var player = playerWithOpenBox(helper);
        player.getInventory().setItem(OTHER, diamonds(5));

        click(player, 0, OTHER, ContainerInput.SWAP);

        assertInBox(helper, player, 5);
        assertDiamonds(helper, player, 5);
        helper.succeed();
    }

    @GameTest
    public void savesWhatIsPutInABundleInTheBox(GameTestHelper helper) {
        final var player = playerWithOpenBox(helper, new ItemStack(Items.BUNDLE));
        player.containerMenu.setCarried(diamonds(5));

        click(player, 0, LEFT, ContainerInput.PICKUP);

        final var bundle = contents(item(player, BOX)).copyOne();
        final var bundled = bundle.get(DataComponents.BUNDLE_CONTENTS).itemCopies().mapToInt(ItemStack::getCount).sum();
        helper.assertValueEqual(bundled, 5, "diamonds in the bundle");
        helper.assertTrue(player.containerMenu.getCarried().isEmpty(), "The cursor should be empty");
        helper.succeed();
    }

    // Vanilla resends the whole screen for clicks sent with an old state ID
    @GameTest
    public void showsNewContentsWithoutChangingTheScreensState(GameTestHelper helper) {
        final var player = playerWithBox(helper);
        player.getInventory().setItem(OTHER, diamonds(5));
        clickInventory(player, BOX, RIGHT, ContainerInput.PICKUP);
        final var menu = player.containerMenu;
        final var stateId = menu.getStateId();
        takePackets(player, ClientboundSetPlayerInventoryPacket.class);

        // What a client sends when it's shown the diamonds moving
        final var slot = menu.findSlot(player.getInventory(), OTHER).orElseThrow();
        final var changed = new Int2ObjectOpenHashMap<HashedStack>();
        changed.put(slot, HashedStack.EMPTY);
        changed.put(0, hash(diamonds(5)));
        send(player, slot, LEFT, ContainerInput.QUICK_MOVE, changed, HashedStack.EMPTY);

        assertInBox(helper, player, 5);
        helper.assertValueEqual(menu.getStateId(), stateId, "state ID");
        final var shown = takePackets(player, ClientboundSetPlayerInventoryPacket.class).stream()
            .filter(packet -> packet.slot() == BOX)
            .map(packet -> diamondsIn(packet.contents()))
            .toList();
        helper.assertValueEqual(shown, List.of(5), "diamonds shown in the box");
        helper.succeed();
    }

    @GameTest
    public void leavesAnEmptiedBoxLikeANewOne(GameTestHelper helper) {
        final var player = playerWithOpenBox(helper, diamonds(5));

        click(player, 0, LEFT, ContainerInput.QUICK_MOVE);

        helper.assertTrue(
            ItemStack.isSameItemSameComponents(item(player, BOX), new ItemStack(Items.SHULKER_BOX)),
            "An emptied box should be the same as a new one"
        );
        helper.succeed();
    }

    @GameTest
    public void doesNotPutABoxInABox(GameTestHelper helper) {
        final var player = playerWithOpenBox(helper);
        player.getInventory().setItem(OTHER, box(diamonds(5)));

        // Checked after each one, as the next could take the box back out
        clickInventory(player, OTHER, LEFT, ContainerInput.QUICK_MOVE);
        assertBoxIsEmpty(helper, player);
        click(player, 0, OTHER, ContainerInput.SWAP);
        assertBoxIsEmpty(helper, player);
        clickInventory(player, OTHER, LEFT, ContainerInput.PICKUP);
        click(player, 0, LEFT, ContainerInput.PICKUP);
        assertBoxIsEmpty(helper, player);

        assertDiamonds(helper, player, 5);
        helper.succeed();
    }

    @GameTest
    public void switchesToAnotherBox(GameTestHelper helper) {
        final var player = playerWithOpenBox(helper, diamonds(5));
        player.getInventory().setItem(OTHER, box(diamonds(7)));

        click(player, 0, LEFT, ContainerInput.QUICK_MOVE);
        clickInventory(player, OTHER, RIGHT, ContainerInput.PICKUP);

        assertOpen(helper, player, OTHER);
        helper.assertValueEqual(player.containerMenu.getSlot(0).getItem().getCount(), 7, "diamonds shown");
        assertInBox(helper, player, 0);
        assertDiamonds(helper, player, 12);
        helper.succeed();
    }

    @GameTest
    public void closesTheClientsScreenIfItClosedTheInventoryFirst(GameTestHelper helper) {
        final var player = playerWithOpenBox(helper, diamonds(5));
        takePackets(player, ClientboundContainerClosePacket.class);

        // Sent before the client knew that the box had opened
        close(player, InventoryMenu.CONTAINER_ID);

        assertNotOpen(helper, player);
        final var closes = takePackets(player, ClientboundContainerClosePacket.class);
        helper.assertValueEqual(closes.size(), 1, "closes sent to the client");
        assertInBox(helper, player, 5);
        helper.succeed();
    }

    @GameTest
    public void closesWhenTheClientDoes(GameTestHelper helper) {
        final var player = playerWithOpenBox(helper, diamonds(5));
        takePackets(player, ClientboundContainerClosePacket.class);

        close(player, player.containerMenu.containerId);

        assertNotOpen(helper, player);
        final var closes = takePackets(player, ClientboundContainerClosePacket.class);
        helper.assertValueEqual(closes.size(), 0, "closes sent to the client");
        assertInBox(helper, player, 5);
        helper.succeed();
    }

    @GameTest
    public void closesTheClientsScreenIfItClosedTheLastBoxFirst(GameTestHelper helper) {
        final var player = playerWithOpenBox(helper);
        final var lastBox = player.containerMenu.containerId;
        player.getInventory().setItem(OTHER, box());
        clickInventory(player, OTHER, RIGHT, ContainerInput.PICKUP);
        takePackets(player, ClientboundContainerClosePacket.class);

        // Sent before the client knew that the other box had opened
        close(player, lastBox);

        assertNotOpen(helper, player);
        final var closes = takePackets(player, ClientboundContainerClosePacket.class);
        helper.assertValueEqual(closes.size(), 1, "closes sent to the client");
        helper.succeed();
    }

    @GameTest
    public void doesNotMoveTheOpenBox(GameTestHelper helper) {
        final var player = playerWithOpenBox(helper, diamonds(5));

        assertDoesNotMoveBox(helper, player, BOX, LEFT, ContainerInput.PICKUP);
        assertDoesNotMoveBox(helper, player, BOX, RIGHT, ContainerInput.PICKUP);
        assertDoesNotMoveBox(helper, player, BOX, LEFT, ContainerInput.QUICK_MOVE);
        assertDoesNotMoveBox(helper, player, BOX, LEFT, ContainerInput.THROW);
        assertDoesNotMoveBox(helper, player, BOX, OTHER, ContainerInput.SWAP);
        assertDoesNotMoveBox(helper, player, BOX, Inventory.SLOT_OFFHAND, ContainerInput.SWAP);
        // Over an empty slot, where Vanilla doesn't check whether the box can be taken from its own
        assertDoesNotMoveBox(helper, player, OTHER, BOX, ContainerInput.SWAP);

        assertDiamonds(helper, player, 5);
        helper.succeed();
    }

    @GameTest
    public void doesNotPickUpTheOpenBoxWithADoubleClickIfBoxesStack(GameTestHelper helper) {
        final var player = playerWithBox(helper);
        final var box = item(player, BOX);
        box.set(DataComponents.MAX_STACK_SIZE, 64);
        player.getInventory().setItem(OTHER, box.copy());
        clickInventory(player, BOX, RIGHT, ContainerInput.PICKUP);

        clickInventory(player, OTHER, LEFT, ContainerInput.PICKUP);
        clickInventory(player, OTHER, LEFT, ContainerInput.PICKUP_ALL);

        helper.assertTrue(item(player, BOX) == box, "The box should still be in its slot");
        helper.assertValueEqual(box.getCount(), 1, "boxes in the slot");
        helper.assertValueEqual(player.containerMenu.getCarried().getCount(), 1, "boxes on the cursor");
        helper.succeed();
    }

    @GameTest
    public void doesNotMoveAnOpenBoxInTheOffHand(GameTestHelper helper) {
        final var player = playerWithBox(helper);
        final var box = box(diamonds(5));
        player.getInventory().setItem(Inventory.SLOT_OFFHAND, box);
        clickInventory(player, Inventory.SLOT_OFFHAND, RIGHT, ContainerInput.PICKUP);
        takePackets(player, ClientboundSetPlayerInventoryPacket.class);

        clickInventory(player, OTHER, Inventory.SLOT_OFFHAND, ContainerInput.SWAP);

        helper.assertTrue(item(player, Inventory.SLOT_OFFHAND) == box, "The box should still be in the off hand");
        assertOffHandShown(helper, player, Items.SHULKER_BOX);
        assertDiamonds(helper, player, 5);
        helper.succeed();
    }

    @GameTest
    public void showsTheOpenBoxBackInItsSlotAfterItIsClicked(GameTestHelper helper) {
        final var player = playerWithOpenBox(helper);
        final var menu = player.containerMenu;
        final var slot = menu.findSlot(player.getInventory(), BOX).orElseThrow();
        takePackets(player, Packet.class);

        // What a client sends when it's shown the box being picked up
        final var changed = Int2ObjectMaps.singleton(slot, HashedStack.EMPTY);
        send(player, slot, LEFT, ContainerInput.PICKUP, changed, hash(item(player, BOX)));

        final var sent = takePackets(player, Packet.class);
        helper.assertTrue(
            sent.stream().anyMatch(packet -> packet instanceof ClientboundContainerSetSlotPacket shown
                && shown.getContainerId() == menu.containerId
                && shown.getSlot() == slot
                && shown.getItem().is(Items.SHULKER_BOX)),
            "The box should be shown in its slot"
        );
        helper.assertTrue(
            sent.stream().anyMatch(packet -> packet instanceof ClientboundSetCursorItemPacket shown
                && shown.contents().isEmpty()),
            "The cursor should be shown as empty"
        );
        helper.succeed();
    }

    @GameTest
    public void showsTheOffHandAsItWasAfterSwappingItWithTheOpenBox(GameTestHelper helper) {
        final var player = playerWithOpenBox(helper);
        player.getInventory().setItem(Inventory.SLOT_OFFHAND, new ItemStack(Items.SHIELD));
        takePackets(player, ClientboundSetPlayerInventoryPacket.class);

        clickInventory(player, BOX, Inventory.SLOT_OFFHAND, ContainerInput.SWAP);

        assertOffHandShown(helper, player, Items.SHIELD);
        helper.succeed();
    }

    @GameTest
    public void doesNotDuplicateItemsWhenTheBoxIsDropped(GameTestHelper helper) {
        final var player = playerWithOpenBox(helper, diamonds(5));

        act(player, Action.DROP_ITEM);
        click(player, 0, LEFT, ContainerInput.QUICK_MOVE);

        assertDiamonds(helper, player, 5);
        succeedOnceClosed(helper, player);
    }

    // An empty box's contents don't change when it's dropped, so the drop is noticed by its count
    @GameTest
    public void doesNotLoseItemsWhenAnEmptyBoxIsDropped(GameTestHelper helper) {
        final var player = playerWithOpenBox(helper);
        player.getInventory().setItem(OTHER, diamonds(5));

        act(player, Action.DROP_ITEM);
        clickInventory(player, OTHER, LEFT, ContainerInput.QUICK_MOVE);

        assertDiamonds(helper, player, 5);
        succeedOnceClosed(helper, player);
    }

    @GameTest
    public void doesNotDuplicateItemsWhenHandsAreSwapped(GameTestHelper helper) {
        final var player = playerWithOpenBox(helper, diamonds(5));

        act(player, Action.SWAP_ITEM_WITH_OFFHAND);
        click(player, 0, LEFT, ContainerInput.QUICK_MOVE);

        assertDiamonds(helper, player, 5);
        succeedOnceClosed(helper, player);
    }

    @GameTest
    public void doesNotKeepItemsWhenTheBoxIsCleared(GameTestHelper helper) {
        final var player = playerWithOpenBox(helper, diamonds(5));

        player.getInventory().clearContent();
        click(player, 0, LEFT, ContainerInput.QUICK_MOVE);

        assertDiamonds(helper, player, 0);
        succeedOnceClosed(helper, player);
    }

    @GameTest
    public void doesNotDuplicateItemsWhenTheBoxIsReplacedByACopy(GameTestHelper helper) {
        final var player = playerWithOpenBox(helper, diamonds(5));
        final var copy = item(player, BOX).copy();

        player.getInventory().setItem(BOX, copy);
        click(player, 0, LEFT, ContainerInput.QUICK_MOVE);

        helper.assertTrue(item(player, BOX) == copy, "The copy should still be in the slot");
        assertInBox(helper, player, 5);
        assertDiamonds(helper, player, 5);
        succeedOnceClosed(helper, player);
    }

    @GameTest
    public void doesNotDuplicateItemsWhenTheContentsAreChangedElsewhere(GameTestHelper helper) {
        final var player = playerWithOpenBox(helper, diamonds(5));

        item(player, BOX).set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(diamonds(1))));
        click(player, 0, LEFT, ContainerInput.QUICK_MOVE);

        assertInBox(helper, player, 1);
        assertDiamonds(helper, player, 1);
        succeedOnceClosed(helper, player);
    }

    @GameTest
    public void doesNotDuplicateItemsWhenTheBoxIsStacked(GameTestHelper helper) {
        final var player = playerWithOpenBox(helper);
        player.getInventory().setItem(OTHER, diamonds(5));

        item(player, BOX).setCount(2);
        clickInventory(player, OTHER, LEFT, ContainerInput.QUICK_MOVE);

        assertInBox(helper, player, 0);
        assertDiamonds(helper, player, 5);
        succeedOnceClosed(helper, player);
    }

    @GameTest
    public void doesNotWriteToABoxThatHasBeenReplaced(GameTestHelper helper) {
        final var player = playerWithOpenBox(helper);
        final var menu = player.containerMenu;
        final var box = item(player, BOX);

        // Changed directly, as a click would be refused first
        player.getInventory().setItem(BOX, box());
        menu.getSlot(0).set(diamonds(5));

        helper.assertValueEqual(diamondsIn(box), 0, "diamonds in the replaced box");
        helper.assertValueEqual(diamondsIn(item(player, BOX)), 0, "diamonds in the new box");
        helper.succeed();
    }

    @GameTest
    public void dropsEverythingOnceWhenThePlayerDies(GameTestHelper helper) {
        final var player = playerWithOpenBox(helper, diamonds(5));
        click(player, 0, RIGHT, ContainerInput.PICKUP);

        player.hurtServer(helper.getLevel(), player.damageSources().genericKill(), Float.MAX_VALUE);

        // Later, as what's on the cursor would be lost if the box closed before they respawned
        helper.runAfterDelay(2, () -> {
            final var players = helper.getLevel().getServer().getPlayerList();
            final var respawned = players.respawn(player, false, Entity.RemovalReason.KILLED);

            helper.assertTrue(respawned.getInventory().isEmpty(), "Everything should be dropped");
            helper.assertValueEqual(diamondsDropped(helper), 5, "diamonds dropped");
            helper.succeed();
        });
    }

    // Vanilla keeps the inventory the same way as it does for `keepInventory`, which can't be
    // changed for just one test
    @GameTest
    public void keepsEverythingOnceWhenThePlayerRespawnsWithTheirInventory(GameTestHelper helper) {
        final var player = playerWithOpenBox(helper, diamonds(5), diamonds(7));
        click(player, 0, LEFT, ContainerInput.QUICK_MOVE);

        final var players = helper.getLevel().getServer().getPlayerList();
        final var respawned = players.respawn(player, true, Entity.RemovalReason.CHANGED_DIMENSION);

        assertNotOpen(helper, respawned);
        assertInBox(helper, respawned, 7);
        assertDiamonds(helper, respawned, 12);
        helper.succeed();
    }

    @GameTest
    public void losesNothingWhenThePlayerDisconnects(GameTestHelper helper) {
        final var player = playerWithOpenBox(helper, diamonds(5));
        click(player, 0, RIGHT, ContainerInput.PICKUP);

        player.connection.disconnect(Component.literal("Disconnected"));
        final var rejoined = player(helper, new NameAndId(player.getGameProfile()));

        // Vanilla drops what's on the cursor, whatever's open
        helper.assertValueEqual(diamondsIn(rejoined), 2, "diamonds in the box");
        helper.assertValueEqual(diamondsDropped(helper), 3, "diamonds dropped");
        helper.succeed();
    }

    private static ServerPlayer playerWithBox(GameTestHelper helper, ItemStack... items) {
        final var player = player(helper);
        player.setPos(position(helper));
        player.getInventory().setItem(BOX, box(items));
        return player;
    }

    // Where players are, in the test's own space, so items dropped by other tests aren't counted
    private static Vec3 position(GameTestHelper helper) {
        return Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1, 1, 1)));
    }

    private static ServerPlayer playerWithOpenBox(GameTestHelper helper, ItemStack... items) {
        final var player = playerWithBox(helper, items);
        clickInventory(player, BOX, RIGHT, ContainerInput.PICKUP);
        assertOpen(helper, player);
        return player;
    }

    private static ItemStack box(ItemStack... items) {
        final var box = new ItemStack(Items.SHULKER_BOX);
        box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(Arrays.asList(items)));
        return box;
    }

    private static ItemStack diamonds(int count) {
        return new ItemStack(Items.DIAMOND, count);
    }

    private static ItemStack item(ServerPlayer player, int inventorySlot) {
        return player.getInventory().getItem(inventorySlot);
    }

    // Clicks a slot of the player's inventory, in whichever menu they have open
    private static void clickInventory(ServerPlayer player, int inventorySlot, int button, ContainerInput input) {
        click(player, player.containerMenu.findSlot(player.getInventory(), inventorySlot).orElseThrow(), button, input);
    }

    private static void drag(ServerPlayer player, int slot, int header, int type) {
        click(player, slot, AbstractContainerMenu.getQuickcraftMask(header, type), ContainerInput.QUICK_CRAFT);
    }

    private static void click(ServerPlayer player, int slot, int button, ContainerInput input) {
        send(player, slot, button, input, Int2ObjectMaps.emptyMap(), HashedStack.EMPTY);
    }

    private static void send(
        ServerPlayer player,
        int slot,
        int button,
        ContainerInput input,
        Int2ObjectMap<HashedStack> changed,
        HashedStack carried
    ) {
        final var menu = player.containerMenu;
        player.connection.handleContainerClick(new ServerboundContainerClickPacket(
            menu.containerId, menu.getStateId(), (short) slot, (byte) button, input, changed, carried
        ));
    }

    // How a client describes an item to the server, as long as it has no changed components
    private static HashedStack hash(ItemStack stack) {
        return HashedStack.create(stack, component -> 0);
    }

    private static void close(ServerPlayer player, int containerId) {
        player.connection.handleContainerClose(new ServerboundContainerClosePacket(containerId));
    }

    private static void act(ServerPlayer player, Action action) {
        player.connection.handlePlayerAction(new ServerboundPlayerActionPacket(action, BlockPos.ZERO, Direction.DOWN));
    }

    private static void assertOpen(GameTestHelper helper, ServerPlayer player) {
        helper.assertTrue(player.containerMenu instanceof OpenedBoxMenu, "A box should be open");
    }

    private static void assertOpen(GameTestHelper helper, ServerPlayer player, int inventorySlot) {
        assertOpen(helper, player);
        final var menu = (OpenedBoxMenu) player.containerMenu;
        final var slot = menu.findSlot(player.getInventory(), inventorySlot).orElseThrow();
        helper.assertTrue(menu.isBoxSlot(menu.getSlot(slot)), "The box in slot " + inventorySlot + " should be open");
    }

    private static void assertNotOpen(GameTestHelper helper, ServerPlayer player) {
        helper.assertFalse(player.containerMenu instanceof OpenedBoxMenu, "A box shouldn't be open");
    }

    // Checks that Vanilla handled a click on a box
    private static void assertPickedUp(GameTestHelper helper, ServerPlayer player) {
        assertNotOpen(helper, player);
        helper.assertTrue(player.containerMenu.getCarried().is(Items.SHULKER_BOX), "The box should be picked up");
    }

    // Clicks a slot of the player's inventory, which shouldn't do anything to the open box
    private static void assertDoesNotMoveBox(
        GameTestHelper helper,
        ServerPlayer player,
        int inventorySlot,
        int button,
        ContainerInput input
    ) {
        final var box = item(player, BOX);
        final var menu = player.containerMenu;

        clickInventory(player, inventorySlot, button, input);

        helper.assertTrue(item(player, BOX) == box, "The box should still be in its slot after a " + input);
        helper.assertTrue(player.containerMenu == menu, "The same box should still be open after a " + input);
        helper.assertTrue(menu.getCarried().isEmpty(), "The cursor should still be empty after a " + input);
    }

    // Only counts sounds near the player, as they hear other tests' players too. They won't be
    // exactly where the player is, as sounds this far from the world's centre are less precise.
    private static void assertSounds(GameTestHelper helper, ServerPlayer player, SoundEvent expected) {
        final var sounds = takePackets(player, ClientboundSoundPacket.class).stream()
            .filter(packet -> player.position().closerThan(new Vec3(packet.getX(), packet.getY(), packet.getZ()), 3))
            .map(packet -> packet.getSound().value())
            .toList();
        helper.assertValueEqual(sounds, List.of(expected), "sounds");
    }

    private static void assertOffHandShown(GameTestHelper helper, ServerPlayer player, Item expected) {
        final var shown = takePackets(player, ClientboundSetPlayerInventoryPacket.class).stream()
            .filter(packet -> packet.slot() == Inventory.SLOT_OFFHAND)
            .map(packet -> packet.contents().getItem())
            .toList();
        helper.assertValueEqual(shown, List.of(expected), "off-hand items shown to the player");
    }

    // Vanilla closes menus that aren't valid when it ticks the player
    private static void succeedOnceClosed(GameTestHelper helper, ServerPlayer player) {
        helper.succeedWhen(() -> assertNotOpen(helper, player));
    }

    private static void assertBoxIsEmpty(GameTestHelper helper, ServerPlayer player) {
        helper.assertValueEqual(contents(item(player, BOX)), ItemContainerContents.EMPTY, "what's in the box");
    }

    private static void assertInBox(GameTestHelper helper, ServerPlayer player, int expected) {
        helper.assertValueEqual(diamondsIn(item(player, BOX)), expected, "diamonds in the box");
    }

    // Checks how many diamonds there are anywhere, so none have been duplicated or lost
    private static void assertDiamonds(GameTestHelper helper, ServerPlayer player, int expected) {
        final var carried = diamondsIn(player.containerMenu.getCarried());
        final var total = diamondsIn(player) + carried + diamondsDropped(helper);
        helper.assertValueEqual(total, expected, "diamonds in total");
    }

    private static int diamondsIn(ServerPlayer player) {
        final var inventory = player.getInventory();
        return Stream.iterate(0, slot -> slot < inventory.getContainerSize(), slot -> slot + 1)
            .mapToInt(slot -> diamondsIn(inventory.getItem(slot)))
            .sum();
    }

    private static int diamondsDropped(GameTestHelper helper) {
        final var nearby = AABB.ofSize(position(helper), 4, 4, 4);
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, nearby).stream()
            .mapToInt(entity -> diamondsIn(entity.getItem()))
            .sum();
    }

    // Counts what's inside boxes too
    private static int diamondsIn(ItemStack stack) {
        if (stack.is(Items.DIAMOND)) {
            return stack.getCount();
        }
        return stack.getCount() * contents(stack).nonEmptyItemCopyStream()
            .mapToInt(ShulkerBoxOpeningGameTest::diamondsIn)
            .sum();
    }

    private static ItemContainerContents contents(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
    }
}
