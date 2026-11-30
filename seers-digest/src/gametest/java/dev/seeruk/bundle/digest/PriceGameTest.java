package dev.seeruk.bundle.digest;

import dev.seeruk.bundle.digest.DistributionConfig.Price;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;

import java.util.List;

public class PriceGameTest {
    // GameTests, as an item's stack size is only known once the game's loaded its data

    // Each cost's count
    private static List<Integer> counts(Price price, int older) {
        return price.costs(older).stream().map(ItemCost::count).toList();
    }

    private static Price emeralds(int base, int perIssue) {
        return new Price(BuiltInRegistries.ITEM.wrapAsHolder(Items.EMERALD), base, perIssue);
    }

    @GameTest
    public void chargesTheBaseForTheNewestIssue(GameTestHelper helper) {
        helper.assertValueEqual(counts(emeralds(3, 2), 0), List.of(3), "counts");
        helper.succeed();
    }

    @GameTest
    public void chargesMoreForEachOlderIssue(GameTestHelper helper) {
        helper.assertValueEqual(counts(emeralds(3, 2), 3), List.of(9), "counts");
        helper.succeed();
    }

    @GameTest
    public void splitsPricesOverAStackIntoTwoCosts(GameTestHelper helper) {
        helper.assertValueEqual(counts(emeralds(60, 10), 1), List.of(64, 6), "counts");
        helper.succeed();
    }

    @GameTest
    public void chargesNoMoreThanTwoStacks(GameTestHelper helper) {
        helper.assertValueEqual(counts(emeralds(100, 100), 5), List.of(64, 64), "counts");
        helper.succeed();
    }
}
