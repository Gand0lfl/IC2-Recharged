package dev.ic2recharged;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import java.util.List;
import java.util.EnumSet;

@GameTestHolder(IC2Port.MOD_ID)
@PrefixGameTestTemplate(false)
public class MaterialGameTests {
    private static ItemStack stack(String name) {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(IC2Port.MOD_ID, name)));
    }

    @GameTest(template = "grove")
    public static void treeCycle(GameTestHelper test) {
        var world = test.getLevel();
        var base = test.absolutePos(new BlockPos(4, 2, 4));
        world.setBlockAndUpdate(base.below(), Blocks.DIRT.defaultBlockState());
        var sapling = Materials.SAPLING.get();
        world.setBlockAndUpdate(base, sapling.defaultBlockState());
        var rng = RandomSource.create(42);
        sapling.performBonemeal(world, rng, base, world.getBlockState(base));
        var log = Materials.LOG.get();
        test.assertTrue(world.getBlockState(base).is(log), "No rubber log");
        test.assertTrue(world.getBlockState(base.above(3).east()).is(Materials.LEAVES.get()), "No canopy");
        world.setBlockAndUpdate(base, log.defaultBlockState().setValue(RubberTree.SPOT, 1));
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        var tap = stack("treetap");
        player.setItemInHand(InteractionHand.MAIN_HAND, tap);
        var hit = new BlockHitResult(Vec3.atCenterOf(base), Direction.SOUTH, base, false);
        tap.getItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        test.assertTrue(tap.getDamageValue() == 1 && world.getBlockState(base).getValue(RubberTree.SPOT) == 5, "Tap failed");
        for (int i = 0; i < 100; i++) log.randomTick(world.getBlockState(base), world, base, rng);
        test.assertTrue(world.getBlockState(base).getValue(RubberTree.SPOT) == 1, "Spot did not refill");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void oreVeins(GameTestHelper test) {
        var world = test.getLevel();
        var center = test.absolutePos(new BlockPos(4, 6, 4));
        // A GameTest runs on fully generated chunks, after the generation heightmaps are discarded.
        for (int x : new int[]{-3, 3}) {
            for (int z : new int[]{-3, 3}) {
                Heightmap.primeHeightmaps(world.getChunk(center.offset(x, 0, z)),
                        EnumSet.of(Heightmap.Types.OCEAN_FLOOR_WG));
            }
        }
        var rng = RandomSource.create(100);
        for (var ore : Ore.values()) {
            for (var p : BlockPos.betweenClosed(center.offset(-3,-4,-3), center.offset(3,2,3)))
                world.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
            var config = IndustrialFeature.vein(ore);
            boolean placed = false;
            for (int attempt = 0; attempt < 100 && !placed; attempt++)
                placed = Feature.ORE.place(config, world, world.getChunkSource().getGenerator(), rng, center);
            test.assertTrue(placed, "No vein for " + ore);
        }
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void recipeInputs(GameTestHelper test) {
        var recipes = test.getLevel().getRecipeManager().getRecipes().stream()
                .filter(r -> r.id().getNamespace().equals(IC2Port.MOD_ID)).toList();
        test.assertTrue(recipes.size() >= 145, "Material recipes not loaded: " + recipes.size());
        for (var r : recipes)
            test.assertTrue(!r.value().isIncomplete(), "Missing ingredients for " + r.id());
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void biomeFeatures(GameTestHelper test) {
        var access = test.getLevel().registryAccess();
        var biomes = access.registryOrThrow(Registries.BIOME);
        var placed = access.registryOrThrow(Registries.PLACED_FEATURE);
        var forest = biomes.getHolderOrThrow(Biomes.FOREST).value().getGenerationSettings();
        var nether = biomes.getHolderOrThrow(Biomes.NETHER_WASTES).value().getGenerationSettings();
        for (String id : List.of("ores", "rubber_trees")) {
            var feature = placed.get(ResourceLocation.fromNamespaceAndPath(IC2Port.MOD_ID, id));
            test.assertTrue(feature != null && forest.hasFeature(feature), "Missing feature " + id);
            test.assertTrue(!nether.hasFeature(feature), "Unexpected Nether feature " + id);
        }
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void vanillaCopper(GameTestHelper test) {
        var world = test.getLevel();
        var input = CraftingInput.of(2, 1, List.of(new ItemStack(Items.COPPER_INGOT), stack("forge_hammer")));
        var recipe = world.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, world).orElseThrow().value();
        test.assertTrue(recipe.assemble(input, world.registryAccess()).is(stack("copper_plate").getItem()), "Wrong plate");
        test.assertTrue(recipe.getRemainingItems(input).get(1).getDamageValue() == 1, "Hammer durability");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void rubberTreeProfiles(GameTestHelper test) {
        var world = test.getLevel();
        var base = test.absolutePos(new BlockPos(4, 2, 4));
        world.setBlockAndUpdate(base.below(), Blocks.DIRT.defaultBlockState());
        var heights = new int[9];
        var crowns = new java.util.HashSet<Long>();
        long signature = 0;
        // Golden sample from WorldGenRubTree.grow (2.8.222), on unobstructed dirt.
        // Each layer is scanned in X/Z order. Air=0, plain trunk=1, wet sides=2..5, leaves=6.
        for (int seed = 0; seed < 64; seed++) {
            var rng = RandomSource.create(seed);
            if ((seed & 1) == 0) {
                var sapling = Materials.SAPLING.get();
                world.setBlockAndUpdate(base, sapling.defaultBlockState());
                sapling.performBonemeal(world, rng, base, world.getBlockState(base));
            } else test.assertTrue(RubberTree.grow(world, base, rng), "Tree failed at seed " + seed);
            int height = 0;
            long shape = 0;
            for (int y = 0; y < 12; y++) for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
                var at = base.offset(x, y, z);
                var state = world.getBlockState(at);
                int value = 0;
                if (state.is(Materials.LOG.get())) {
                    height++;
                    value = 1 + state.getValue(RubberTree.SPOT);
                } else if (state.is(Materials.LEAVES.get())) value = 6;
                signature = signature * 31 + value;
                shape = shape * 31 + (value == 6 ? 1 : 0);
                if (value != 0) world.setBlock(at, Blocks.AIR.defaultBlockState(), 2);
            }
            heights[height]++;
            crowns.add(shape);
        }
        test.assertTrue(java.util.Arrays.equals(heights, new int[]{0,0,0,0,12,14,14,12,12}), "Trunk height distribution");
        test.assertTrue(crowns.size() == 64, "Repeated canopy");
        test.assertTrue(signature == 146607039186414466L, "Tree shapes or resin directions changed: " + signature);
        test.succeed();
    }
}
