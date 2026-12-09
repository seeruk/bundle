package dev.seeruk.bundle.digest.shop;

import dev.seeruk.bundle.digest.Archive;
import dev.seeruk.bundle.digest.book.DigestBooks;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

import java.util.List;
import java.util.Optional;

import static dev.seeruk.bundle.digest.DigestFixtures.VILLAGER;
import static dev.seeruk.bundle.digest.DigestFixtures.forgetBook;
import static dev.seeruk.bundle.digest.DigestFixtures.playerFacingVillager;
import static dev.seeruk.bundle.digest.DigestFixtures.publish;
import static dev.seeruk.bundle.digest.DigestFixtures.shop;
import static dev.seeruk.bundle.digest.DigestFixtures.shops;
import static dev.seeruk.bundle.digest.DigestFixtures.villager;

public class DigestShopsGameTest {
    // The archive is shared by every test, so each test publishes its own issues, and only opens
    // shops straight after, before another test can publish more. The test shop sells the latest 2
    // issues, so a test that publishes 2 knows what it'll offer.

    // Makes the villager in front of the player the test shop's
    private static void addShop(ServerPlayer player) {
        DigestShops.add(player, shops(shop(0, 1)), "test");
    }

    private static boolean isProfession(Villager villager, ResourceKey<VillagerProfession> profession) {
        return villager.getVillagerData().profession().is(profession);
    }

    @GameTest
    public void addingAShopDressesTheVillagerForIt(GameTestHelper helper) {
        final var villager = villager(helper);
        final var player = playerFacingVillager(helper);
        final var shops = shops(shop(0, 1));

        helper.assertTrue(DigestShops.add(player, shops, "test") instanceof AddResult.Added, "Villager wasn't added");
        helper.assertTrue(isProfession(villager, VillagerProfession.LIBRARIAN), "Villager isn't a librarian");
        helper.assertTrue(DigestShops.shop(villager, shops).isPresent(), "Villager isn't the shop's");
        helper.succeed();
    }

    @GameTest(maxTicks = 400)
    public void shopVillagersKeepTheirOutfitWithoutAWorkstation(GameTestHelper helper) {
        // Both are librarians with no lectern, but only the shop's has experience
        final var shopVillager = helper.spawn(EntityTypes.VILLAGER, VILLAGER);
        final var player = playerFacingVillager(helper);
        addShop(player);
        final var ordinary = helper.spawn(EntityTypes.VILLAGER, VILLAGER.east(2));
        ordinary.setVillagerData(ordinary.getVillagerData().withProfession(shopVillager.getVillagerData().profession()));

        // Once Vanilla's taken the ordinary villager's job, the shop's villager has had the same
        // chance to lose its own
        helper.succeedWhen(() -> {
            helper.assertTrue(isProfession(ordinary, VillagerProfession.NONE), "Ordinary villager kept its job");
            helper.assertTrue(isProfession(shopVillager, VillagerProfession.LIBRARIAN), "Shop villager lost its job");
        });
    }

    @GameTest
    public void addingAShopRefusesBabies(GameTestHelper helper) {
        final var villager = villager(helper);
        villager.setBaby(true);
        final var player = playerFacingVillager(helper);

        helper.assertTrue(
            DigestShops.add(player, shops(shop(0, 1)), "test") instanceof AddResult.Baby,
            "Baby was added"
        );
        helper.succeed();
    }

    @GameTest
    public void addingAShopRefusesWanderingTraders(GameTestHelper helper) {
        helper.spawn(EntityTypes.WANDERING_TRADER, VILLAGER).setNoAi(true);
        final var player = playerFacingVillager(helper);

        helper.assertTrue(
            DigestShops.add(player, shops(shop(0, 1)), "test") instanceof AddResult.NotLookingAtVillager,
            "Wandering trader was added"
        );
        helper.succeed();
    }

    @GameTest
    public void openingAShopOffersEachIssueInItsRangeNewestFirstPricedByAge(GameTestHelper helper) {
        final var villager = villager(helper);
        final var player = playerFacingVillager(helper);
        addShop(player);
        publish(helper, player);
        final var older = publish(helper, player);
        final var newer = publish(helper, player);

        DigestShops.open(player, villager, shop(0, 1), shops(shop(0, 1)));

        helper.assertTrue(player.containerMenu instanceof MerchantMenu, "Trading screen didn't open");
        final var offers = villager.getOffers();
        helper.assertValueEqual(
            offers.stream().map(offer -> DigestBooks.issueOf(offer.getResult())).toList(),
            List.of(Optional.of(newer), Optional.of(older)),
            "issues"
        );
        helper.assertValueEqual(
            offers.stream().map(offer -> offer.getBaseCostA().getCount()).toList(),
            List.of(1, 2),
            "prices"
        );
        helper.assertValueEqual(
            offers.getFirst().getResult().get(DataComponents.WRITTEN_BOOK_CONTENT).pages().size(),
            0,
            "pages in a trade's book"
        );
        helper.succeed();
    }

