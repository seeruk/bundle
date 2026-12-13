package dev.seeruk.bundle.metrics;

import io.prometheus.metrics.core.metrics.Counter;
import io.prometheus.metrics.core.metrics.Histogram;
import io.prometheus.metrics.model.registry.PrometheusRegistry;
import io.prometheus.metrics.model.snapshots.Unit;
import net.minecraft.server.MinecraftServer;

/**
 * Metrics for players' connections. None of them say which player they're for, as each name would
 * be kept as separate metrics from then on, and it's the server's health they're here to show.
 */
final class PlayerMetrics {
    private final Counter joins;
    private final Counter leaves;
    private final Histogram pings;

    PlayerMetrics(PrometheusRegistry registry) {
        this.joins = Counter.builder()
            .name("minecraft_player_joins_total")
            .help("How many times players have joined")
            .register(registry);
        this.leaves = Counter.builder()
            .name("minecraft_player_leaves_total")
            .help("How many times players have left, for any reason")
            .register(registry);
        this.pings = Histogram.builder()
            .name("minecraft_player_ping_seconds")
            .help("Online players' pings, each recorded every 20 ticks, leaving out any under 4ms")
            .unit(Unit.SECONDS)
            .classicOnly()
            .classicUpperBounds(0.01, 0.025, 0.05, 0.075, 0.1, 0.15, 0.2, 0.3, 0.5, 1, 2.5)
            .register(registry);
    }

    void recordJoin() {
        joins.inc();
    }

    void recordLeave() {
        leaves.inc();
    }

    void recordPings(MinecraftServer server) {
        for (final var player : server.getPlayerList().getPlayers()) {
            recordPing(player.connection.latency());
        }
    }

    /**
     * Records a player's ping, unless it's 0. Vanilla's is 0 until it's first measured, and stays 0
     * if it's under 4ms, as it's rounded down.
     */
    void recordPing(int millis) {
        if (millis > 0) {
            pings.observe(Unit.millisToSeconds(millis));
        }
    }
}
