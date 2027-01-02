package dev.ic2recharged;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import static dev.ic2recharged.IndustrialFluids.Liquid.*;
import static dev.ic2recharged.Machine.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

final class ReactorCooling implements IFluidHandler {
    static final int CAPACITY = 10000;
    final MachineEntity owner;
    final FluidTank input = new FluidTank(CAPACITY, ReactorCooling::cold);
    final FluidTank output = new FluidTank(CAPACITY);
    boolean active;
    int hu;
    private int buffer;
    private List<BlockPos> ports = List.of();

    ReactorCooling(MachineEntity owner) { this.owner = owner; }

    private static boolean cold(FluidStack fluid) {
        return fluid.is(COOLANT.source.get()) || fluid.is(Fluids.WATER);
    }

    private static int distance(BlockPos a, BlockPos b) {
        return Math.max(Math.abs(a.getX() - b.getX()), Math.max(Math.abs(a.getY() - b.getY()), Math.abs(a.getZ() - b.getZ())));
    }

    private static boolean shell(Level world, BlockPos center, List<BlockPos> ports) {
        for (var pos : BlockPos.betweenClosed(center.offset(-2,-2,-2), center.offset(2,2,2))) {
            if (distance(pos, center) != 2) continue;
            var state = world.getBlockState(pos);
            if (state.is(Materials.ROCKS.get("reactor_vessel").get())) continue;
            if (!(state.getBlock() instanceof MachineBlock block) || !block.machine.reactorWall()) return false;
            if (ports != null) ports.add(pos.immutable());
        }
        return true;
    }

    private boolean conflict(Level world, BlockPos center) {
        for (int x = (center.getX()-4) >> 4; x <= (center.getX()+4) >> 4; x++)
            for (int z = (center.getZ()-4) >> 4; z <= (center.getZ()+4) >> 4; z++) {
                var chunk = world.getChunkSource().getChunkNow(x, z);
                if (chunk == null) continue;
                for (var entity : chunk.getBlockEntities().values()) {
                    if (entity != owner && entity instanceof MachineEntity other && other.reactor != null
                            && distance(other.getBlockPos(), center) <= 4 && other.reactor.width() == 9
                            && shell(world, other.getBlockPos(), null)) return true;
                }
            }
        return false;
    }

    void disconnect() {
        active = false;
        for (var pos : ports) owner.getLevel().invalidateCapabilities(pos);
        ports = List.of();
    }

    boolean update(int width) {
        var world = owner.getLevel();
        var center = owner.getBlockPos();
        var found = new ArrayList<BlockPos>();
        boolean valid = width == 9 && shell(world, center, found) && !conflict(world, center);
        if (!valid) found.clear();
        if (valid != active || !found.equals(ports)) {
            active = valid;
            for (var pos : ports) world.invalidateCapabilities(pos);
            ports = found;
            for (var pos : ports) world.invalidateCapabilities(pos);
            owner.invalidateCapabilities();
            for (var side : Direction.values()) world.invalidateCapabilities(center.relative(side));
        }
        for (var pos : ports)
            if (world.getBlockState(pos).is(REACTOR_REDSTONE_PORT.block.get()) && world.hasNeighborSignal(pos)) return true;
        return false;
    }

    static Reactor lookup(MachineEntity wall) {
        var pos = wall.getBlockPos();
        var world = wall.getLevel();
        if (world == null) return null;
        for (var at : BlockPos.betweenClosed(pos.offset(-2,-2,-2), pos.offset(2,2,2))) {
            if (distance(at, pos) == 2 && world.hasChunkAt(at)
                    && world.getBlockEntity(at) instanceof MachineEntity be && be.reactor != null
                    && be.reactor.cooling.active && be.reactor.cooling.ports.contains(pos)) return be.reactor;
        }
        return null;
    }

    static ReactorCooling handler(MachineEntity be) {
        Reactor r = be.machine == REACTOR_FLUID_PORT ? lookup(be) : be.core();
        return r != null && r.cooling.active ? r.cooling : null;
    }

