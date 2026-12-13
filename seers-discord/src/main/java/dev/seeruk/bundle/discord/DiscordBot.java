package dev.seeruk.bundle.discord;

import dev.seeruk.bundle.discord.api.DiscordStatus;
import dev.seeruk.bundle.discord.config.CommandsConfig;
import dev.seeruk.bundle.discord.config.DiscordConfig;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Icon;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.Webhook;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.exceptions.ErrorResponseException;
import net.dv8tion.jda.api.exceptions.InvalidTokenException;
import net.dv8tion.jda.api.requests.ErrorResponse;
import net.dv8tion.jda.api.requests.GatewayIntent;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;

import static dev.seeruk.bundle.discord.SeersDiscord.LOGGER;

/**
 * The connection to Discord, as the configured bot.
 */
public final class DiscordBot {
    /**
     * All permissions required by the bot.
     */
    static final EnumSet<Permission> PERMISSIONS = EnumSet.of(
        Permission.VIEW_CHANNEL,
        Permission.MESSAGE_SEND,
        Permission.MESSAGE_EMBED_LINKS,
        Permission.MANAGE_WEBHOOKS
    );

    // What the bot's told about by Discord: messages in servers, and what's in them. Message
    // Content is a privileged intent, so it also has to be turned on in the developer portal.
    private static final EnumSet<GatewayIntent> INTENTS = EnumSet.of(
        GatewayIntent.GUILD_MESSAGES,
        GatewayIntent.MESSAGE_CONTENT
    );

    private static final Duration SHUTDOWN_TIMEOUT = Duration.ofSeconds(5);
    // How long to wait before retrying something that failed (i.e. logging in, or setting up the
    // webhook), doubling each time
    private static final int FIRST_RETRY_SECONDS = 2;
    private static final int MAX_RETRY_SECONDS = 60;

    // How long reading the webhook's avatar can take, e.g. if it's a URL that doesn't respond
    private static final int AVATAR_TIMEOUT_MILLIS = 10_000;

    // How the webhook looks: its name, and where its avatar is, if anywhere. Set when the bot
    // starts, before it logs in.
    private record Profile(String name, Optional<URI> avatar) {}

    private static volatile Profile profile;

    private static final Object LOCK = new Object();

    // The current connection, if there is one, and whether the bot's been started, and not stopped
    // since (so a login that finishes late is shut down straight away). Guarded by LOCK.
    private static JDA jda;
    private static boolean running;

    // The webhook messages are sent through, once the bot's ready. Guarded by LOCK.
    private static Webhook webhook;

    // Messages sent while there's no webhook yet (i.e. while the bot's logging in, or replacing a
    // deleted webhook), to send once there is, and how many didn't fit. Only set while waiting for
    // a webhook, and capped, in case that takes a while. Guarded by LOCK.
    private static final int MAX_PENDING = 50;
    private static List<WebhookMessage> pending;
    private static int dropped;

    // How many messages couldn't be sent since the bot started. Guarded by LOCK.
    private static long unsent;

    private DiscordBot() {}

    /**
     * Logs in to Discord in the background, if the config has a bot and a channel.
     *
     * @param config   The mod's config.
     * @param avatar   Where the webhook's avatar is, if anywhere.
     * @param received Given each message sent in the bot's channel, on one of JDA's threads.
     * @param commands Answers the bot's slash commands, called on one of JDA's threads.
     */
    public static void start(
        DiscordConfig config,
        Optional<URI> avatar,
        Consumer<DiscordMessage> received,
        DiscordListener.CommandHandler commands
    ) {
        if (config.botToken().isBlank() || config.channelId().isBlank()) {
            LOGGER.info("Could not start, as bot_token and channel_id aren't both set in its config.yml");
            return;
        }

        profile = new Profile(config.discord().server().name(), avatar);

        // Messages sent while logging in (e.g. the server starting) wait for the webhook
        synchronized (LOCK) {
            running = true;
            pending = new ArrayList<>();
            dropped = 0;
            unsent = 0;
        }

        Thread.ofVirtual().name("seers-discord-login").start(() -> login(config, received, commands));
    }

    /**
     * Disconnects from Discord, waiting a few seconds for anything still being sent.
     */
    public static void stop() {
        final JDA current;
        synchronized (LOCK) {
            running = false;
            current = jda;
            jda = null;
            webhook = null;
            pending = null;
        }

        // If the bot was never connected, we're done!
        if (current == null) {
            return;
        }

        // Try to shut down gracefully
        current.shutdown();

        try {
            if (!current.awaitShutdown(SHUTDOWN_TIMEOUT)) {
                // If we can't shut down gracefully, force shutdown
                current.shutdownNow();
            }
        } catch (InterruptedException e) {
            current.shutdownNow();
            Thread.currentThread().interrupt();
        }

        closeHttpClient(current);
    }

