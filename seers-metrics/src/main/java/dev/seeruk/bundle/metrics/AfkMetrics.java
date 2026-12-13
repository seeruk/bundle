package dev.seeruk.bundle.metrics;

import dev.seeruk.bundle.afk.api.AfkPlayers;
import io.prometheus.metrics.core.metrics.Gauge;
import io.prometheus.metrics.model.registry.PrometheusRegistry;
import net.minecraft.server.MinecraftServer;

/**
 * A metric for how many players are AFK. Seer's AFK is optional, so this must only be created if
 * it's installed.
 */
final class AfkMetrics {
    private final Gauge players;

    AfkMetrics(PrometheusRegistry registry) {
        this.players = Gauge.builder()
            .name("seers_afk_players")
            .help("How many online players are AFK")
            .register(registry);
    }

    void update(MinecraftServer server) {
        players.set(server.getPlayerList().getPlayers().stream().filter(AfkPlayers::isAfk).count());
    }
}
