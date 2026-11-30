package dev.seeruk.bundle.digest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.seeruk.bundle.text.TextTemplate;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentExactPredicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.trading.ItemCost;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;

/**
 * How issues get to players, from {@code distribution.yml}.
 *
 * @param announcement    What's sent to everyone when an issue's published.
 * @param copiesPerPlayer How many copies of the latest issue each player can take from lecterns,
 *                        or 0 for as many as they like.
 * @param shops           The kinds of villager that sell copies of issues.
 * @param messages        What players are told at lecterns and shops.
 */
public record DistributionConfig(Announcement announcement, int copiesPerPlayer, List<Shop> shops, Messages messages) {
    /** The name of the distribution config file, i.e. {@code distribution.yml}. */
    public static final String FILE = "distribution";

    public static final Codec<DistributionConfig> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Announcement.CODEC.fieldOf("announcement").forGetter(DistributionConfig::announcement),
        Codec.intRange(
            0,
            Integer.MAX_VALUE
        ).fieldOf("copies_per_player").forGetter(DistributionConfig::copiesPerPlayer),
        Shop.CODEC.listOf()
            .validate(DistributionConfig::uniqueIds)
            .optionalFieldOf("shops", List.of())
            .forGetter(DistributionConfig::shops),
        Messages.CODEC.fieldOf("messages").forGetter(DistributionConfig::messages)
    ).apply(instance, DistributionConfig::new));

    private static DataResult<List<Shop>> uniqueIds(List<Shop> shops) {
        final var ids = new HashSet<String>();
        for (final var shop : shops) {
            if (!ids.add(shop.id())) {
                return DataResult.error(() -> "Shop ID used more than once: " + shop.id());
            }
        }
        return DataResult.success(shops);
    }

    /**
     * The shop with the ID, if there is one.
     */
    public Optional<Shop> shop(String id) {
        return shops.stream().filter(shop -> shop.id().equals(id)).findFirst();
    }

    /**
     * @param enabled Whether it's sent at all.
     * @param format  The message, with {@code ${title}} and {@code ${number}}.
     */
    public record Announcement(boolean enabled, TextTemplate format) {
        public static final Codec<Announcement> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.BOOL.fieldOf("enabled").forGetter(Announcement::enabled),
            TextTemplate.CODEC.fieldOf("format").forGetter(Announcement::format)
        ).apply(instance, Announcement::new));
    }

    /**
     * What players are told at lecterns and shops, above their hotbar.
     *
     * @param tookCopy         A player taking a copy of the latest issue, with {@code ${number}}.
     * @param outOfCopies      A player who's taken all their copies of the latest issue, with
     *                         {@code ${number}}.
     * @param newerIssue       A player taking a copy from a lectern that was opened before a newer
     *                         issue was published.
     * @param nothingPublished A player opening a lectern before any issues are published.
     * @param nothingForSale   A player opening a shop before any of its issues are published.
     */
    public record Messages(
        TextTemplate tookCopy,
        TextTemplate outOfCopies,
        TextTemplate newerIssue,
        TextTemplate nothingPublished,
        TextTemplate nothingForSale
    ) {
        public static final Codec<Messages> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            TextTemplate.CODEC.fieldOf("took_copy").forGetter(Messages::tookCopy),
            TextTemplate.CODEC.fieldOf("out_of_copies").forGetter(Messages::outOfCopies),
            TextTemplate.CODEC.fieldOf("newer_issue").forGetter(Messages::newerIssue),
            TextTemplate.CODEC.fieldOf("nothing_published").forGetter(Messages::nothingPublished),
            TextTemplate.CODEC.fieldOf("nothing_for_sale").forGetter(Messages::nothingForSale)
        ).apply(instance, Messages::new));
    }

    /**
     * A kind of villager that sells copies of issues.
     *
     * @param id         Identifies the shop, so it must be unique. Only a-z, 0-9, and _.
     * @param title      The shop's job name, e.g. Newsagent.
     * @param profession The Vanilla profession whose outfit its villagers wear.
     * @param issues     The issues it sells.
     * @param price      What its issues cost.
     */
    public record Shop(
        String id,
        TextTemplate title,
        Holder<VillagerProfession> profession,
        Issues issues,
        Price price
    ) {
        private static final Codec<String> ID_CODEC = Codec.STRING.validate(id -> {
            if (!id.matches("[a-z0-9_]+")) {
                return DataResult.error(() -> "Shop IDs can only use a-z, 0-9, and _: " + id);
            }
            return DataResult.success(id);
        });

        // A profession with an outfit, so not `none` or `nitwit`
        private static final Codec<Holder<VillagerProfession>> PROFESSION_CODEC = BuiltInRegistries.VILLAGER_PROFESSION
            .holderByNameCodec()
            .validate(profession -> {
                if (profession.is(VillagerProfession.NONE) || profession.is(VillagerProfession.NITWIT)) {
                    return DataResult.error(() -> "Shops need a profession with an outfit, not " + profession.getRegisteredName());
                }
                return DataResult.success(profession);
            });

        public static final Codec<Shop> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ID_CODEC.fieldOf("id").forGetter(Shop::id),
            TextTemplate.CODEC.fieldOf("title").forGetter(Shop::title),
            PROFESSION_CODEC.fieldOf("profession").forGetter(Shop::profession),
            Issues.CODEC.fieldOf("issues").forGetter(Shop::issues),
            Price.CODEC.fieldOf("price").forGetter(Shop::price)
        ).apply(instance, Shop::new));
    }

    /**
     * The issues a shop sells, counted back from the latest, where the latest is 0.
     *
     * @param newest The newest issue it sells.
     * @param oldest The oldest issue it sells.
     */
    public record Issues(int newest, int oldest) {
        // So a shop's trades are few enough to scroll through
        private static final int MAX_ISSUES = 30;

        public static final Codec<Issues> CODEC = RecordCodecBuilder.<Issues>create(instance -> instance.group(
            Codec.intRange(0, Integer.MAX_VALUE).fieldOf("newest").forGetter(Issues::newest),
            Codec.intRange(0, Integer.MAX_VALUE).fieldOf("oldest").forGetter(Issues::oldest)
        ).apply(instance, Issues::new)).validate(issues -> {
            if (issues.oldest() < issues.newest()) {
                return DataResult.error(() -> "A shop's oldest issue can't be newer than its newest: " + issues);
            }
            if (issues.oldest() - issues.newest() + 1 > MAX_ISSUES) {
                return DataResult.error(() -> "A shop can sell at most " + MAX_ISSUES + " issues: " + issues);
            }
            return DataResult.success(issues);
        });
    }

    /**
     * @param item     What issues are paid for with.
     * @param base     How many of the item the shop's newest issue costs.
     * @param perIssue How many more of the item each older issue costs.
     */
    public record Price(Holder<Item> item, int base, int perIssue) {
        public static final Codec<Price> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Item.CODEC.fieldOf("item").forGetter(Price::item),
            Codec.intRange(1, Integer.MAX_VALUE).fieldOf("base").forGetter(Price::base),
            Codec.intRange(0, Integer.MAX_VALUE).fieldOf("per_issue").forGetter(Price::perIssue)
        ).apply(instance, Price::new));

        /**
         * What an issue costs, given how many issues older it is than the shop's newest: one cost,
         * or two if it's more than a stack of the item. A trade can't ask for more than two
         * stacks, so that's the most anything costs.
         */
        public List<ItemCost> costs(int older) {
            final var stack = item.value().getDefaultMaxStackSize();
            final var total = (int) Math.min((long) base + (long) perIssue * older, 2L * stack);
            if (total <= stack) {
                return List.of(cost(total));
            }
            return List.of(cost(stack), cost(total - stack));
        }

        private ItemCost cost(int count) {
            return new ItemCost(item, count, DataComponentExactPredicate.EMPTY);
        }
    }
}