    /**
     * Returns whether the bot's working, or empty if it isn't running.
     */
    public static Optional<DiscordStatus> status() {
        synchronized (LOCK) {
            if (!running) {
                return Optional.empty();
            }
            final var connected = webhook != null && jda.getStatus() == JDA.Status.CONNECTED;
            return Optional.of(new DiscordStatus(connected, unsent));
        }
    }

    private static void login(
        DiscordConfig config,
        Consumer<DiscordMessage> received,
        DiscordListener.CommandHandler commands
    ) {
        final var built = connect(config, received, commands);
        if (built.isEmpty()) {
            ready(null, Optional.empty());
            return;
        }

        final var connected = built.get();
        synchronized (LOCK) {
            if (!running) {
                connected.shutdownNow();
                closeHttpClient(connected);
                return;
            }
            jda = connected;
        }

        try {
            connected.awaitReady();
        } catch (InterruptedException | IllegalStateException e) {
            // Stopped before it was ready, either by the server stopping, or by Discord refusing
            // the connection (which the listener logs)
            ready(connected, Optional.empty());
            return;
        }

        final var channel = usableChannel(connected, config.channelId());
        channel.ifPresent(found -> addCommands(found, config.discord().commands()));
        if (channel.isPresent()) {
            setUpWebhook(connected, channel.get());
        } else {
            ready(connected, Optional.empty());
        }
    }

    /**
     * Connects to Discord, retrying with a growing wait while it can't be reached (e.g. it's down,
     * or rate limiting the bot). Gives up if the server stops, or retrying wouldn't help (e.g. the
     * token's invalid).
     */
    private static Optional<JDA> connect(
        DiscordConfig config,
        Consumer<DiscordMessage> received,
        DiscordListener.CommandHandler commands
    ) {
        var delay = FIRST_RETRY_SECONDS;
        while (isRunning()) {
            try {
                return Optional.of(JDABuilder.createLight(config.botToken(), INTENTS)
                    .addEventListeners(new DiscordListener(
                        config.channelId(),
                        received,
                        commands,
                        config.discord().commands().publicReplies()
                    ))
                    .setEnableShutdownHook(false) // The server controls the shutdown
                    .build());
            } catch (InvalidTokenException e) {
                LOGGER.error("Couldn't log in to Discord, as bot_token is invalid");
                return Optional.empty();
            } catch (RuntimeException e) {
                if (!canRetry(e)) {
                    LOGGER.error("Couldn't log in to Discord", e);
                    return Optional.empty();
                }
                LOGGER.warn("Couldn't log in to Discord. Retrying in {}s", delay, e);
                if (!waitToRetry(delay)) {
                    return Optional.empty();
                }
                delay = Math.min(delay * 2, MAX_RETRY_SECONDS);
            }
        }
        return Optional.empty();
    }

    /**
     * Adds the bot's slash commands that are turned on to its server, replacing whatever it had
     * before, so ones that have been turned off are removed. They're added to its server rather
     * than everywhere, as Discord shows those straight away.
     */
    private static void addCommands(TextChannel channel, CommandsConfig config) {
        channel.getGuild().updateCommands()
            .addCommands(DiscordCommands.enabled(config))
            .queue(null, error -> LOGGER.warn("Couldn't add the bot's commands in Discord", error));
    }

    /**
     * Sends the message through the bot's webhook, if it's connected, or once there's a webhook, if
     * the bot's logging in, or replacing a deleted one. Mentions are turned off, so players can't
     * ping anyone (e.g. with {@code @everyone}). Any messages that can't be sent are counted as
     * unsent in {@link #status()}.
     */
    public static void send(WebhookMessage message) {
        final Webhook current;
        synchronized (LOCK) {
            if (pending != null) {
                addPending(message);
                return;
            }
            current = webhook;
            if (current == null && running) {
                unsent++;
            }
        }

        if (current == null) {
            return;
        }

        // Discord refuses a message with empty content, so one that's only embeds is sent as such
        final var action = message.content().isEmpty()
            ? current.sendMessageEmbeds(message.embeds())
            : current.sendMessage(message.content()).setEmbeds(message.embeds());

        // A null username and avatar mean the webhook's own are used
        action.setUsername(message.username())
            .setAvatarUrl(message.avatarUrl())
            .setAllowedMentions(EnumSet.noneOf(Message.MentionType.class));

        try {
            action.queue(null, error -> handleFailure(current, message, error));
        } catch (RejectedExecutionException e) {
            // JDA refuses new messages once Discord has closed the connection for good, e.g. if the
            // bot's token is reset
            LOGGER.error("Disconnected from Discord, so no messages will be sent until the server restarts", e);
            countUnsent(1);
            forgetWebhook(current);
        }
    }

