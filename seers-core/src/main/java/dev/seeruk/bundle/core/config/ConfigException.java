package dev.seeruk.bundle.core.config;

/**
 * Thrown if a mod's config has a problem (e.g. it's not valid), which usually stops the server
 * from starting.
 */
public class ConfigException extends RuntimeException {
    public ConfigException(String message) {
        super(message);
    }

    public ConfigException(String message, Throwable cause) {
        super(message, cause);
    }
}
