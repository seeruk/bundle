package dev.seeruk.bundle.digest;

import dev.seeruk.bundle.digest.api.Issue;
import dev.seeruk.bundle.digest.api.Issue.DeathMessage.Arg;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class MomentsTest {
    private static final UUID SEER = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID ALEX = UUID.fromString("00000000-0000-0000-0000-000000000002");

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void keepsDeathMessagesWithTheirPlayers() {
        final var zombie = Component.literal("Zombie");
        final var message = Component.translatable("death.attack.player", Component.literal("Seer"), zombie, 3);
        final Map<Component, UUID> players = Map.of(Component.literal("Seer"), SEER, Component.literal("Alex"), ALEX);

        assertEquals(
            new Issue.DeathMessage(
                "death.attack.player",
                List.of(new Arg.Player(SEER), new Arg.Text(zombie), new Arg.Text(Component.literal("3")))
            ),
            Moments.deathMessage(message, players)
        );
    }

    @Test
    void keepsDeathMessagesThatAreNotTranslatedWhole() {
        final var message = Component.literal("Seer was taken by the void");

        final var kept = Moments.deathMessage(message, Map.of(Component.literal("Seer"), SEER));

        assertEquals(new Issue.DeathMessage("%s", List.of(new Arg.Text(message))), kept);
        assertEquals(message.getString(), Component.translatable(kept.key(), message).getString());
    }
}