    // Stops messages being sent through the webhook, unless it's already been replaced
    private static void forgetWebhook(Webhook unusable) {
        synchronized (LOCK) {
            if (webhook == unusable) {
                webhook = null;
            }
        }
    }

    private static void handleFailure(Webhook usedWebhook, WebhookMessage message, Throwable error) {
        if (error instanceof ErrorResponseException response
            && response.getErrorResponse() == ErrorResponse.UNKNOWN_WEBHOOK) {
            replaceWebhook(usedWebhook, message);
            return;
        }

        LOGGER.warn("Couldn't send a message to Discord", error);
        countUnsent(1);
    }

    // Runs on a background thread while the bounded message queue waits for a webhook.
    private static void setUpWebhook(JDA connected, TextChannel channel) {
        var delay = FIRST_RETRY_SECONDS;
        while (isCurrent(connected)) {
            final Webhook found;
            try {
                found = findOrCreateWebhook(connected, channel);
            } catch (RuntimeException e) {
                if (!isCurrent(connected)) {
                    return;
                }
                if (!canRetry(e)) {
                    LOGGER.error("Couldn't set up a webhook in #{}", channel.getName(), e);
                    break;
                }
                LOGGER.warn("Couldn't set up a webhook in #{}. Retrying in {}s", channel.getName(), delay, e);
                if (!waitToRetry(delay)) {
                    break;
                }
                delay = Math.min(delay * 2, MAX_RETRY_SECONDS);
                continue;
            }

            ready(connected, Optional.of(found));
            return;
        }
        ready(connected, Optional.empty());
    }

    /**
     * Whether a request to Discord that failed is worth retrying, i.e. it failed on Discord's side,
     * was rate limited, or couldn't reach Discord.
     */
    static boolean canRetry(RuntimeException failure) {
        if (failure instanceof ErrorResponseException error) {
            final var response = error.getResponse();
            if ((response.code >= 500 && response.code < 600) || response.isRateLimit()) {
                return true;
            }
        }
        return failure.getCause() instanceof IOException || failure.getCause() instanceof TimeoutException;
    }

    private static Webhook findOrCreateWebhook(JDA connected, TextChannel channel) {
        final var self = connected.getSelfUser().getIdLong();
        final var current = profile;
        final var found = channel.retrieveWebhooks().complete().stream()
            .filter(existing -> existing.getOwnerAsUser() != null && existing.getOwnerAsUser().getIdLong() == self)
            .filter(existing -> existing.getToken() != null)
            .findFirst()
            .orElseGet(() -> channel.createWebhook(current.name()).complete());

        updateProfile(connected, found, current);
        return found;
    }

    /**
     * Sets the webhook's name and avatar, which messages without their own are sent with, so
     * they're up to date with the config. If its avatar can't be read, it's left as it is, and if
     * Discord refuses the change, the webhook still works as it was.
     */
    private static void updateProfile(JDA connected, Webhook webhook, Profile current) {
        final var manager = webhook.getManager().setName(current.name());
        current.avatar().flatMap(DiscordBot::icon).ifPresent(manager::setAvatar);

        try {
            manager.complete();
        } catch (RuntimeException e) {
            if (isCurrent(connected)) {
                LOGGER.warn("Couldn't update the name and avatar of the bot's webhook in Discord", e);
            }
        }
    }

    /**
     * Reads an avatar from a file or URL, logging what went wrong if it can't.
     */
    private static Optional<Icon> icon(URI location) {
        try {
            final var connection = location.toURL().openConnection();
            connection.setConnectTimeout(AVATAR_TIMEOUT_MILLIS);
            connection.setReadTimeout(AVATAR_TIMEOUT_MILLIS);
            try (var stream = connection.getInputStream()) {
                return Optional.of(Icon.from(stream));
            }
        } catch (IOException | IllegalArgumentException e) {
            LOGGER.warn(
                "Couldn't read the webhook's avatar from {}, so it's left as it is: {}",
                location,
                e.toString()
            );
            return Optional.empty();
        }
    }

