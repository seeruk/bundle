package dev.seeruk.bundle.digest.shop;

import net.minecraft.world.entity.npc.villager.Villager;

/**
 * The outcome of making a shop villager an ordinary villager again.
 */
public sealed interface RemoveResult {
    // Success cases

    /**
     * A {@link RemoveResult} returned when the villager was made an ordinary villager again.
     *
     * @param villager The villager.
     */
    record Removed(Villager villager) implements RemoveResult {}

    // Failure cases
    sealed interface Failure extends RemoveResult {}

    /**
     * A {@link Failure} returned when the player isn't looking at a shop villager within reach.
     */
    record NotLookingAtShopVillager() implements Failure {}
}
