package dev.seeruk.bundle.metrics;

import dev.seeruk.bundle.afk.AfkStatus;
import dev.seeruk.bundle.afk.api.AfkReason;
import dev.seeruk.bundle.core.testing.TestPlayers;
import io.prometheus.metrics.model.registry.PrometheusRegistry;
import io.prometheus.metrics.model.snapshots.GaugeSnapshot;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

public class AfkMetricsGameTest {
    @GameTest
    public void countsOnlyAfkPlayers(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var registry = new PrometheusRegistry();
        final var afk = new AfkMetrics(registry);
        final var player = TestPlayers.player(helper);
        TestPlayers.player(helper);

        // No other test's players go AFK
        AfkStatus.toggle(player, server.getTickCount(), AfkReason.COMMAND);
        afk.update(server);

        final var players = (GaugeSnapshot) registry.scrape().get(0);
        helper.assertValueEqual(players.getDataPoints().getFirst().getValue(), 1.0, "AFK players");
        helper.succeed();
    }
}
