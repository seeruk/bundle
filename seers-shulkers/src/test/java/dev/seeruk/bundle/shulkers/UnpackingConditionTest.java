package dev.seeruk.bundle.shulkers;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.fabricmc.fabric.api.resource.conditions.v1.ResourceCondition;
import net.fabricmc.fabric.api.resource.conditions.v1.ResourceConditions;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertFalse;

public class UnpackingConditionTest {
    // The condition can only be registered once, so this only covers unpacking being turned off.
    // `UnpackingGameTest` covers it being turned on.

    @BeforeAll
    static void registerTurnedOff() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        UnpackingCondition.register(new ShulkersConfig.Unpacking(false));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "recipe/unpack_shulker_box.json",
        "advancement/recipes/misc/unpack_shulker_box.json",
    })
    void doesNotLoadWhenUnpackingIsTurnedOff(String path) throws IOException {
        assertFalse(conditions(path).test(null));
    }

    // The load conditions of one of the mod's data files
    private static ResourceCondition conditions(String path) throws IOException {
        final var resource = "/data/" + SeersShulkers.MOD_ID + "/" + path;
        try (var in = UnpackingConditionTest.class.getResourceAsStream(resource);
             var reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            final var conditions = JsonParser.parseReader(reader).getAsJsonObject().get(ResourceConditions.CONDITIONS_KEY);
            return ResourceCondition.CONDITION_CODEC.parse(JsonOps.INSTANCE, conditions).getOrThrow();
        }
    }
}
