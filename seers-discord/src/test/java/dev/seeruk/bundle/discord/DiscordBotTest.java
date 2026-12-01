package dev.seeruk.bundle.discord;

import net.dv8tion.jda.api.exceptions.ErrorResponseException;
import net.dv8tion.jda.api.requests.ErrorResponse;
import net.dv8tion.jda.api.requests.Response;
import org.junit.jupiter.api.Test;

import java.net.SocketTimeoutException;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DiscordBotTest {
    @Test
    void retriesNetworkAndServerFailures() {
        final var outage = new Response(null, 503, "Service Unavailable", 0, Set.of());
        final var timeout = new Response(new SocketTimeoutException(), Set.of());

        assertTrue(DiscordBot.canRetryWebhookSetup(ErrorResponseException.create(ErrorResponse.SERVER_ERROR, outage)));
        assertTrue(DiscordBot.canRetryWebhookSetup(ErrorResponseException.create(ErrorResponse.SERVER_ERROR, timeout)));
    }

    @Test
    void stopsRetryingWhenDiscordDeniesPermission() {
        final var denied = new Response(null, 403, "Forbidden", 0, Set.of());
        final var failure = ErrorResponseException.create(ErrorResponse.MISSING_PERMISSIONS, denied);

        assertFalse(DiscordBot.canRetryWebhookSetup(failure));
    }
}
