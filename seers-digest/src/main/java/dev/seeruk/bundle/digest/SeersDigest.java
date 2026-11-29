package dev.seeruk.bundle.digest;

import dev.seeruk.bundle.core.api.PlayerEvents;
import dev.seeruk.bundle.core.config.ConfigException;
import dev.seeruk.bundle.core.config.ModConfig;
import dev.seeruk.bundle.core.stats.AllPlayerStats;
import dev.seeruk.bundle.digest.api.DigestEvents;
import dev.seeruk.bundle.digest.book.BookChecks;
import dev.seeruk.bundle.digest.book.BookConfig;
import dev.seeruk.bundle.digest.book.DigestBooks;
import dev.seeruk.bundle.digest.command.DigestCommand;
import dev.seeruk.bundle.digest.lectern.DigestLecterns;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityLevelChangeEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;

public class SeersDigest implements ModInitializer {
    public static final String MOD_ID = "seers-digest";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        final var config = ModConfig.load(MOD_ID, DigestConfig.CODEC);
        final var book = ModConfig.load(MOD_ID, BookConfig.FILE, BookConfig.CODEC);
        final var distribution = ModConfig.load(MOD_ID, DistributionConfig.FILE, DistributionConfig.CODEC);
        final var unknownGroups = book.unknownGroups(config.groups());
        if (!unknownGroups.isEmpty()) {
            throw new ConfigException(
                "%s.yml names groups that aren't in %s: %s".formatted(
                    BookConfig.FILE,
                    ModConfig.USER_FILE,
                    String.join(", ", unknownGroups)
                )
            );
        }
        final var problems = BookChecks.problems(book, config);
        if (!problems.isEmpty()) {
            throw new ConfigException(
                "%s.yml has placeholders that can't be shown:\n%s".formatted(BookConfig.FILE, String.join("\n", problems))
            );
        }
        final var clock = Clock.system(config.timezone());

        CommandRegistrationCallback.EVENT.register((dispatcher, buildContext, selection) ->
            DigestCommand.register(dispatcher, config, book, clock));

        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            warnAboutUnknownStats(server, config);
            IssueSchedule.forgetOldPeriods(server);
            DigestStats.ensureObjectives(server);
            Moments.seed(server);
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> publishAndRecordEachSecond(server, config, clock));

        DigestEvents.PUBLISHED.register((server, issue) -> {
            DigestBooks.warnIfTooLong(server, config, book, issue);
            IssueAnnouncements.announcePublished(server, distribution, book, issue);
        });

        // Digest lecterns open the latest issue, in place of Vanilla's use, so nothing can be put
        // on them or taken off them
        DigestLecterns.init();
        UseBlockCallback.EVENT.register((player, level, hand, hit) ->
            openIfDigestLectern(player, level, hit.getBlockPos(), config, book, distribution));

        // Handle events Digest tracks on its own
        PlayerEvents.ADVANCEMENT_MESSAGE.register((player, advancement, message) ->
            Moments.recordAdvancement(player, advancement, clock));
        ServerEntityLevelChangeEvents.AFTER_PLAYER_CHANGE_LEVEL.register((player, origin, destination) ->
            DigestStats.recordDimensionChange(player, destination.dimension()));
        PlayerEvents.DEATH_MESSAGE.register((player, source, message) ->
            Moments.recordDeath(player, source, message, clock));

        LOGGER.info("Initialized");
    }

    private static void warnAboutUnknownStats(MinecraftServer server, DigestConfig config) {
        config.groups().forEach(group -> AllPlayerStats.unknownNames(server, group.stats()).forEach(name ->
            LOGGER.warn("Group '{}' uses '{}', which isn't a stat (yet), so it's counted as 0", group.id(), name)));
    }

    // Once a second, so issues are published within a second of the schedule. It's checked from
    // ticks, rather than on start-up, so an issue due while the server was stopped is only
    // published once every mod has started, and can listen for it.
    private static void publishAndRecordEachSecond(MinecraftServer server, DigestConfig config, Clock clock) {
        if (server.getTickCount() % SharedConstants.TICKS_PER_SECOND != 0) {
            return;
        }

        IssueSchedule.publishIfDue(server, config, clock);
        DigestStats.recordNightSecond(server, config.nightHours(), clock);
    }

    private static InteractionResult openIfDigestLectern(
        Player player,
        Level level,
        BlockPos pos,
        DigestConfig config,
        BookConfig book,
        DistributionConfig distribution
    ) {
        if (!(player instanceof ServerPlayer serverPlayer) || !DigestLecterns.isMarked(level, pos)) {
            return InteractionResult.PASS;
        }

        DigestLecterns.open(serverPlayer, pos, config, book, distribution);
        return InteractionResult.SUCCESS;
    }
}
