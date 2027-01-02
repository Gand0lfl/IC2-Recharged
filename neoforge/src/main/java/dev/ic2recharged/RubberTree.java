package dev.ic2recharged;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.grower.TreeGrower;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

final class RubberTree {
    // 0 = plain, 1..4 = wet, 5..8 = dry. Sides follow Direction.get2DDataValue().
    static final IntegerProperty SPOT = IntegerProperty.create("spot", 0, 8);

    static final class Log extends RotatedPillarBlock {
        Log() {
            super(BlockBehaviour.Properties.ofFullCopy(Blocks.JUNGLE_LOG).strength(1).randomTicks());
            registerDefaultState(defaultBlockState().setValue(SPOT, 0));
        }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(SPOT);
        }

        @Override protected boolean isRandomlyTicking(BlockState state) { return state.getValue(SPOT) > 4; }

        @Override protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            int spot = state.getValue(SPOT);
            if (spot > 4 && random.nextInt(7) == 0)
                level.setBlockAndUpdate(pos, state.setValue(SPOT, spot - 4));
        }
    }

    static final class Sapling extends SaplingBlock {
        Sapling() { super(TreeGrower.OAK, BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_SAPLING)); }

        @Override protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            if (!state.canSurvive(level, pos)) {
                level.destroyBlock(pos, true);
                return;
            }
            if (level.getMaxLocalRawBrightness(pos.above()) >= 9 && random.nextInt(30) == 0)
                advanceTree(level, pos, state, random);
        }

        @Override public boolean isBonemealSuccess(Level level, RandomSource random, BlockPos pos, BlockState state) {
            return true;
        }

        @Override public void advanceTree(ServerLevel level, BlockPos pos, BlockState state, RandomSource random) {
            grow(level, pos, random);
        }
    }

    static boolean grow(LevelAccessor level, BlockPos base, RandomSource random) {
        if (!Materials.SAPLING.get().defaultBlockState().canSurvive(level, base)) return false;
        if (!level.isEmptyBlock(base) && !level.getBlockState(base).is(Materials.SAPLING.get())) return false;
        int space = 1;
        while (space < 8 && !level.isOutsideBuildHeight(base.above(space)) && level.isEmptyBlock(base.above(space))) space++;
        if (space < 2) return false;
        // WorldGenRubTree.grow: reduce the available height once, then draw resin and
        // leaves in layer order. The crown loop below draws again on each condition check.
        int height = space - random.nextInt(space / 2 + 1);
        int chance = 25;
        for (int y = 0; y < height; y++) {
            var trunk = base.above(y);
            var log = Materials.LOG.get().defaultBlockState();
            if (random.nextInt(100) <= chance) {
                log = log.setValue(SPOT, random.nextInt(4) + 1);
                chance -= 10;
            }
            level.setBlock(trunk, log, Block.UPDATE_CLIENTS);
            if (height >= 4 && y < (height < 7 ? 2 : 3)) continue;
            for (int x = -2; x <= 2; x++) {
                for (int z = -2; z <= 2; z++) {
                    int radius = Math.max(Math.abs(x), Math.abs(z));
                    int distance = Math.abs(x) + Math.abs(z);
                    if (distance == 0 || distance == 4) continue;
                    if (radius == 2 && random.nextInt(Math.max(1, y + 4 - height)) != 0) continue;
                    leaf(level, trunk.offset(x, 0, z), distance);
                }
            }
        }
        for (int i = 0; i <= height / 4 + random.nextInt(2); i++) leaf(level, base.above(height + i), i + 1);
        return true;
    }

    private static void leaf(LevelAccessor level, BlockPos pos, int distance) {
        if (!level.isOutsideBuildHeight(pos) && level.isEmptyBlock(pos)) {
            var state = Materials.LEAVES.get().defaultBlockState().setValue(LeavesBlock.DISTANCE, distance);
            level.setBlock(pos, state, Block.UPDATE_CLIENTS);
        }
    }

    static final class Tap extends Item {
        Tap() { super(new Item.Properties().durability(16)); }

        @Override public InteractionResult useOn(UseOnContext ctx) {
            var result = extract(ctx);
            if (result == InteractionResult.CONSUME && ctx.getPlayer() != null)
                ctx.getItemInHand().hurtAndBreak(1, ctx.getPlayer(), LivingEntity.getSlotForHand(ctx.getHand()));
            return result;
        }

        static InteractionResult extract(UseOnContext ctx) {
            var level = ctx.getLevel();
            var pos = ctx.getClickedPos();
            var side = ctx.getClickedFace();
            var state = level.getBlockState(pos);
            if (!state.is(Materials.LOG.get())) return InteractionResult.PASS;
            int spot = state.getValue(SPOT);
            if (spot == 0 || (spot - 1) % 4 != side.get2DDataValue()) return InteractionResult.FAIL;
            if (level.isClientSide()) return InteractionResult.SUCCESS;
            int amount;
            if (spot <= 4) {
                level.setBlockAndUpdate(pos, state.setValue(SPOT, spot + 4));
                amount = 1 + level.random.nextInt(3);
            } else {
                if (level.random.nextInt(5) == 0) level.setBlockAndUpdate(pos, state.setValue(SPOT, 0));
                if (level.random.nextInt(5) != 0) return InteractionResult.FAIL;
                amount = 2;
            }
            Block.popResourceFromFace(level, pos, side, new ItemStack(Materials.RESIN.get(), amount));
            level.playSound(null, pos, Materials.TAP_SOUND.get(), SoundSource.BLOCKS, 1, 1);
            return InteractionResult.CONSUME;
        }
    }
}
