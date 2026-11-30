package dev.seeruk.bundle.digest.shop;

import net.minecraft.world.entity.npc.villager.Villager;

/**
 * The outcome of making a villager a shop.
 */
public sealed interface AddResult {
    // Success cases

    /**
     * An {@link AddResult} returned when the villager was made a shop.
     *
     * @param villager The villager.
     */
    record Added(Villager villager) implements AddResult {}

    // Failure cases
    sealed interface Failure extends AddResult {}

    /**
     * A {@link Failure} returned when there's no shop with the given ID.
     *
     * @param id The ID that was given.
     */
    record UnknownShop(String id) implements Failure {}

    /**
     * A {@link Failure} returned when the player isn't looking at a villager within reach.
     */
    record NotLookingAtVillager() implements Failure {}

    /**
     * A {@link Failure} returned when the villager is a baby, which can't have a job.
     */
    record Baby() implements Failure {}
}
