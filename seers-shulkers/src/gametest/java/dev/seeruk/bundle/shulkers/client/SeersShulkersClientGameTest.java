package dev.seeruk.bundle.shulkers.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.seeruk.bundle.shulkers.network.OpenedBoxPayload;
import dev.seeruk.bundle.shulkers.network.SettingsPayload;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.inventory.ShulkerBoxScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.NonNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Stream;

@SuppressWarnings("UnstableApiUsage")
public class SeersShulkersClientGameTest implements FabricClientGameTest {
    // Slots in the player's inventory, where the box is in their main hand
    private static final int BOX = 0;
    private static final int OTHER = 1;

    private static final int LEFT = AbstractContainerMenu.CONTAINER_CLICK_PRIMARY;
    private static final int RIGHT = AbstractContainerMenu.CONTAINER_CLICK_SECONDARY;

    // The kinds of screens that have been opened
    private static final List<Class<?>> SCREENS_OPENED = new ArrayList<>();

    // Whether the mouse was at the exact centre when the last screen opened. Vanilla moves it there
    // if there was no screen open before. It's checked as the screen opens, as the real mouse can
    // move it after that.
    private static boolean mouseRecentred = false;

    @Override
    public void runTest(@NonNull ClientGameTestContext context) {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            SCREENS_OPENED.add(screen.getClass());
            mouseRecentred = isMouseAtCentre(client);
        });

        try (TestSingleplayerContext game = context.worldBuilder().create()) {
            game.getConnection().waitForChunksRender();
            context.waitFor(client -> ServerSettings.opening() && ServerSettings.dyeing());

            goesBackToTheInventoryWithEscape(context, game);
            closesWithTheInventoryKey(context, game);
            goesBackToTheEnderChestWithEscape(context, game);
            closesPlacedBoxesWithEscape(context, game);
            ignoresClosingKeysWhileGoingBack(context, game);
            onlyRemembersTheBoxThatIsOpen(context, game);
            onlyShowsTheInventoryInsteadOfABox(context, game);

            doesNotShowABoxBeingPickedUpWhenItOpens(context, game);
            doesNotShowABoxInTheEnderChestBeingPickedUpWhenItOpens(context, game);
            doesNotShowTheOpenBoxMoving(context, game);
            showsOtherClicksStraightAway(context, game);

            opensBoxesInTheCreativeInventory(context, game);
            opensBoxesInTheCreativeInventorysOwnTab(context, game);
            ignoresClicksInTheCreativeInventoryWhileABoxOpens(context, game);
            onlyOpensThePlayersBoxesInTheCreativeInventory(context, game);

            doesNotUseTheOffHandWhenDyeing(context, game);
            leavesEverythingToVanillaWhenTurnedOff(context, game);
        }
    }

    private void goesBackToTheInventoryWithEscape(ClientGameTestContext context, TestSingleplayerContext game) {
        setUp(context, game, GameType.SURVIVAL);
        openInventory(context, InventoryScreen.class);
        assertEquals(mouseRecentred, true, "whether the mouse moved to the centre");
        openBoxWithMouse(context);
        assertEquals(mouseRecentred, false, "whether the mouse moved to the centre");

        context.getInput().pressKey(InputConstants.KEY_ESCAPE);

        context.waitForScreen(InventoryScreen.class);
        assertEquals(mouseRecentred, false, "whether the mouse moved to the centre");
        assertInBox(context, game, 5);

        final var isInventoryOpen = context.computeOnClient(client ->
            client.player.containerMenu == client.player.inventoryMenu);
        assertEquals(isInventoryOpen, true, "whether the inventory's menu is open");
    }

    private void closesWithTheInventoryKey(ClientGameTestContext context, TestSingleplayerContext game) {
        setUp(context, game, GameType.SURVIVAL);
        openInventory(context, InventoryScreen.class);
        openBoxWithMouse(context);

        context.getInput().pressKey(options -> options.keyInventory);

        waitForGame(context);
        waitForInventoryOpen(context, game);
    }

    private void goesBackToTheEnderChestWithEscape(ClientGameTestContext context, TestSingleplayerContext game) {
        setUp(context, game, GameType.SURVIVAL);
        openBlock(context, game, Blocks.ENDER_CHEST, ContainerScreen.class);
        openBoxWithMouse(context);

        context.getInput().pressKey(InputConstants.KEY_ESCAPE);
        context.waitForScreen(ContainerScreen.class);
        assertEquals(mouseRecentred, false, "whether the mouse moved to the centre");

        // The ender chest isn't a box, so this closes it
        context.getInput().pressKey(InputConstants.KEY_ESCAPE);
        waitForGame(context);
        waitForInventoryOpen(context, game);
    }

    private void closesPlacedBoxesWithEscape(ClientGameTestContext context, TestSingleplayerContext game) {
        setUp(context, game, GameType.SURVIVAL);
        openBlock(context, game, Blocks.SHULKER_BOX, ShulkerBoxScreen.class);

        context.getInput().pressKey(InputConstants.KEY_ESCAPE);

        waitForGame(context);
        waitForInventoryOpen(context, game);
    }

    private void ignoresClosingKeysWhileGoingBack(ClientGameTestContext context, TestSingleplayerContext game) {
        setUp(context, game, GameType.SURVIVAL);
        openBlock(context, game, Blocks.ENDER_CHEST, ContainerScreen.class);
        openBoxWithMouse(context);

        // All at once, so that the server can't have gone back yet
        context.runOnClient(client -> {
            pressInScreen(client, InputConstants.KEY_ESCAPE);
            pressInScreen(client, InputConstants.KEY_ESCAPE);
            pressInScreen(client, InputConstants.KEY_E);
            assertEquals(client.gui.screen() instanceof ShulkerBoxScreen, true, "whether the box is still shown");
        });

        context.waitForScreen(ContainerScreen.class);
    }

    private void onlyRemembersTheBoxThatIsOpen(ClientGameTestContext context, TestSingleplayerContext game) {
        setUp(context, game, GameType.SURVIVAL);

        context.runOnClient(client -> {
            final var menu = client.player.containerMenu;
            OpenedBoxScreen.rememberBox(client.player, new OpenedBoxPayload(menu.containerId + 1, Optional.empty()));
            assertEquals(OpenedBoxScreen.isOpenedBox(menu), false, "whether the inventory is an opened box");
        });
    }

    private void onlyShowsTheInventoryInsteadOfABox(ClientGameTestContext context, TestSingleplayerContext game) {
        setUp(context, game, GameType.SURVIVAL);

        context.runOnClient(client -> {
            OpenedBoxScreen.showInventory(client);
            assertEquals(client.gui.screen() == null, true, "whether there's still no screen open");
        });
    }

    private void doesNotShowABoxBeingPickedUpWhenItOpens(
        ClientGameTestContext context,
        TestSingleplayerContext game
    ) {
        setUp(context, game, GameType.SURVIVAL);
        openInventory(context, InventoryScreen.class);

        context.runOnClient(client -> {
            click(client, BOX, RIGHT, ContainerInput.PICKUP);
            assertShownInPlace(client);
        });

        waitForOpenedBox(context);
    }

    private void doesNotShowABoxInTheEnderChestBeingPickedUpWhenItOpens(
        ClientGameTestContext context,
        TestSingleplayerContext game
    ) {
        setUp(context, game, GameType.SURVIVAL);
        openBlock(context, game, Blocks.ENDER_CHEST, ContainerScreen.class);

        context.runOnClient(client -> {
            final var menu = client.player.containerMenu;
            client.gameMode.handleContainerInput(menu.containerId, 0, RIGHT, ContainerInput.PICKUP, client.player);
            assertEquals(menu.getCarried().getItem(), Items.AIR, "the item shown on the cursor");
            assertEquals(menu.getSlot(0).getItem().getItem(), Items.SHULKER_BOX, "the item shown in the ender chest");
        });

        waitForOpenedBox(context);
    }

    private void doesNotShowTheOpenBoxMoving(ClientGameTestContext context, TestSingleplayerContext game) {
        setUp(context, game, GameType.SURVIVAL);
        openInventory(context, InventoryScreen.class);
        openBoxWithMouse(context);

        context.runOnClient(client -> {
            click(client, BOX, LEFT, ContainerInput.PICKUP);
            assertShownInPlace(client);
            click(client, BOX, OTHER, ContainerInput.SWAP);
            assertShownInPlace(client);
            click(client, OTHER, BOX, ContainerInput.SWAP);
            assertShownInPlace(client);
        });

        context.waitTicks(5);
        context.runOnClient(SeersShulkersClientGameTest::assertShownInPlace);
        waitForOpenedBox(context);
    }

    private void showsOtherClicksStraightAway(ClientGameTestContext context, TestSingleplayerContext game) {
        setUp(context, game, GameType.SURVIVAL);
        openInventory(context, InventoryScreen.class);
        openBoxWithMouse(context);

        context.runOnClient(client -> {
            click(client, OTHER, LEFT, ContainerInput.PICKUP);
            assertEquals(client.player.containerMenu.getCarried().getItem(), Items.STICK, "the item on the cursor");
        });

        // The open box is in the slot of the ender chest with the same number as this one
        setUp(context, game, GameType.SURVIVAL);
        openBlock(context, game, Blocks.ENDER_CHEST, ContainerScreen.class);
        openBoxWithMouse(context);
        context.runOnClient(client -> {
            click(client, BOX, LEFT, ContainerInput.PICKUP);
            assertEquals(
                client.player.containerMenu.getCarried().getItem(), Items.SHULKER_BOX, "the item on the cursor");
        });

        // Boxes don't open from other chests, so they're picked up as usual
        setUp(context, game, GameType.SURVIVAL);
        openBlock(context, game, Blocks.CHEST, ContainerScreen.class);
        context.runOnClient(client -> {
            click(client, BOX, RIGHT, ContainerInput.PICKUP);
            assertEquals(
                client.player.containerMenu.getCarried().getItem(), Items.SHULKER_BOX, "the item on the cursor");
        });
    }

    private void opensBoxesInTheCreativeInventory(ClientGameTestContext context, TestSingleplayerContext game) {
        setUp(context, game, GameType.CREATIVE);
        openInventory(context, CreativeModeInventoryScreen.class);
        takeDiamondsAndGoBack(context, game);
    }

    // This tab numbers its slots differently to the others
    private void opensBoxesInTheCreativeInventorysOwnTab(
        ClientGameTestContext context,
        TestSingleplayerContext game
    ) {
        setUp(context, game, GameType.CREATIVE);
        openInventory(context, CreativeModeInventoryScreen.class);

        // The last tab on the bottom row, past the edge of the 195x136 screen
        context.runOnClient(client -> clickScreen(
            client,
            (client.getWindow().getGuiScaledWidth() + 195) / 2.0 - 13,
            (client.getWindow().getGuiScaledHeight() + 136) / 2.0 + 14,
            InputConstants.MOUSE_BUTTON_LEFT
        ));
        context.waitFor(SeersShulkersClientGameTest::isInventoryTabOpen);

        takeDiamondsAndGoBack(context, game);
        final var isSameTab = context.computeOnClient(SeersShulkersClientGameTest::isInventoryTabOpen);
        assertEquals(isSameTab, true, "whether the same tab is open");
    }

    // The box would be lost if it was on the cursor when the server opened it
    private void ignoresClicksInTheCreativeInventoryWhileABoxOpens(
        ClientGameTestContext context,
        TestSingleplayerContext game
    ) {
        setUp(context, game, GameType.CREATIVE);
        openInventory(context, CreativeModeInventoryScreen.class);

        // All at once, so that the server can't have opened it yet
        context.runOnClient(client -> {
            clickBox(client, InputConstants.MOUSE_BUTTON_RIGHT);
            clickBox(client, InputConstants.MOUSE_BUTTON_LEFT);
        });

        waitForOpenedBox(context);
        assertInBox(context, game, 5);
    }

    // Takes the diamonds out of the box, and checks that going back to the creative inventory
    // doesn't undo that, as it sends the server what it shows
    private void takeDiamondsAndGoBack(ClientGameTestContext context, TestSingleplayerContext game) {
        openBoxWithMouse(context);
        context.runOnClient(client -> client.gameMode.handleContainerInput(
            client.player.containerMenu.containerId, 0, LEFT, ContainerInput.QUICK_MOVE, client.player));

        SCREENS_OPENED.clear();
        context.getInput().pressKey(InputConstants.KEY_ESCAPE);
        context.waitForScreen(CreativeModeInventoryScreen.class);
        context.waitTicks(5);

        // The survival inventory changes to this one by itself, but would show for a moment first
        assertEquals(SCREENS_OPENED, List.of(CreativeModeInventoryScreen.class), "the screens opened");

        assertInBox(context, game, 0);
        final var diamonds = computeOnServer(game, player -> player.getInventory().countItem(Items.DIAMOND));
        assertEquals(diamonds, 5, "diamonds taken out of the box");
    }

    private void onlyOpensThePlayersBoxesInTheCreativeInventory(
        ClientGameTestContext context,
        TestSingleplayerContext game
    ) {
        setUp(context, game, GameType.CREATIVE);
        openInventory(context, CreativeModeInventoryScreen.class);

        final var opened = context.computeOnClient(client -> {
            final var tab = new SimpleContainer(new ItemStack(Items.SHULKER_BOX));
            return BoxClicks.openFromCreativeInventory(
                client.player,
                client.player.containerMenu,
                new Slot(tab, 0, 0, 0, Slot.Section.CONTAINER),
                RIGHT,
                ContainerInput.PICKUP
            );
        });
        assertEquals(opened, false, "whether a box in a creative tab opens");
    }

    private void doesNotUseTheOffHandWhenDyeing(ClientGameTestContext context, TestSingleplayerContext game) {
        setUp(context, game, GameType.SURVIVAL);
        final var pos = spawnShulker(context, game);
        onServer(game, player -> {
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DYE.red()));
            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
        });
        context.waitFor(client -> client.player.getOffhandItem().is(Items.SHIELD));
        context.getInput().lookAt(pos);
        context.waitFor(client -> client.crosshairPickEntity instanceof Shulker);

        // Checked each tick, as the server lowers the shield shortly after
        context.getInput().holdKey(options -> options.keyUse);
        for (var tick = 0; tick < 3; tick++) {
            context.waitTick();
            assertEquals(context.computeOnClient(client -> client.player.isUsingItem()), false, "using the shield");
        }
        context.getInput().releaseKey(options -> options.keyUse);

        context.waitFor(client -> client.crosshairPickEntity instanceof Shulker shulker
            && shulker.getColor() == DyeColor.RED);
    }

    private void leavesEverythingToVanillaWhenTurnedOff(
        ClientGameTestContext context,
        TestSingleplayerContext game
    ) {
        setUp(context, game, GameType.SURVIVAL);
        spawnShulker(context, game);
        onServer(game, player -> player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.DYE.red())));
        context.waitFor(client -> client.player.getOffhandItem().is(Items.DYE.red()));

        context.runOnClient(client -> {
            assertEquals(isOnlyForServer(client), true, "whether clicks on boxes are left to the server");
            assertEquals(useDyeOnShulker(client), InteractionResult.CONSUME, "the result of using a dye");

            ServerSettings.set(new SettingsPayload(false, false));
            assertEquals(isOnlyForServer(client), false, "whether clicks on boxes are left to the server");
            assertEquals(opensFromCreativeInventory(client), false, "whether boxes open in creative mode");
            assertEquals(useDyeOnShulker(client), InteractionResult.PASS, "the result of using a dye");
        });
    }

    private static boolean isOnlyForServer(Minecraft client) {
        final var menu = client.player.inventoryMenu;
        final var slot = menu.findSlot(client.player.getInventory(), BOX).orElseThrow();
        return BoxClicks.isOnlyForServer(client.player, menu, slot, RIGHT, ContainerInput.PICKUP);
    }

    private static boolean opensFromCreativeInventory(Minecraft client) {
        final var menu = client.player.inventoryMenu;
        final var slot = menu.getSlot(menu.findSlot(client.player.getInventory(), BOX).orElseThrow());
        return BoxClicks.openFromCreativeInventory(client.player, menu, slot, RIGHT, ContainerInput.PICKUP);
    }

    private static InteractionResult useDyeOnShulker(Minecraft client) {
        final var shulker = client.level.getEntitiesOfClass(
            Shulker.class, client.player.getBoundingBox().inflate(5)).getFirst();
        return UseEntityCallback.EVENT.invoker().interact(
            client.player, client.level, InteractionHand.OFF_HAND, shulker, null);
    }

    // Goes back to the game, and gives the player a box with diamonds in their inventory, another
    // in their ender chest, and a stick
    private void setUp(ClientGameTestContext context, TestSingleplayerContext game, GameType gameMode) {
        // Waits for the server to handle the last test's clicks
        context.waitTicks(2);
        onServer(game, player -> {
            player.closeContainer();
            player.setGameMode(gameMode);
            player.getInventory().clearContent();
            player.getInventory().setSelectedSlot(BOX);
            player.getInventory().setItem(BOX, boxOfDiamonds());
            player.getInventory().setItem(OTHER, new ItemStack(Items.STICK));
            player.getEnderChestInventory().setItem(0, boxOfDiamonds());
        });
        context.setScreen(() -> null);

        // Waits for the client to be told to close its screen, as that would close the next one
        context.waitTicks(2);
        context.waitFor(client -> client.gameMode.getPlayerMode() == gameMode
            && client.player.getInventory().getItem(BOX).is(Items.SHULKER_BOX)
            && client.player.getInventory().getItem(OTHER).is(Items.STICK)
            && client.player.getOffhandItem().isEmpty()
            && client.gui.screen() == null);
    }

    private static ItemStack boxOfDiamonds() {
        final var box = new ItemStack(Items.SHULKER_BOX);
        box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(Items.DIAMOND, 5))));
        return box;
    }

    private static void openInventory(ClientGameTestContext context, Class<? extends Screen> screen) {
        context.getInput().pressKey(options -> options.keyInventory);
        context.waitForScreen(screen);
    }

    // Places the block next to the player, and opens it
    private static void openBlock(
        ClientGameTestContext context,
        TestSingleplayerContext game,
        Block block,
        Class<? extends Screen> screen
    ) {
        final var pos = computeOnServer(game, player -> {
            final var placed = player.blockPosition().east(2);
            player.level().setBlockAndUpdate(placed, block.defaultBlockState());
            return placed;
        });
        context.waitFor(client -> client.level.getBlockState(pos).is(block));
        final var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.WEST, pos, false);
        context.runOnClient(client -> client.gameMode.useItemOn(client.player, InteractionHand.MAIN_HAND, hit));
        context.waitForScreen(screen);
        context.waitTick();
    }

    private static BlockPos spawnShulker(ClientGameTestContext context, TestSingleplayerContext game) {
        final var pos = computeOnServer(game, player -> {
            final var spawned = player.blockPosition().west(2);
            final var shulker = EntityTypes.SHULKER.create(player.level(), EntitySpawnReason.COMMAND);
            shulker.setPos(Vec3.atBottomCenterOf(spawned));
            shulker.setNoAi(true);
            player.level().addFreshEntity(shulker);
            return spawned;
        });
        context.waitFor(client -> !client.level.getEntitiesOfClass(
            Shulker.class, client.player.getBoundingBox().inflate(5)).isEmpty());
        return pos;
    }

    private static void openBoxWithMouse(ClientGameTestContext context) {
        context.runOnClient(client -> clickBox(client, InputConstants.MOUSE_BUTTON_RIGHT));
        waitForOpenedBox(context);
    }

    // Clicks the first box on the screen
    private static void clickBox(Minecraft client, int button) {
        final var box = slotWidgets(client.gui.screen())
            .filter(widget -> widget.slot().getItem().is(Items.SHULKER_BOX))
            .findFirst().orElseThrow();
        clickScreen(client, box.getX() + box.getWidth() / 2.0, box.getY() + box.getHeight() / 2.0, button);
    }

    // Does what Vanilla and Fabric do when a key is pressed with a screen open
    private static void pressInScreen(Minecraft client, int key) {
        final var screen = client.gui.screen();
        final var event = new KeyEvent(key, 0, 0, false);
        if (ScreenKeyboardEvents.allowKeyPress(screen).invoker().allowKeyPress(screen, event)) {
            screen.keyPressed(event);
        }
    }

    // Moves the mouse and clicks all at once, so that the real mouse can't move in between
    private static void clickScreen(Minecraft client, double x, double y, int button) {
        final var window = client.getWindow();
        client.mouseHandler.onMove(
            window.handle(),
            x * window.getScreenWidth() / window.getGuiScaledWidth(),
            y * window.getScreenHeight() / window.getGuiScaledHeight(),
            0,
            0
        );

        final var click = new MouseButtonEvent(x, y, new MouseButtonInfo(button, 0));
        client.gui.screen().mouseClicked(click, false);
        client.gui.screen().mouseReleased(click);
    }

    // Screens have their slots in groups
    private static Stream<SlotWidget> slotWidgets(ContainerEventHandler parent) {
        return parent.children().stream().flatMap(child -> switch (child) {
            case SlotWidget widget -> Stream.of(widget);
            case ContainerEventHandler group -> slotWidgets(group);
            default -> Stream.empty();
        });
    }

    private static boolean isMouseAtCentre(Minecraft client) {
        final var window = client.getWindow();
        return client.mouseHandler.getScaledXPos(window) == window.getGuiScaledWidth() / 2.0
            && client.mouseHandler.getScaledYPos(window) == window.getGuiScaledHeight() / 2.0;
    }

    private static void waitForOpenedBox(ClientGameTestContext context) {
        context.waitFor(client -> client.gui.screen() instanceof ShulkerBoxScreen screen
            && OpenedBoxScreen.isOpenedBox(screen.getMenu()));
    }

    private static void waitForGame(ClientGameTestContext context) {
        context.waitFor(client -> client.gui.screen() == null);
    }

    // Waits for the server to know that the player has closed their screen
    private static void waitForInventoryOpen(ClientGameTestContext context, TestSingleplayerContext game) {
        context.waitTicks(2);
        onServer(game, player ->
            assertEquals(player.containerMenu, player.inventoryMenu, "the menu the server has open"));
    }

    private static boolean isInventoryTabOpen(Minecraft client) {
        return client.gui.screen() instanceof CreativeModeInventoryScreen screen && screen.isInventoryOpen();
    }

    // Clicks a slot of the player's inventory, the same way that clicking the screen does
    private static void click(Minecraft client, int inventorySlot, int button, ContainerInput input) {
        final var menu = client.player.containerMenu;
        final var slot = menu.findSlot(client.player.getInventory(), inventorySlot).orElseThrow();
        client.gameMode.handleContainerInput(menu.containerId, slot, button, input, client.player);
    }

    private static void assertShownInPlace(Minecraft client) {
        final var inventory = client.player.getInventory();
        assertEquals(client.player.containerMenu.getCarried().getItem(), Items.AIR, "the item shown on the cursor");
        assertEquals(inventory.getItem(BOX).getItem(), Items.SHULKER_BOX, "the item shown in the box's slot");
        assertEquals(inventory.getItem(OTHER).getItem(), Items.STICK, "the item shown in the other slot");
    }

    private static void assertInBox(ClientGameTestContext context, TestSingleplayerContext game, int expected) {
        final var diamonds = computeOnServer(game, player -> diamondsIn(player.getInventory().getItem(BOX)));
        assertEquals(diamonds, expected, "diamonds in the box on the server");

        final var shown = context.computeOnClient(client ->
            diamondsIn(client.player.getInventory().getItem(BOX)));
        assertEquals(shown, expected, "diamonds in the box on the client");
    }

    private static int diamondsIn(ItemStack box) {
        return box.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItemCopyStream()
            .filter(stack -> stack.is(Items.DIAMOND))
            .mapToInt(ItemStack::getCount)
            .sum();
    }

    private static void onServer(TestSingleplayerContext game, Consumer<ServerPlayer> action) {
        game.getServer().runOnServer(server -> action.accept(server.getPlayerList().getPlayers().getFirst()));
    }

    private static <T> T computeOnServer(TestSingleplayerContext game, Function<ServerPlayer, T> function) {
        return game.getServer().computeOnServer(server ->
            function.apply(server.getPlayerList().getPlayers().getFirst()));
    }

    private static void assertEquals(Object actual, Object expected, String what) {
        if (!actual.equals(expected)) {
            throw new AssertionError("Expected " + what + " to be " + expected + ", but got " + actual);
        }
    }
}
