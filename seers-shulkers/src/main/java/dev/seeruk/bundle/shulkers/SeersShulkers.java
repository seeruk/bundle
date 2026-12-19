package dev.seeruk.bundle.shulkers;

import dev.seeruk.bundle.core.api.PlayerClientEvents;
import dev.seeruk.bundle.core.config.ModConfig;
import dev.seeruk.bundle.core.player.ClientCorrections;
import dev.seeruk.bundle.shulkers.network.GoBackPayload;
import dev.seeruk.bundle.shulkers.network.OpenBoxPayload;
import dev.seeruk.bundle.shulkers.network.ShulkersNetworking;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SeersShulkers implements ModInitializer {
    public static final String MOD_ID = "seers-shulkers";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        final var config = ModConfig.load(MOD_ID, ShulkersConfig.CODEC);

        // Lets clients with the client part know what they can do
        ShulkersNetworking.registerPayloads();
        ServerPlayConnectionEvents.JOIN.register((listener, sender, server) ->
            ShulkersNetworking.sendSettings(listener.getPlayer(), config));

        // Empty shulker boxes can be crafted back into shells, by a recipe only loaded if enabled
        UnpackingCondition.register(config.unpacking());

        // Shulker boxes can be opened in the inventory and ender chest, by right-clicking them
        if (config.opening().enabled()) {
            PlayerClientEvents.SLOT_CLICKED.register(SeersShulkers::openIfShulkerBox);
            PlayerClientEvents.MENU_CLOSING.register(SeersShulkers::closeBoxOpenedTooLate);

            // The client part can also open them from the creative inventory, and go back from them
            ServerPlayNetworking.registerGlobalReceiver(OpenBoxPayload.TYPE, (payload, context) ->
                openInventoryBox(context.player(), payload.inventorySlot()));
            ServerPlayNetworking.registerGlobalReceiver(GoBackPayload.TYPE, (payload, context) ->
                goBackIfBoxOpen(context.player()));
        }

        // Shulkers can be dyed, like sheep
        ShulkerDyeing.init();
        if (config.dyeing().enabled()) {
            ShulkerEvents.USED.register(SeersShulkers::dyeIfHoldingDye);

            // Stops one click using both hands. Vanilla clients don't know shulkers can be dyed, so
            // after using a dye in the main hand, they go on to use the off hand too, first on the
            // shulker, and then by itself (e.g. throwing an ender pearl).
            UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> ignoreOffHandAfterDye(player, hand));
            UseItemCallback.EVENT.register((player, level, hand) -> ignoreOffHandItemAfterDye(player, hand));
            PlayerClientEvents.TICK_ENDED.register(ShulkerDyeing::forgetClick);
        }

        LOGGER.info("Initialized");
    }

    private static boolean openIfShulkerBox(ServerPlayer player, Slot slot, int button, ContainerInput input) {
        if (!ShulkerBoxOpening.isOpeningClick(button, input) || !ShulkerBoxOpening.canOpen(player, slot)) {
            return false;
        }

        ShulkerBoxOpening.open(player, slot);
        return true;
    }

    // If a player closes their screen just after clicking a box, the box opens before the server
    // hears that they've closed it. Their client has to be told to close the box's screen too, or
    // it'd be left showing a box that isn't open any more.
    private static void closeBoxOpenedTooLate(ServerPlayer player, int containerId) {
        if (player.containerMenu instanceof OpenedBoxMenu menu && menu.containerId != containerId) {
            player.closeContainer();
        }
    }

    // Vanilla checks that players clicking are alive and not spectators, but not for payloads. The
    // creative mode inventory is the same menu as the normal one on the server.
    private static void openInventoryBox(ServerPlayer player, int inventorySlot) {
        if (player.isSpectator() || player.isDeadOrDying()) {
            return;
        }

        final var menu = player.inventoryMenu;
        menu.findSlot(player.getInventory(), inventorySlot).ifPresent(index -> {
            final var slot = menu.getSlot(index);
            if (ShulkerBoxOpening.canOpen(player, slot)) {
                ShulkerBoxOpening.open(player, slot);
            }
        });
    }

    // A dead player's box stays open until they respawn, so that what's on their cursor is dropped
    private static void goBackIfBoxOpen(ServerPlayer player) {
        if (player.containerMenu instanceof OpenedBoxMenu menu && !player.isDeadOrDying()) {
            ShulkerBoxOpening.goBack(player, menu);
        }
    }

    private static InteractionResult dyeIfHoldingDye(ServerPlayer player, InteractionHand hand, Shulker shulker) {
        final var stack = player.getItemInHand(hand);
        if (!ShulkerDyeing.isDye(stack)) {
            return InteractionResult.PASS;
        }

        final var dyed = ShulkerDyeing.dye(player, stack, shulker);
        if (hand == InteractionHand.MAIN_HAND) {
            ShulkerDyeing.rememberMainHandUsedDye(player);
        }

        // The same results as dyeing a sheep, except that Vanilla clients don't know shulkers can
        // be dyed, so the server has to swing the player's arm
        return dyed ? InteractionResult.SUCCESS_SERVER : InteractionResult.CONSUME;
    }

    private static InteractionResult ignoreOffHandAfterDye(Player player, InteractionHand hand) {
        if (!(player instanceof ServerPlayer serverPlayer) || hand != InteractionHand.OFF_HAND) {
            return InteractionResult.PASS;
        }
        return ShulkerDyeing.mainHandUsedDye(serverPlayer) ? InteractionResult.FAIL : InteractionResult.PASS;
    }

    private static InteractionResult ignoreOffHandItemAfterDye(Player player, InteractionHand hand) {
        final var result = ignoreOffHandAfterDye(player, hand);
        if (result == InteractionResult.FAIL && player instanceof ServerPlayer serverPlayer) {
            ClientCorrections.undoItemUse(serverPlayer);
        }
        return result;
    }
}
