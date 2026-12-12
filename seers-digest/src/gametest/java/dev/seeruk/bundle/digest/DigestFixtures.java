package dev.seeruk.bundle.digest;

import dev.seeruk.bundle.core.config.TestConfigs;
import dev.seeruk.bundle.core.names.PlayerSelection;
import dev.seeruk.bundle.core.stats.StatSelection;
import dev.seeruk.bundle.core.stats.StatUnit;
import dev.seeruk.bundle.core.testing.EventLog;
import dev.seeruk.bundle.core.testing.ListenerFailure;
import dev.seeruk.bundle.digest.DigestConfig.StatGroup;
import dev.seeruk.bundle.digest.DistributionConfig.Announcement;
import dev.seeruk.bundle.digest.DistributionConfig.Issues;
import dev.seeruk.bundle.digest.DistributionConfig.Messages;
import dev.seeruk.bundle.digest.DistributionConfig.Price;
import dev.seeruk.bundle.digest.DistributionConfig.Shop;
import dev.seeruk.bundle.digest.api.DigestEvents;
import dev.seeruk.bundle.digest.api.Issue;
import dev.seeruk.bundle.digest.book.BookConfig;
import dev.seeruk.bundle.digest.book.DigestBooks;
import dev.seeruk.bundle.text.TextTemplate;
import net.fabricmc.api.ModInitializer;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.Objective;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static dev.seeruk.bundle.core.testing.TestPlayers.player;
import static dev.seeruk.bundle.core.testing.TestTimes.DAILY;

/**
 * Shared helpers for Digest's GameTests. Starts recording published issues when the game starts,
 * so every test's issues are recorded.
 *
 * <p>The scoreboard, the archive, and every player are shared by every test on the server, so each
 * test uses its own period and objective, and only checks its own players.
 */
public final class DigestFixtures implements ModInitializer {
    /** Where {@link #playerFacingLectern} puts its lectern, in the test's structure. */
    public static final BlockPos LECTERN = new BlockPos(2, 1, 2);

    /** Where {@link #villager} puts its villager, in the test's structure. */
    public static final BlockPos VILLAGER = new BlockPos(2, 1, 2);

    /** A group that makes a {@link DigestEvents#PUBLISHED} listener fail for any issue with it. */
    public static final String FAILING_GROUP = "fails";

    private static final EventLog<Issue> PUBLISHED = new EventLog<>();

    @Override
    public void onInitialize() {
        DigestEvents.PUBLISHED.register((server, issue) -> PUBLISHED.record(issue));
        // After the log, so it still records the issue
        DigestEvents.PUBLISHED.register((server, issue) -> failIfFailingGroup(issue));
    }

    // Fails as a broken listener in another mod might, but only for issues with `FAILING_GROUP`
    private static void failIfFailingGroup(Issue issue) {
        if (issue.groups().containsKey(FAILING_GROUP)) {
            throw new ListenerFailure();
        }
    }

    /**
     * Every issue published with the given number.
     */
    public static List<Issue> publishedAs(int number) {
        return PUBLISHED.matching(issue -> issue.number() == number);
    }

    /**
     * A config whose issues are published every day at 18:00 (see {@code TestTimes.DAILY}), with
     * one group, called {@code test}, adding up the given objective's scores.
     */
    public static DigestConfig config(Objective objective) {
        return config(objective, "test");
    }

    /**
     * Like {@link #config(Objective)}, but with its group called {@code group},
     * e.g. {@link #FAILING_GROUP}.
     */
    public static DigestConfig config(Objective objective, String group) {
        return config(List.of(new StatGroup(
            group,
            StatSelection.of(List.of("scoreboard:" + objective.getName())),
            StatUnit.COUNT
        )));
    }

    /**
     * Like {@link #config(Objective)}, but with no groups, for tests that don't need any stats.
     */
    public static DigestConfig config() {
        return config(List.of());
    }

    /**
     * The config, but leaving out the given players.
     */
    public static DigestConfig excluding(DigestConfig config, PlayerSelection excluded) {
        return new DigestConfig(
            config.timezone(),
            config.schedule(),
            config.nightHours(),
            excluded,
            config.groups(),
            config.comparisons()
        );
    }

    private static DigestConfig config(List<StatGroup> groups) {
        return new DigestConfig(
            ZoneOffset.UTC,
            DAILY,
            new NightHours(LocalTime.MIDNIGHT, LocalTime.of(6, 0)),
            PlayerSelection.of(List.of()),
            groups,
            List.of()
        );
    }

    /**
     * A distribution config with the given shops, where each player can take the given number of
     * copies from lecterns, announcing issues as "<title> #<number> is out" if {@code announce}
     * is true.
     */
    public static DistributionConfig distribution(int copiesPerPlayer, boolean announce, Shop... shops) {
        return new DistributionConfig(
            new Announcement(announce, TextTemplate.parse("${title} #${number} is out")),
            copiesPerPlayer,
            List.of(shops),
            new Messages(
                TextTemplate.parse("Took #${number}"),
                TextTemplate.parse("Out of copies of #${number}"),
                TextTemplate.parse("There's a newer issue"),
                TextTemplate.parse("Nothing published"),
                TextTemplate.parse("Nothing for sale")
            )
        );
    }

