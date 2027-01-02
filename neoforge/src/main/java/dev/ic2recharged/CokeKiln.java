package dev.ic2recharged;

import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import static dev.ic2recharged.Machine.*;

final class CokeKiln {
    private static final int PERIOD = 20;
    private static final int DURATION = 1800;
    private final MachineEntity be;
    int clock = ThreadLocalRandom.current().nextInt(PERIOD);
    int length;
    private Batch recipe;

    CokeKiln(MachineEntity be) { this.be = be; }

    private enum Batch {
        WOOD(250), COAL(500);

        final int amount;
        Batch(int amount) { this.amount = amount; }

        static Batch find(ItemStack stack) {
            if (stack.is(Items.COAL)) return COAL;
            return stack.is(ItemTags.LOGS) || stack.is(Materials.LOG.get().asItem()) ? WOOD : null;
        }
    }

    private MachineEntity part(BlockPos pos, Machine expected) {
        return be.getLevel().getBlockEntity(pos) instanceof MachineEntity tile && tile.machine == expected ? tile : null;
    }

    private boolean formed(BlockPos center) {
        var world = be.getLevel();
        var cursor = new BlockPos.MutableBlockPos();
        for (int y = -1; y <= 1; y++) {
            for (int x = -1; x <= 1; x++) {
                for (int z = -1; z <= 1; z++) {
                    cursor.setWithOffset(center, x, y, z);
                    if (!world.hasChunkAt(cursor)) return false;
                    if (x == 0 && z == 0) {
                        if (y == 0 && !world.getBlockState(cursor).is(Blocks.AIR)) return false;
                    } else if (cursor.equals(be.getBlockPos())) {
                        if (world.getBlockEntity(cursor) != be) return false;
                    } else if (!world.getBlockState(cursor).is(Materials.REFRACTORY.get())) return false;
                }
            }
        }
        return true;
    }

    boolean tick() {
        var state = be.getBlockState();
        if (clock++ % PERIOD != 0) return state.getValue(MachineBlock.LIT);
        var center = be.getBlockPos().relative(state.getValue(MachineBlock.FACING).getOpposite());
        var hatch = part(center.above(), COKE_KILN_HATCH);
        var grate = part(center.below(), COKE_KILN_GRATE);
        if (hatch == null || grate == null || !formed(center)) {
            be.progress = 0;
            return false;
        }
        var input = hatch.getItem(0);
        if (input.isEmpty()) return false;
        var next = Batch.find(input);
        // Only a nonempty, incompatible input invalidates the cached recipe.
        if (recipe != null && recipe != next) {
            be.progress = length = 0;
            be.setChanged();
        }
        recipe = next;
        if (recipe == null) return false;
        length = DURATION;
        var output = be.getItem(0);
        var result = new ItemStack(recipe == Batch.WOOD ? Items.CHARCOAL : Canning.item("coke"));
        if (!output.isEmpty() && (!ItemStack.isSameItemSameComponents(output, result)
                || output.getCount() >= output.getMaxStackSize())) return false;
        var tank = grate.logistics.tank;
        if (tank.getSpace() < recipe.amount) return false;
        if (be.progress < length) be.progress += PERIOD;
        if (be.progress >= length) {
            hatch.removeItem(0, 1);
            if (output.isEmpty()) be.setItem(0, result);
            else output.grow(1);
            tank.setFluid(new FluidStack(IndustrialFluids.Liquid.CREOSOTE.source.get(), tank.getFluidAmount() + recipe.amount));
            grate.setChanged();
            be.progress = 0;
        }
        return true;
    }

    static void animate(Level world, BlockPos pos, BlockState state, MachineEntity be) {
        if (!state.getValue(MachineBlock.LIT)) return;
        var random = world.random;
        if (random.nextInt(8) == 0) {
            Direction face = state.getValue(MachineBlock.FACING);
            double x = pos.getX() + 0.5 + face.getStepX() * 0.52;
            double y = pos.getY() + random.nextFloat() * 0.625;
            double z = pos.getZ() + 0.5 + face.getStepZ() * 0.52;
            double shift = random.nextFloat() * 0.625 - 0.3125;
            if (face.getAxis() == Direction.Axis.X) z += shift;
            else x += shift;
            world.addParticle(ParticleTypes.SMOKE, x, y, z, 0, 0, 0);
            world.addParticle(ParticleTypes.FLAME, x, y, z, 0, 0, 0);
        }
        if (random.nextDouble() < 0.1)
            world.playLocalSound(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                    SoundEvents.FURNACE_FIRE_CRACKLE, SoundSource.BLOCKS, 1, 1, false);
    }
}
