package dev.seeruk.bundle.digest.shop;

import com.mojang.serialization.Codec;
import dev.seeruk.bundle.digest.Archive;
import dev.seeruk.bundle.digest.DistributionConfig;
import dev.seeruk.bundle.digest.DistributionConfig.Messages;
import dev.seeruk.bundle.digest.DistributionConfig.Shop;
import dev.seeruk.bundle.digest.IssueSummary;
import dev.seeruk.bundle.digest.SeersDigest;
import dev.seeruk.bundle.digest.book.DigestBooks;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.phys.EntityHitResult;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static dev.seeruk.bundle.digest.SeersDigest.LOGGER;

/**
 * Villagers that sell copies of issues, as one of the shops in {@code distribution.yml}. Each one
 * only remembers its shop's ID, and otherwise goes about its day like any other villager.
 */
public final class DigestShops {
    // Copied when the villager's converted, so a shop zombified and cured is still a shop
    private static final AttachmentType<String> SHOP = AttachmentRegistry.create(
        SeersDigest.id("shop"),
        builder -> builder.persistent(Codec.STRING).copyOnDeath()
    );

    // How long a villager shakes its head for when it has nothing to sell, as in Vanilla
    private static final int UNHAPPY_TICKS = 40;

    // Shops villagers name that aren't in the config, so each is only warned about once.
    // Concurrent, as villagers load on every level's thread.
    private static final Set<String> UNKNOWN = ConcurrentHashMap.newKeySet();

    private DigestShops() {}

    // Only here to make sure the class (and its attachment) is registered on mod initialization.
    public static void init() {}

    /**
     * Makes the adult villager the player is looking at one of the shop's villagers, wearing its
     * outfit, with no trades of its own. It keeps the outfit without a workstation, as Vanilla
     * only takes a job from a villager with no experience.
     */
    public static AddResult add(ServerPlayer player, DistributionConfig distribution, String id) {
        final var shop = distribution.shop(id);
        if (shop.isEmpty()) {
            return new AddResult.UnknownShop(id);
        }
        final var found = villagerInSight(player);
        if (found.isEmpty()) {
            return new AddResult.NotLookingAtVillager();
        }
        final var villager = found.get();
        if (villager.isBaby()) {
            return new AddResult.Baby();
        }

        villager.setAttached(SHOP, id);
        villager.setVillagerData(villager.getVillagerData().withProfession(shop.get().profession()).withLevel(1));
        villager.setVillagerXp(1);
        villager.setOffers(new MerchantOffers());
        return new AddResult.Added(villager);
    }

    /**
     * Makes the shop villager the player is looking at an ordinary villager again, without a job,
     * so it finds one as any villager would.
     */
    public static RemoveResult remove(ServerPlayer player) {
        final var found = villagerInSight(player).filter(villager -> villager.hasAttached(SHOP));
        if (found.isEmpty()) {
            return new RemoveResult.NotLookingAtShopVillager();
        }

        makeJobless(found.get());
        return new RemoveResult.Removed(found.get());
    }

    /**
     * Whether a player using a shop villager while holding the item opens its shop. Like Vanilla's
     * villagers, a name tag with a name names it instead, a villager spawn egg makes a baby
     * villager, and a sleeping one doesn't trade.
     */
    public static boolean opensWhenUsed(Villager villager, ItemStack held) {
        final var namesIt = held.is(Items.NAME_TAG) && held.has(DataComponents.CUSTOM_NAME);
        return !namesIt && !held.is(Items.VILLAGER_SPAWN_EGG) && !villager.isSleeping();
    }

    /**
     * The shop the villager sells for, if it's a shop villager whose shop is in the config.
     */
    public static Optional<Shop> shop(Villager villager, DistributionConfig distribution) {
        if (!villager.hasAttached(SHOP)) {
            return Optional.empty();
        }
        return distribution.shop(villager.getAttached(SHOP));
    }

