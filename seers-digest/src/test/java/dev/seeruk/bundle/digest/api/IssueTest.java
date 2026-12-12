package dev.seeruk.bundle.digest.api;

import com.mojang.serialization.JsonOps;
import dev.seeruk.bundle.digest.api.Issue.DeathMessage.Arg;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class IssueTest {
    private static final UUID SEER = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID ALEX = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final Instant AT = Instant.parse("2026-11-20T18:00:00Z");

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void savesAndLoadsDeathsWithTheirMessages() {
        final var message = new Issue.DeathMessage(
            "death.attack.player.item",
            List.of(new Arg.Player(SEER), new Arg.Player(ALEX), new Arg.Text(Component.literal("Sting")))
        );
        final var death = new Issue.Death(
            SEER,
            "minecraft:player_attack",
            Optional.of("minecraft:player"),
            Optional.of(ALEX),
            message,
            AT
        );
        final var issue = new Issue(
            1,
            "Seer's Digest",
            "The Editors",
            AT,
            AT,
            Map.of(),
            List.of(SEER),
            List.of(),
            new Issue.Moments(List.of(death), List.of(), List.of())
        );

        final var saved = Issue.CODEC.encodeStart(JsonOps.INSTANCE, issue).getOrThrow();

        assertEquals(issue, Issue.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow());
    }

    @Test
    void momentsWithoutAPlayerKeepEveryoneElses() {
        // Alex's death stays, even though Seer killed them
        final var others = new Issue.Moments(
            List.of(death(ALEX, Optional.of(SEER))),
            List.of(new Issue.Earned(ALEX, "minecraft:story/root", AT)),
            List.of(new Issue.First(ALEX, "advancement:minecraft:story/root", AT))
        );
        final var moments = others
            .withDeath(death(SEER, Optional.empty()))
            .withAdvancement(new Issue.Earned(SEER, "minecraft:end/root", AT))
            .withFirsts(List.of(new Issue.First(SEER, "advancement:minecraft:end/root", AT)));

        assertEquals(others, moments.without(SEER::equals));
    }

    private static Issue.Death death(UUID player, Optional<UUID> killerPlayer) {
        return new Issue.Death(
            player,
            "minecraft:generic",
            Optional.empty(),
            killerPlayer,
            new Issue.DeathMessage("%s", List.of(new Arg.Player(player))),
            AT
        );
    }
}
