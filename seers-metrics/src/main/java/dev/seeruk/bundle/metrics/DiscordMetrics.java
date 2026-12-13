package dev.seeruk.bundle.metrics;

import dev.seeruk.bundle.discord.api.DiscordStatus;
import io.prometheus.metrics.core.metrics.CounterWithCallback;
import io.prometheus.metrics.core.metrics.GaugeWithCallback;
import io.prometheus.metrics.model.registry.PrometheusRegistry;

import java.util.Optional;
import java.util.function.Supplier;

/**
 * Metrics for whether the Discord bot's working. Seer's Discord is optional, so these must only be
 * registered if it's installed.
 */
final class DiscordMetrics {
    private DiscordMetrics() {}

    /**
     * @param registry Where the metrics are registered.
     * @param status   The bot's status, or empty if it isn't running, which leaves them out.
     */
    static void register(PrometheusRegistry registry, Supplier<Optional<DiscordStatus>> status) {
        GaugeWithCallback.builder()
            .name("seers_discord_connected")
            .help("Whether the bot's connected to Discord, and can send messages")
            .callback(callback -> status.get().ifPresent(current -> callback.call(current.connected() ? 1 : 0)))
            .register(registry);
        CounterWithCallback.builder()
            .name("seers_discord_unsent_messages_total")
            .help("How many messages couldn't be sent to Discord")
            .callback(callback -> status.get().ifPresent(current -> callback.call(current.unsentMessages())))
            .register(registry);
    }
}
