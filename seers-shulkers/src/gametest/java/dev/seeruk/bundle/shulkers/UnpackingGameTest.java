package dev.seeruk.bundle.shulkers;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.SeededContainerLoot;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;

import java.util.List;
import java.util.Optional;

import static dev.seeruk.bundle.shulkers.SeersShulkers.id;

public class UnpackingGameTest {
    private static final ResourceKey<Recipe<?>> UNPACK = ResourceKey.create(Registries.RECIPE, id("unpack_shulker_box"));

    @GameTest
    public void unpacksAnEmptyShulkerBoxIntoTwoShells(GameTestHelper helper) {
        final var result = unpack(helper, new ItemStack(Items.SHULKER_BOX));

        helper.assertTrue(result.isPresent(), "An empty box should unpack");
        helper.assertTrue(result.get().is(Items.SHULKER_SHELL), "It should unpack into shulker shells");
        helper.assertValueEqual(result.get().getCount(), 2, "shells");
        helper.succeed();
    }

    @GameTest
    public void unpacksADyedShulkerBox(GameTestHelper helper) {
        final var result = unpack(helper, new ItemStack(Items.DYED_SHULKER_BOX.red()));

        helper.assertTrue(result.isPresent(), "A dyed box should unpack");
        helper.succeed();
    }

    @GameTest
    public void unpacksANamedShulkerBox(GameTestHelper helper) {
        final var box = new ItemStack(Items.SHULKER_BOX);
        box.set(DataComponents.CUSTOM_NAME, Component.literal("Spares"));

        helper.assertTrue(unpack(helper, box).isPresent(), "A named box should unpack");
        helper.succeed();
    }

    @GameTest
    public void unpacksABoxThatWasEmptiedBeforeItWasBroken(GameTestHelper helper) {
        final var pos = new BlockPos(0, 1, 0);
        helper.setBlock(pos, Blocks.SHULKER_BOX);
        final var blockEntity = (ShulkerBoxBlockEntity) helper.getBlockEntity(pos, ShulkerBoxBlockEntity.class);
        blockEntity.setItem(0, new ItemStack(Items.DIAMOND));
        blockEntity.removeItemNoUpdate(0);

        final var drops = Block.getDrops(
            helper.getBlockState(pos),
            helper.getLevel(),
            helper.absolutePos(pos),
            blockEntity,
            null,
            ItemStack.EMPTY
        );

        helper.assertValueEqual(drops.size(), 1, "drops");
        helper.assertTrue(unpack(helper, drops.getFirst()).isPresent(), "A box that's been emptied should unpack");
        helper.succeed();
    }

    @GameTest
    public void doesNotUnpackABoxWithAnythingInIt(GameTestHelper helper) {
        final var box = new ItemStack(Items.SHULKER_BOX);
        box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(Items.DIAMOND))));

        helper.assertTrue(unpack(helper, box).isEmpty(), "A box with items in it shouldn't unpack");
        helper.succeed();
    }

    @GameTest
    public void doesNotUnpackABoxWithLootThatHasNotBeenRolled(GameTestHelper helper) {
        final var box = new ItemStack(Items.SHULKER_BOX);
        box.set(DataComponents.CONTAINER_LOOT, new SeededContainerLoot(BuiltInLootTables.SIMPLE_DUNGEON, 0));

        helper.assertTrue(unpack(helper, box).isEmpty(), "A box with loot in it shouldn't unpack");
        helper.succeed();
    }

    @GameTest
    public void loadsTheAdvancementThatGivesTheRecipe(GameTestHelper helper) {
        final var advancement = helper.getLevel().getServer().getAdvancements()
            .get(id("recipes/misc/unpack_shulker_box"));

        helper.assertTrue(advancement != null, "The recipe's advancement should be loaded");
        helper.assertTrue(
            advancement.value().rewards().recipes().contains(UNPACK),
            "The advancement should give the recipe"
        );
        helper.succeed();
    }

    // What unpacking the box in a crafting grid makes, if it can be unpacked
    private static Optional<ItemStack> unpack(GameTestHelper helper, ItemStack box) {
        final var level = helper.getLevel();
        final var input = CraftingInput.of(1, 1, List.of(box));
        return level.getServer().getRecipeManager()
            .getRecipeFor(RecipeType.CRAFTING, input, level)
            .filter(recipe -> recipe.id().equals(UNPACK))
            .map(recipe -> recipe.value().assemble(input));
    }
}
