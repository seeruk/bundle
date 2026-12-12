package dev.seeruk.bundle.digest;

import dev.seeruk.bundle.core.api.PlayerEvents;
import dev.seeruk.bundle.core.api.StatEvents;
import dev.seeruk.bundle.core.config.ConfigException;
import dev.seeruk.bundle.core.config.ModConfig;
import dev.seeruk.bundle.core.stats.AllPlayerStats;
import dev.seeruk.bundle.core.tick.RetriedWork;
import dev.seeruk.bundle.digest.api.DigestEvents;
import dev.seeruk.bundle.digest.book.BookChecks;
import dev.seeruk.bundle.digest.book.BookConfig;
import dev.seeruk.bundle.digest.book.DigestBooks;
import dev.seeruk.bundle.digest.command.DigestCommand;
import dev.seeruk.bundle.digest.lectern.DigestLecterns;
import dev.seeruk.bundle.digest.shop.DigestShops;
import dev.seeruk.bundle.digest.shop.TradeEvents;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityLevelChangeEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;

public class SeersDigest implements ModInitializer {
    public static final String MOD_ID = "seers-digest";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static final RetriedWork ISSUE_CHECK = new RetriedWork(LOGGER, "The issue check");
    private static final RetriedWork NIGHT_COUNT = new RetriedWork(LOGGER, "The night count");

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        final var config = ModConfig.load(MOD_ID, DigestConfig.CODEC);
        final var book = ModConfig.load(MOD_ID, BookConfig.FILE, BookConfig.CODEC);
        final var distribution = ModConfig.load(MOD_ID, DistributionConfig.FILE, DistributionConfig.CODEC);
        final var clock = Clock.system(config.timezone());
        final var schedule = IssueSchedule.of(config, book, clock);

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
                "%s.yml has placeholders that can't be shown:\n%s".formatted(
                    BookConfig.FILE,
                    String.join("\n", problems)
                )
            );
        }

        DigestBooks.warmUp(config, book);

        CommandRegistrationCallback.EVENT.register((dispatcher, buildContext, selection) ->
            DigestCommand.register(dispatcher, config, book, distribution, schedule, clock));

        ServerLifecycleEvents.SERVER_STARTED.register(server -> onServerStarted(server, config, schedule));
        ServerTickEvents.END_SERVER_TICK.register(server -> onEndServerTick(server, config, schedule, clock));
        // Also checked as a player joins, before their stats change, as nothing's checked while
        // Vanilla pauses an empty server, so the issue only counts what happened before they joined
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
            ISSUE_CHECK.run(() -> schedule.publishIfDue(server)));
        StatEvents.STATS_RESETTING.register(schedule::recordResets);

        DigestEvents.PUBLISHED.register((server, issue) ->
            IssueAnnouncements.announcePublished(server, distribution.announcement(), issue));

        // Digest lecterns open the latest issue, in place of Vanilla's use, so nothing can be put
        // on them or taken off them
        DigestLecterns.init();
        UseBlockCallback.EVENT.register((player, level, hand, hit) ->
            openIfDigestLectern(player, level, hit.getBlockPos(), distribution));

        // Shop villagers trade in issues, in place of Vanilla's trades, giving the full issue for
        // the light book a trade shows, and lose their jobs when their shop's gone from the config
        DigestShops.init();
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
            openIfShop(player, hand, entity, distribution));
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) ->
            DigestShops.makeJoblessIfShopGone(entity, distribution));
        TradeEvents.RESULT.register(DigestShops::fullIssue);

        // Handle events Digest tracks on its own
        PlayerEvents.ADVANCEMENT_MESSAGE.register((player, advancement, message) ->
            Moments.recordAdvancement(player, advancement, config.excludedPlayers(), clock));
        ServerEntityLevelChangeEvents.AFTER_PLAYER_CHANGE_LEVEL.register((player, origin, destination) ->
            DigestStats.recordDimensionChange(player, destination.dimension()));
        ExperienceEvents.ORB_PICKED_UP.register(DigestStats::recordOrbPickedUp);
        PlayerEvents.DEATH_MESSAGE.register((player, source, message) ->
            Moments.recordDeath(player, source, message, config.excludedPlayers(), clock));

        LOGGER.info("Initialized");
    }

    private static void warnAboutUnknownStats(MinecraftServer server, DigestConfig config) {
        config.groups().forEach(group -> AllPlayerStats.unknownNames(server, group.stats()).forEach(name ->
            LOGGER.warn("Group '{}' uses '{}', which isn't a stat (yet), so it's counted as 0", group.id(), name)));
    }

    private static void onServerStarted(MinecraftServer server, DigestConfig config, IssueSchedule schedule) {
        IssueSchedule.forgetOldPeriods(server);
        DigestStats.ensureObjectives(server);
        Moments.seed(server, config.excludedPlayers());
        Archive.addMissingSummaries(server);
        schedule.layOutMissingBooks(server);
    }

    private static void onEndServerTick(
        MinecraftServer server,
        DigestConfig config,
        IssueSchedule schedule,
        Clock clock
    ) {
        // On the first tick, rather than on start-up, as other mods make their objectives then
        if (server.getTickCount() == 1) {
            warnAboutUnknownStats(server, config);
        }
        if (server.getTickCount() % SharedConstants.TICKS_PER_SECOND == 0) {
            // Within a second of the schedule. It's checked from ticks, rather than on start-up, so
            // an issue due while the server was stopped is only published once every mod has
            // started, and can listen for it.
            ISSUE_CHECK.run(() -> schedule.publishIfDue(server));
            NIGHT_COUNT.run(() -> DigestStats.recordNightSecond(server, config.nightHours(), clock));
        }
    }

    private static InteractionResult openIfShop(
        Player player,
        InteractionHand hand,
        Entity entity,
        DistributionConfig distribution
    ) {
        if (!(player instanceof ServerPlayer serverPlayer) || !(entity instanceof Villager villager)) {
            return InteractionResult.PASS;
        }
        final var shop = DigestShops.shop(villager, distribution);
        if (shop.isEmpty() || !DigestShops.opensWhenUsed(villager, player.getItemInHand(hand))) {
            return InteractionResult.PASS;
        }

        if (hand == InteractionHand.MAIN_HAND) {
            DigestShops.open(serverPlayer, villager, shop.get(), distribution.messages());
        }

        // Off-hand uses are taken too, so a shop never falls back to Vanilla's trading
        return InteractionResult.SUCCESS;
    }

    private static InteractionResult openIfDigestLectern(
        Player player,
        Level level,
        BlockPos pos,
        DistributionConfig distribution
    ) {
        if (!(player instanceof ServerPlayer serverPlayer) || !DigestLecterns.isMarked(level, pos)) {
            return InteractionResult.PASS;
        }

        DigestLecterns.open(serverPlayer, pos, distribution);
        return InteractionResult.SUCCESS;
    }
}