    /**
     * A distribution config with only the given shops.
     */
    public static DistributionConfig shops(Shop... shops) {
        return distribution(1, true, shops);
    }

    /**
     * A shop called {@code test}, titled "Test Newsagent", in a librarian's outfit, selling the
     * issues from {@code newest} to {@code oldest} issues back from the latest. Its newest costs an
     * emerald, and each older one an emerald more.
     */
    public static Shop shop(int newest, int oldest) {
        return new Shop(
            "test",
            TextTemplate.parse("Test Newsagent"),
            BuiltInRegistries.VILLAGER_PROFESSION.getOrThrow(VillagerProfession.LIBRARIAN),
            new Issues(newest, oldest),
            new Price(BuiltInRegistries.ITEM.wrapAsHolder(Items.EMERALD), 1, 1)
        );
    }

    /**
     * Publishes an issue where only the player was active, numbered after every issue so far, with
     * its book laid out from {@link #config()} and {@link #book()}, and returns its number.
     */
    public static int publish(GameTestHelper helper, ServerPlayer player) {
        final var server = helper.getLevel().getServer();
        final var at = Instant.parse("2026-11-22T18:00:00Z");
        final var issue = new Issue(
            Archive.nextIssueNumber(server),
            "Test Digest",
            "Tests",
            at,
            at,
            Map.of(),
            List.of(player.getUUID()),
            List.of(),
            Issue.Moments.EMPTY
        );
        Archive.add(server, issue, DigestBooks.layOutForPublishing(server, config(), book(), issue));
        return issue.number();
    }

    /**
     * The latest issue, in full. Throws if no issue has been published.
     */
    public static Issue latestIssue(MinecraftServer server) {
        return Archive.get(server, Archive.latest(server).orElseThrow().number()).orElseThrow();
    }

    /**
     * Forgets the issue's book, as if the server stopped before it was saved
     * (see {@link Archive#forgetBook}).
     */
    public static void forgetBook(GameTestHelper helper, int number) {
        Archive.forgetBook(helper.getLevel().getServer(), number);
    }

    /**
     * Forgets the issue's summary, as if the server crashed while saving it
     * (see {@link Archive#forgetSummary}).
     */
    public static void forgetSummary(GameTestHelper helper, int number) {
        Archive.forgetSummary(helper.getLevel().getServer(), number);
    }

    /**
     * A player standing two blocks in front of a lectern at {@link #LECTERN}, looking at it.
     */
    public static ServerPlayer playerFacingLectern(GameTestHelper helper) {
        helper.setBlock(LECTERN, Blocks.LECTERN);
        return playerLookingAt(helper, Vec3.atCenterOf(helper.absolutePos(LECTERN)));
    }

    /**
     * An adult villager at {@link #VILLAGER}, keeping still so it stays where it's put.
     */
    public static Villager villager(GameTestHelper helper) {
        final var villager = helper.spawn(EntityTypes.VILLAGER, VILLAGER);
        villager.setNoAi(true);
        return villager;
    }

    /**
     * A player standing two blocks in front of {@link #VILLAGER}, looking at whatever's there.
     */
    public static ServerPlayer playerFacingVillager(GameTestHelper helper) {
        return playerLookingAt(helper, helper.absoluteVec(Vec3.atBottomCenterOf(VILLAGER).add(0, 1, 0)));
    }

    // A player standing two blocks in front of the middle of the structure's front row, looking at
    // the target
    private static ServerPlayer playerLookingAt(GameTestHelper helper, Vec3 target) {
        final var player = player(helper);
        final var standing = helper.absoluteVec(new Vec3(2.5, 1, 4.5));
        player.snapTo(standing.x, standing.y, standing.z);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, target);
        return player;
    }

    /**
     * A book titled "Test Digest", whose cover is its title, period, number, and dates on one
     * line, with a Headlines section saying how many played this issue and the last, a Deaths
     * section with each death's message, an Advancements section with an entry per advancement,
     * and a Welcome section with an entry per new player, none of them with a page limit.
     */
    public static BookConfig book() {
        return TestConfigs.parse(
            """
                title: "Test Digest"
                author: "Tests"
                date_format: "d MMM yyyy"
                cover:
                  template: "${title} ${issue.period} #${issue.number}: ${issue.dates}"
                contents:
                  title: "Contents"
                  entry: "${section} - ${page}"
                  hover: "Go to page ${page}"
                continued: " (cont.)"
                name_hover: "Username: ${username}"
                sections:
                - id: headlines
                  title: "Headlines"
                  entries:
                  - formats: ["${issue.active|plural:player} played"]
                  - formats: ["${previous.issue.active|plural:player} played last time"]
                - id: deaths
                  title: "Deaths"
                  list: deaths
                  entry: ["${message}"]
                - id: advancements
                  title: "Advancements"
                  list: advancements
                  entry: ["${players} earned ${advancement}"]
                - id: welcome
                  title: "Welcome"
                  list: new_players
                  entry: ["Welcome, ${player}!"]
                """, BookConfig.CODEC
        );
    }
}
