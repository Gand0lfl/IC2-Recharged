package dev.ic2recharged;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.*;
import net.minecraft.world.level.levelgen.feature.configurations.*;
import net.minecraft.world.level.levelgen.structure.templatesystem.TagMatchTest;

final class IndustrialFeature extends Feature<NoneFeatureConfiguration> {
    private final boolean trees;

    IndustrialFeature(boolean trees) {
        super(NoneFeatureConfiguration.CODEC);
        this.trees = trees;
    }

    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        if (trees) return grove(ctx.level(), ctx.origin());
        boolean placed = false;
        for (Ore ore : Ore.values()) {
            var config = vein(ore);
            var random = ctx.random();
            int base = ctx.level().getSeaLevel() + 1;
            int attempts = ore.attempts(base, random.nextGaussian());
            for (int i = 0; i < attempts; i++) {
                var pos = ctx.origin().offset(random.nextInt(16), 0, random.nextInt(16))
                        .atY(random.nextInt(ore.ceiling(base)));
                placed |= Feature.ORE.place(config, ctx.level(), ctx.chunkGenerator(), random, pos);
            }
        }
        return placed;
    }

    static OreConfiguration vein(Ore ore) {
        var state = Materials.ROCKS.get(ore.id).get().defaultBlockState();
        return new OreConfiguration(new TagMatchTest(BlockTags.STONE_ORE_REPLACEABLES), state, ore.size);
    }

    // Ic2WorldDecorator gives rubber trees their own java.util.Random stream per chunk.
    static RandomSource treeRandom(long seed, int chunkX, int chunkZ) {
        var random = RandomSource.create(seed);
        long xSeed = random.nextLong() >> 3;
        long zSeed = random.nextLong() >> 3;
        random.setSeed((xSeed * chunkX + zSeed * chunkZ) ^ seed);
        random.setSeed(random.nextLong());
        return random;
    }

    private static boolean grove(WorldGenLevel level, BlockPos origin) {
        var random = treeRandom(level.getSeed(), origin.getX() >> 4, origin.getZ() >> 4);
        int score = 0;
        for (int i = 0; i < 4; i++) {
            var sample = origin.offset(8 + (i % 2) * 15, 0, 8 + (i / 2) * 15).atY(level.getSeaLevel());
            var biome = level.getBiome(sample);
            if (biome.is(Biomes.SWAMP) || biome.is(Biomes.MANGROVE_SWAMP)) score += random.nextInt(10) + 5;
            if (biome.is(BiomeTags.IS_FOREST) || biome.is(BiomeTags.IS_JUNGLE)) score += random.nextInt(5) + 1;
        }
        int tries = score / 2;
        if (tries == 0 || random.nextInt(100) >= tries) return false;
        boolean placed = false;
        for (int i = 0; i < tries; i++) {
            var xz = origin.offset(8 + random.nextInt(16), 0, 8 + random.nextInt(16));
            var pos = level.getHeightmapPos(Heightmap.Types.WORLD_SURFACE_WG, xz);
            if (RubberTree.grow(level, pos, random)) placed = true;
            else tries -= 3;
        }
        return placed;
    }
}