    /**
     * Makes a shop villager whose shop isn't in the config an ordinary villager again, without a
     * job, warning about the shop the first time.
     */
    public static void makeJoblessIfShopGone(Entity entity, DistributionConfig distribution) {
        if (!(entity instanceof Villager villager) || !villager.hasAttached(SHOP)) {
            return;
        }
        final var id = villager.getAttached(SHOP);
        if (distribution.shop(id).isPresent()) {
            return;
        }

        if (UNKNOWN.add(id)) {
            LOGGER.warn(
                "A villager sells for shop '{}', which isn't in {}.yml, so it's lost its job",
                id,
                DistributionConfig.FILE
            );
        }
        makeJobless(villager);
    }

    /**
     * Opens the villager's trading screen for the player, titled with the shop's job name, with
     * a trade for each issue the shop sells, made now. If there are no issues in the shop's range
     * yet, it shakes its head instead. Nothing happens if it's trading with someone already.
     */
    public static void open(
        ServerPlayer player,
        Villager villager,
        Shop shop,
        Messages messages
    ) {
        if (villager.isTrading()) {
            return;
        }

        final var offers = offers(player.level().getServer(), shop);
        if (offers.isEmpty()) {
            villager.setUnhappyCounter(UNHAPPY_TICKS);
            player.sendOverlayMessage(messages.nothingForSale().format(Map.of()));
            return;
        }

        villager.setOffers(offers);
        villager.setTradingPlayer(player);
        // A level of 0 leaves Vanilla's level and progress bar off the screen
        villager.openTradingScreen(player, shop.title().format(Map.of()), 0);
    }

    // A trade for each issue the shop sells, newest first, each a light book (see
    // `DigestBooks.light`) priced by how much older it is than the shop's newest
    private static MerchantOffers offers(MinecraftServer server, Shop shop) {
        final var issues = Archive.summaries(server);
        final var newest = shop.issues().newest();
        // The shop's oldest, or the oldest there is, if there aren't that many yet
        final var oldest = Math.min(shop.issues().oldest(), issues.size() - 1);
        final var offers = new MerchantOffers();
        for (var back = newest; back <= oldest; back++) {
            final var issue = issues.get(issues.size() - 1 - back);
            offers.add(offer(shop, issue, back - newest));
        }
        return offers;
    }

    // Never runs out, gives the villager no experience, and has no price multiplier, so its price
    // never changes
    private static MerchantOffer offer(Shop shop, IssueSummary issue, int older) {
        final var costs = shop.price().costs(older);
        final var second = costs.stream().skip(1).findFirst();
        return new MerchantOffer(costs.getFirst(), second, DigestBooks.light(issue), 0, Integer.MAX_VALUE, 0, 0);
    }

    /**
     * The issue's book as it was published, in place of a light book from a villager's trade (see
     * {@link DigestBooks#light}), or nothing if its book is missing, so it can't be bought. Any
     * other result is left as it is.
     */
    public static ItemStack fullIssue(Merchant merchant, ItemStack result) {
        if (!(merchant instanceof Villager villager) || !(villager.level() instanceof ServerLevel level)) {
            return result;
        }

        final var number = DigestBooks.issueOf(result);
        if (number.isEmpty()) {
            return result;
        }
        return DigestBooks.copy(level.getServer(), number.get()).orElse(ItemStack.EMPTY);
    }

    private static Optional<Villager> villagerInSight(ServerPlayer player) {
        final var hit = ProjectileUtil.getHitResultOnViewVector(
            player,
            entity -> entity instanceof Villager,
            player.entityInteractionRange()
        );
        if (!(hit instanceof EntityHitResult entityHit)) {
            return Optional.empty();
        }
        return Optional.of((Villager) entityHit.getEntity());
    }

    // No shop, no job, no experience, and no trades, so it finds a job as any villager would
    private static void makeJobless(Villager villager) {
        villager.removeAttached(SHOP);
        villager.setVillagerData(villager.getVillagerData().withProfession(
            villager.registryAccess(),
            VillagerProfession.NONE
        ));
        villager.setVillagerXp(0);
        villager.setOffers(new MerchantOffers());
    }
}
