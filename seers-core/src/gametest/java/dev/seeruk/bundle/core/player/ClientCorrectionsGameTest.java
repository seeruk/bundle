package dev.seeruk.bundle.core.player;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ClientboundCooldownPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

import static dev.seeruk.bundle.core.testing.TestPlayers.player;
import static dev.seeruk.bundle.core.testing.TestPlayers.takePackets;

public class ClientCorrectionsGameTest {
    @GameTest
    public void undoingAnItemUseEndsCooldownsTheServerDoesntHave(GameTestHelper helper) {
        final var player = player(helper);
        final var pearl = new ItemStack(Items.ENDER_PEARL);
        player.setItemInHand(InteractionHand.OFF_HAND, pearl);
        takePackets(player, ClientboundCooldownPacket.class);

        ClientCorrections.undoItemUse(player);

        helper.assertValueEqual(
            takePackets(player, ClientboundCooldownPacket.class),
            List.of(new ClientboundCooldownPacket(player.getCooldowns().getCooldownGroup(pearl), 0)),
            "cooldowns"
        );
        helper.succeed();
    }

    @GameTest
    public void undoingAnItemUseKeepsCooldownsTheServerHas(GameTestHelper helper) {
        final var player = player(helper);
        final var pearl = new ItemStack(Items.ENDER_PEARL);
        player.setItemInHand(InteractionHand.MAIN_HAND, pearl);
        player.getCooldowns().addCooldown(pearl, 20);
        takePackets(player, ClientboundCooldownPacket.class);

        ClientCorrections.undoItemUse(player);

        helper.assertValueEqual(takePackets(player, ClientboundCooldownPacket.class), List.of(), "cooldowns");
        helper.succeed();
    }
}