    @GameTest
    public void buyingAnIssueGivesItsPublishedBook(GameTestHelper helper) {
        final var villager = villager(helper);
        final var player = playerFacingVillager(helper);
        addShop(player);
        final var number = publish(helper, player);

        DigestShops.open(player, villager, shop(0, 1), shops(shop(0, 1)));
        final var menu = (MerchantMenu) player.containerMenu;
        menu.getSlot(0).set(new ItemStack(Items.EMERALD));

        // The tests' book config isn't the server's, so a match shows it wasn't laid out again
        final var content = menu.getSlot(2).getItem().get(DataComponents.WRITTEN_BOOK_CONTENT);
        helper.assertValueEqual(Optional.ofNullable(content), Archive.book(helper.getLevel().getServer(), number), "book");
        helper.succeed();
    }

    @GameTest
    public void shopsOpenWhenUsedLikeVanillaVillagersTrade(GameTestHelper helper) {
        final var villager = villager(helper);
        final var namedTag = new ItemStack(Items.NAME_TAG);
        namedTag.set(DataComponents.CUSTOM_NAME, Component.literal("Paperboy"));

        helper.assertTrue(DigestShops.opensWhenUsed(villager, ItemStack.EMPTY), "Didn't open with an empty hand");
        helper.assertTrue(DigestShops.opensWhenUsed(villager, new ItemStack(Items.EMERALD)), "Didn't open with an item");
        helper.assertTrue(
            DigestShops.opensWhenUsed(villager, new ItemStack(Items.NAME_TAG)),
            "Didn't open with a blank name tag"
        );
        helper.assertFalse(DigestShops.opensWhenUsed(villager, namedTag), "Opened with a named name tag");
        helper.assertFalse(
            DigestShops.opensWhenUsed(villager, new ItemStack(Items.VILLAGER_SPAWN_EGG)),
            "Opened with a villager spawn egg"
        );

        helper.setBlock(VILLAGER, Blocks.STRAW_BED);
        villager.startSleeping(villager.blockPosition());
        helper.assertFalse(DigestShops.opensWhenUsed(villager, ItemStack.EMPTY), "Opened while sleeping");
        helper.succeed();
    }

    @GameTest
    public void openingAShopWithNothingInRangeOpensNothing(GameTestHelper helper) {
        final var villager = villager(helper);
        final var player = playerFacingVillager(helper);
        addShop(player);

        // Far more issues back than there are
        DigestShops.open(player, villager, shop(10_000, 10_000), shops(shop(10_000, 10_000)));

        helper.assertTrue(player.containerMenu == player.inventoryMenu, "Trading screen opened");
        helper.succeed();
    }

    @GameTest
    public void removingAShopLeavesTheVillagerJobless(GameTestHelper helper) {
        final var villager = villager(helper);
        final var player = playerFacingVillager(helper);
        addShop(player);

        helper.assertTrue(DigestShops.remove(player) instanceof RemoveResult.Removed, "Shop wasn't removed");
        helper.assertTrue(isProfession(villager, VillagerProfession.NONE), "Villager still has a job");
        helper.assertTrue(DigestShops.shop(villager, shops(shop(0, 1))).isEmpty(), "Villager is still a shop's");
        helper.succeed();
    }

    @GameTest
    public void shopVillagersWhoseShopIsGoneAreLeftJobless(GameTestHelper helper) {
        final var villager = villager(helper);
        final var player = playerFacingVillager(helper);
        addShop(player);

        DigestShops.makeJoblessIfShopGone(villager, shops());

        helper.assertTrue(isProfession(villager, VillagerProfession.NONE), "Villager still has a job");
        helper.assertTrue(DigestShops.shop(villager, shops(shop(0, 1))).isEmpty(), "Villager is still a shop's");
        helper.succeed();
    }

    @GameTest
    public void issuesWhoseBookIsMissingCantBeBought(GameTestHelper helper) {
        final var villager = villager(helper);
        final var player = playerFacingVillager(helper);
        addShop(player);
        forgetBook(helper, publish(helper, player));

        DigestShops.open(player, villager, shop(0, 1), shops(shop(0, 1)));
        final var menu = (MerchantMenu) player.containerMenu;
        menu.getSlot(0).set(new ItemStack(Items.EMERALD));

        helper.assertTrue(menu.getSlot(2).getItem().isEmpty(), "A book with no pages was for sale");
        helper.succeed();
    }
}
