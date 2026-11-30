package dev.seeruk.bundle.digest;

import com.mojang.serialization.DataResult;
import com.mojang.serialization.JavaOps;
import dev.seeruk.bundle.core.config.DistConfigs;
import dev.seeruk.bundle.digest.DistributionConfig.Issues;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class DistributionConfigTest {
    private static final Map<String, Object> SHOP = Map.of(
        "id", "newsie",
        "title", "Newsagent",
        "profession", "librarian",
        "issues", Map.of("newest", 0, "oldest", 3),
        "price", Map.of("item", "minecraft:emerald", "base", 1, "per_issue", 2)
    );

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    // The shop with the given setting replacing its own
    private static Map<String, Object> shop(String setting, Object value) {
        final var shop = new HashMap<>(SHOP);
        shop.put(setting, value);
        return shop;
    }

    // A config with everything it needs, with the given settings replacing those
    private static DataResult<DistributionConfig> parse(Map<String, Object> settings) {
        final var config = new HashMap<String, Object>(Map.of(
            "announcement", Map.of("enabled", true, "format", "${title} #${number} is out"),
            "copies_per_player", 1,
            "messages", Map.of(
                "took_copy", "Took #${number}",
                "out_of_copies", "Out of copies of #${number}",
                "newer_issue", "There's a newer issue",
                "nothing_published", "Nothing published",
                "nothing_for_sale", "Nothing for sale"
            )
        ));
        config.putAll(settings);
        return DistributionConfig.CODEC.parse(JavaOps.INSTANCE, config);
    }

    @Test
    void readsTheShippedConfig() {
        assertDoesNotThrow(() -> DistConfigs.read(
            SeersDigest.MOD_ID,
            DistributionConfig.FILE,
            DistributionConfig.CODEC
        ));
    }

    @Test
    void readsShops() {
        final var shop = parse(Map.of("shops", List.of(SHOP))).getOrThrow().shop("newsie").orElseThrow();

        assertEquals("Newsagent", shop.title().template());
        assertTrue(shop.profession().is(VillagerProfession.LIBRARIAN));
        assertEquals(new Issues(0, 3), shop.issues());
        assertEquals(2, shop.price().perIssue());
    }

    @Test
    void refusesShopsInOutfitsThatDoNotExistOrThatHaveNone() {
        assertTrue(parse(Map.of("shops", List.of(shop("profession", "newsagent")))).isError());
        assertTrue(parse(Map.of("shops", List.of(shop("profession", "none")))).isError());
        assertTrue(parse(Map.of("shops", List.of(shop("profession", "nitwit")))).isError());
    }

    @Test
    void refusesShopsSellingRangesBackwardsOrTooWide() {
        assertTrue(parse(Map.of("shops", List.of(shop("issues", Map.of("newest", 3, "oldest", 0))))).isError());
        assertTrue(parse(Map.of("shops", List.of(shop("issues", Map.of("newest", 0, "oldest", 29))))).isSuccess());
        assertTrue(parse(Map.of("shops", List.of(shop("issues", Map.of("newest", 0, "oldest", 30))))).isError());
    }

    @Test
    void refusesShopsGivingIssuesAway() {
        final var free = Map.of("item", "minecraft:emerald", "base", 0, "per_issue", 1);

        assertTrue(parse(Map.of("shops", List.of(shop("price", free)))).isError());
    }

    @Test
    void refusesShopIdsUsedMoreThanOnce() {
        assertTrue(parse(Map.of("shops", List.of(SHOP, SHOP))).isError());
    }

    @Test
    void refusesCopiesBelowZero() {
        assertTrue(parse(Map.of("copies_per_player", 0)).isSuccess());
        assertTrue(parse(Map.of("copies_per_player", -1)).isError());
    }
}