    static boolean accepts(int slot, ItemStack stack) {
        var handler = FluidUtil.getFluidHandler(stack.copyWithCount(1)).orElse(null);
        if (handler == null) return false;
        if (slot == 54) return cold(handler.drain(Integer.MAX_VALUE, SIMULATE));
        return slot == 55 && (handler.fill(new FluidStack(HOT_COOLANT.source.get(), 1000), SIMULATE) > 0
                || handler.fill(new FluidStack(HOT_WATER.source.get(), 1000), SIMULATE) > 0);
    }

    private boolean replace(int slot, ItemStack result, boolean complete) {
        var stack = owner.getItem(slot);
        if (!complete) {
            if (stack.getCount() != 1) return false;
            owner.setItem(slot, result);
            return true;
        }
        var dest = owner.getItem(slot + 2);
        if (!dest.isEmpty() && !result.isEmpty() && (!ItemStack.isSameItemSameComponents(result, dest)
                || dest.getCount() + result.getCount() > dest.getMaxStackSize())) return false;
        stack.shrink(1);
        if (dest.isEmpty()) owner.setItem(slot + 2, result);
        else dest.grow(result.getCount());
        return true;
    }

    private void containers() {
        var source = FluidUtil.getFluidHandler(owner.getItem(54).copyWithCount(1)).orElse(null);
        if (source != null && input.getSpace() > 0) {
            var drained = source.drain(input.getSpace(), EXECUTE);
            if (!drained.isEmpty() && input.fill(drained, SIMULATE) == drained.getAmount()
                    && replace(54, source.getContainer(), source.drain(Integer.MAX_VALUE, SIMULATE).isEmpty()))
                input.fill(drained, EXECUTE);
        }
        var dest = FluidUtil.getFluidHandler(owner.getItem(55).copyWithCount(1)).orElse(null);
        if (dest != null && !output.isEmpty()) {
            int amount = dest.fill(output.getFluid().copy(), EXECUTE);
            if (amount > 0 && replace(55, dest.getContainer(),
                    dest.fill(output.getFluid().copyWithAmount(Integer.MAX_VALUE), SIMULATE) == 0))
                output.drain(amount, EXECUTE);
        }
    }

    void convert(int emitted) {
        // Experimental clears EmitHeatbuffer only when processing an assembled vessel.
        buffer += emitted;
        hu = 0;
        if (!active) return;
        containers();
        int available = (int) (40f * buffer);
        buffer = 0;
        if (!input.isEmpty() && output.getSpace() > 0 && available > 0) {
            boolean water = input.getFluid().is(Fluids.WATER);
            int cost = water ? 1 : 20;
            int amount = Math.min(input.getFluidAmount(), available / cost);
            var hot = new FluidStack((water ? HOT_WATER : HOT_COOLANT).source.get(), amount);
            int accepted = output.fill(hot, EXECUTE);
            input.drain(accepted, EXECUTE);
            hu = accepted * cost;
        }
        owner.heat += (int) ((available - hu) / 40f);
    }

    @Override public int getTanks() { return 2; }
    @Override public FluidStack getFluidInTank(int tank) { return tank == 0 ? input.getFluid() : output.getFluid(); }
    @Override public int getTankCapacity(int tank) { return CAPACITY; }
    @Override public boolean isFluidValid(int tank, FluidStack fluid) { return tank == 0 && cold(fluid); }
    @Override public int fill(FluidStack fluid, FluidAction action) {
        int n = active && !owner.isRemoved() ? input.fill(fluid, action) : 0;
        if (n > 0 && action.execute()) owner.setChanged();
        return n;
    }
    @Override public FluidStack drain(FluidStack fluid, FluidAction action) {
        return FluidStack.isSameFluidSameComponents(output.getFluid(), fluid) ? drain(fluid.getAmount(), action) : FluidStack.EMPTY;
    }
    @Override public FluidStack drain(int amount, FluidAction action) {
        if (!active || owner.isRemoved()) return FluidStack.EMPTY;
        var stack = output.drain(amount, action);
        if (!stack.isEmpty() && action.execute()) owner.setChanged();
        return stack;
    }
}
