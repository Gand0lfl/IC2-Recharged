package dev.ic2recharged;

import java.util.HashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

final class Pump {
    private static final Direction[] SIDE = {Direction.WEST, Direction.SOUTH, Direction.NORTH, Direction.EAST};
    private static final Direction[] UPPER = {Direction.EAST, Direction.WEST, Direction.SOUTH, Direction.NORTH};

    static boolean tick(MachineEntity be, FluidTank tank, Direction face) {
        var rates = be.rates;
        var probe = extract(be, tank, face, true);
        if (probe.isEmpty() || !tank.isEmpty() && !FluidStack.isSameFluidSameComponents(probe, tank.getFluid())
                || be.energy < rates.demand() * rates.ticks()) return false;
        if (be.progress < rates.ticks()) {
            be.progress++;
            be.energy -= rates.demand();
        } else {
            be.progress = 0;
            var fluid = extract(be, tank, face, false);
            if (!fluid.isEmpty() && (tank.isEmpty() || FluidStack.isSameFluidSameComponents(fluid, tank.getFluid())))
                tank.setFluid(fluid.copyWithAmount(fluid.getAmount() + tank.getFluidAmount()));
        }
        return true;
    }

    private static FluidStack extract(MachineEntity be, FluidTank tank, Direction face, boolean simulate) {
        var world = be.getLevel();
        var pos = be.getBlockPos().relative(face);
        if (tank.getSpace() == 0 || !world.hasChunkAt(pos)) return FluidStack.EMPTY;
        var source = world.getCapability(Capabilities.FluidHandler.BLOCK, pos, face.getOpposite());
        if (source != null) return source.drain(Math.min(1000, tank.getSpace()), simulate ? SIMULATE : EXECUTE);
        if (tank.getSpace() < 1000) return FluidStack.EMPTY;
        var found = search(world, pos);
        if (found == null) return FluidStack.EMPTY;
        var fluid = new FluidStack(world.getFluidState(found).getType(), 1000);
        if (!simulate && !world.setBlockAndUpdate(found, Blocks.AIR.defaultBlockState())) return FluidStack.EMPTY;
        return fluid;
    }

    private static int decay(Level world, BlockPos pos) {
        if (!world.hasChunkAt(pos)) return -1;
        var state = world.getBlockState(pos);
        return state.getBlock() instanceof LiquidBlock ? state.getValue(LiquidBlock.LEVEL) : -1;
    }

    // PumpUtil.searchFluidSource checks the upper cross before following the gradient.
    static BlockPos search(Level world, BlockPos pos) {
        climb: for (int i = 0; i < 64; i++) {
            var up = pos.above();
            if (decay(world, up) >= 0) { pos = up; continue; }
            for (var dir : UPPER) {
                var next = up.relative(dir);
                if (decay(world, next) >= 0) { pos = next; continue climb; }
            }
            int current = decay(world, pos);
            for (var dir : SIDE) {
                var next = pos.relative(dir);
                int depth = decay(world, next);
                if (depth >= 0 && depth < current) { pos = next; continue climb; }
            }
            break;
        }
        var visited = new HashSet<BlockPos>();
        walk: for (int i = 0; i < 64; i++) {
            visited.add(pos);
            for (var dir : SIDE) {
                var next = pos.relative(dir);
                if (visited.contains(next)) continue;
                int depth = decay(world, next);
                if (depth == 0) return next;
                if (depth > 0) { pos = next; continue walk; }
            }
            break;
        }
        // The original fallback weakens flows even during the canOperate probe.
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
            var next = pos.offset(x, 0, z);
            int depth = decay(world, next);
            if (depth == 0) return next;
            if (depth < 0) continue;
            if (depth < 7) world.setBlockAndUpdate(next, world.getBlockState(next).setValue(LiquidBlock.LEVEL, depth + 1));
            else world.setBlockAndUpdate(next, Blocks.AIR.defaultBlockState());
        }
        return null;
    }
}