    /**
     * Replaces the bot's webhook with a new one, after it's been deleted in Discord.
     *
     * <p>Messages sent while it's being replaced wait in {@link #pending}, and are sent once it's
     * been successfully replaced.
     *
     * @param deleted The webhook that's been deleted.
     * @param message The message that couldn't be sent through it.
     */
    private static void replaceWebhook(Webhook deleted, WebhookMessage message) {
        final var connected = deleted.getJDA();
        final Webhook current;
        synchronized (LOCK) {
            if (jda != connected) {
                return;
            }
            current = webhook;
            if (current == deleted) {
                webhook = null;
                pending = new ArrayList<>();
                dropped = 0;
            }
            if (pending != null) {
                addPending(message);
            } else if (current == null) {
                // It couldn't be replaced
                unsent++;
            }
        }

        if (current != deleted) {
            // If it's already been replaced, send the unsent message through the new webhook. If
            // there isn't a webhook in place, the message is waiting for one, or has been counted
            // as unsent.
            if (current != null) {
                send(message);
            }
            return;
        }

        LOGGER.warn("The bot's webhook in #{} was deleted. Creating a new one", deleted.getChannel().getName());

        final var channel = deleted.getChannel().asTextChannel();

        Thread.ofVirtual().name("seers-discord-webhook").start(() -> setUpWebhook(connected, channel));
    }

    /**
     * Sets the webhook messages are sent through, or none if there isn't one, and sends (or drops)
     * the messages that were waiting for it.
     *
     * @param connected The connection the webhook belongs to, or null if the bot couldn't log in.
     *                  If the server's stopped since it was made, nothing's changed or sent.
     * @param found     The webhook, if there is one.
     */
    private static void ready(JDA connected, Optional<Webhook> found) {
        // Set together, so nothing sent in between is lost
        final List<WebhookMessage> waiting;
        final int overflow;
        synchronized (LOCK) {
            if (jda != connected || pending == null) {
                return;
            }
            waiting = pending;
            overflow = dropped;
            pending = null;
            webhook = found.orElse(null);
        }

        if (found.isEmpty()) {
            if (waiting.size() + overflow > 0) {
                countUnsent(waiting.size());
                LOGGER.warn("{} messages weren't sent to Discord, as there's no webhook", waiting.size() + overflow);
            }
            return;
        }
        if (overflow > 0) {
            LOGGER.warn("{} messages weren't sent to Discord, as too many were waiting", overflow);
        }

        waiting.forEach(DiscordBot::send);
    }

    /**
     * Adds the message to those waiting for a webhook, or counts it as dropped if there are already
     * too many.
     */
    private static void addPending(WebhookMessage message) {
        if (pending.size() < MAX_PENDING) {
            pending.add(message);
        } else {
            dropped++;
            unsent++;
        }
    }

    private static void countUnsent(int messages) {
        synchronized (LOCK) {
            unsent += messages;
        }
    }

    // Waits before retrying, returning false if the thread's interrupted
    private static boolean waitToRetry(int seconds) {
        try {
            Thread.sleep(Duration.ofSeconds(seconds));
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private static boolean isRunning() {
        synchronized (LOCK) {
            return running;
        }
    }

    /**
     * Whether the connection is still the bot's current one, which it isn't once the server's
     * stopped, or the bot's started again.
     */
    private static boolean isCurrent(JDA connected) {
        synchronized (LOCK) {
            return jda == connected;
        }
    }

    /**
     * Stops the HTTP client JDA made, which JDA can leave running when it shuts down. Its threads
     * can keep the server's process running for up to a minute after the server stops.
     *
     * <p>See JDA's
     * <a href="https://jda.wiki/using-jda/troubleshooting/#shutdown-but-the-process-doesnt-exit">
     * troubleshooting guide</a> for more information.
     */
    private static void closeHttpClient(JDA jda) {
        final var http = jda.getHttpClient();
        http.dispatcher().executorService().shutdown();
        http.connectionPool().evictAll();
    }

    /**
     * The bot's channel, if the bot can use it. Logs what's wrong if it can't, as that's the most
     * likely thing to need fixing when setting up.
     */
    private static Optional<TextChannel> usableChannel(JDA jda, String channelId) {
        final var channel = jda.getTextChannelById(channelId);
        if (channel == null) {
            LOGGER.error(
                "Connected to Discord as {}, but couldn't find a text channel with ID {} (check channel_id, and that the bot is a member of that channel's server)",
                jda.getSelfUser().getName(),
                channelId
            );
            return Optional.empty();
        }

        final var missing = EnumSet.copyOf(PERMISSIONS);
        missing.removeAll(channel.getGuild().getSelfMember().getPermissions(channel));
        if (!missing.isEmpty()) {
            LOGGER.error(
                "Connected to Discord as {}, but the bot is missing permissions in #{}: {}",
                jda.getSelfUser().getName(),
                channel.getName(),
                missing.stream().map(Permission::getName).toList()
            );
            return Optional.empty();
        }

        LOGGER.info("Connected to Discord as {}, in #{}", jda.getSelfUser().getName(), channel.getName());
        return Optional.of(channel);
    }
}
