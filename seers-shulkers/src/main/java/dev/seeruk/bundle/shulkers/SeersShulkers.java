package dev.seeruk.bundle.shulkers;

import dev.seeruk.bundle.core.config.ModConfig;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.entity.player.Player;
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

        // Empty shulker boxes can be crafted back into shells, by a recipe only loaded if enabled
        UnpackingCondition.register(config.unpacking());

        // Shulkers can be dyed, like sheep
        ShulkerDyeing.init();
        if (config.dyeing().enabled()) {
            ShulkerEvents.USED.register(SeersShulkers::dyeIfHoldingDye);

            // Stops one click using both hands. Vanilla clients don't know shulkers can be dyed, so
            // after using a dye in the main hand, they go on to use the off hand too. The main hand
            // is remembered, as its last dye might be used up by the time the off hand is used.
            UseEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
                rememberMainHandIfShulker(player, hand, entity));
            UseEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
                ignoreOffHandAfterDye(player, hand, entity));
        }

        LOGGER.info("Initialized");
    }

    private static InteractionResult dyeIfHoldingDye(ServerPlayer player, InteractionHand hand, Shulker shulker) {
        final var stack = player.getItemInHand(hand);
        if (!ShulkerDyeing.isDye(stack)) {
            return InteractionResult.PASS;
        }

        final var dyed = ShulkerDyeing.dye(player, stack, shulker);

        // The same results as dyeing a sheep, except that Vanilla clients don't know shulkers can
        // be dyed, so the server has to swing the player's arm
        return dyed ? InteractionResult.SUCCESS_SERVER : InteractionResult.CONSUME;
    }

    private static InteractionResult rememberMainHandIfShulker(Player player, InteractionHand hand, Entity entity) {
        if (!(player instanceof ServerPlayer serverPlayer) || !(entity instanceof Shulker)) {
            return InteractionResult.PASS;
        }
        if (hand == InteractionHand.MAIN_HAND) {
            ShulkerDyeing.rememberMainHand(serverPlayer);
        }
        return InteractionResult.PASS;
    }

    private static InteractionResult ignoreOffHandAfterDye(Player player, InteractionHand hand, Entity entity) {
        if (!(player instanceof ServerPlayer serverPlayer) || !(entity instanceof Shulker)) {
            return InteractionResult.PASS;
        }
        if (hand == InteractionHand.OFF_HAND && ShulkerDyeing.mainHandUsedDye(serverPlayer)) {
            return InteractionResult.FAIL;
        }
        return InteractionResult.PASS;
    }
}
