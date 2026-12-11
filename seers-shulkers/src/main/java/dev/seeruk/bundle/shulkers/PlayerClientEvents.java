package dev.seeruk.bundle.shulkers;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;

/**
 * Events about what players' clients say they've done, fired on the server from this mod's mixins.
 */
public final class PlayerClientEvents {
    /**
     * Fired when a player's client says one of its ticks has ended. Everything it sends for a click
     * arrives before this, even if it's spread over several of the server's ticks.
     */
    public static final Event<TickEnded> TICK_ENDED = EventFactory.createArrayBacked(
        TickEnded.class,
        listeners -> player -> {
            for (final var listener : listeners) {
                listener.onTickEnded(player);
            }
        }
    );

    /**
     * Fired when a player clicks a slot in their open menu, before Vanilla handles the click, but
     * after it's checked that they're allowed to. Listeners are called until one takes the click,
     * and then Vanilla doesn't handle it.
     */
    public static final Event<SlotClicked> SLOT_CLICKED = EventFactory.createArrayBacked(
        SlotClicked.class,
        listeners -> (player, slot, button, input) -> {
            for (final var listener : listeners) {
                if (listener.onSlotClicked(player, slot, button, input)) {
                    return true;
                }
            }
            return false;
        }
    );

    /**
     * Fired when a player's client says it's closed a menu, before Vanilla closes the one they have
     * open. That might be a different menu, if it was opened before the server heard from them.
     */
    public static final Event<MenuClosing> MENU_CLOSING = EventFactory.createArrayBacked(
        MenuClosing.class,
        listeners -> (player, containerId) -> {
            for (final var listener : listeners) {
                listener.onMenuClosing(player, containerId);
            }
        }
    );

    private PlayerClientEvents() {}

    @FunctionalInterface
    public interface TickEnded {
        /**
         * @param player The player whose client's tick ended.
         */
        void onTickEnded(ServerPlayer player);
    }

    @FunctionalInterface
    public interface SlotClicked {
        /**
         * @param player The player clicking the slot.
         * @param slot   The slot they clicked.
         * @param button The mouse button, or which slot to swap with if the input is
         *               {@link ContainerInput#SWAP} (a hotbar slot, or the off hand's).
         * @param input  The kind of click.
         * @return Whether the listener took the click.
         */
        boolean onSlotClicked(ServerPlayer player, Slot slot, int button, ContainerInput input);
    }

    @FunctionalInterface
    public interface MenuClosing {
        /**
         * @param player      The player whose client closed a menu.
         * @param containerId The ID of the menu their client closed.
         */
        void onMenuClosing(ServerPlayer player, int containerId);
    }
}
