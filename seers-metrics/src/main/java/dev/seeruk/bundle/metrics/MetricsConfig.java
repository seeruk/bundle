package dev.seeruk.bundle.metrics;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * @param host The address metrics are served on, as an IP address or hostname.
 * @param port The port metrics are served on.
 */
public record MetricsConfig(String host, int port) {
    public static final Codec<MetricsConfig> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.STRING.fieldOf("host").forGetter(MetricsConfig::host),
        Codec.intRange(1, 65535).fieldOf("port").forGetter(MetricsConfig::port)
    ).apply(instance, MetricsConfig::new));
}
