package dev.ic2recharged;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

final class ProcessTank extends FluidTank {
    private final MachineEntity owner;

    ProcessTank(MachineEntity owner) {
        super(8000, stack -> stack.is(owner.machine == Machine.BLAST_FURNACE ? IndustrialFluids.AIR.get() : Fluids.WATER));
        this.owner = owner;
    }

    @Override protected void onContentsChanged() { owner.setChanged(); }
    @Override public FluidStack drain(int amount, FluidAction action) { return FluidStack.EMPTY; }
    @Override public FluidStack drain(FluidStack fluid, FluidAction action) { return FluidStack.EMPTY; }

    void consume(int amount) { super.drain(amount, FluidAction.EXECUTE); }
    void restore(int amount) {
        setFluid(new FluidStack(owner.machine == Machine.BLAST_FURNACE ? IndustrialFluids.AIR.get() : Fluids.WATER, Math.clamp(amount, 0, getCapacity())));
    }

    static boolean accepts(ItemStack stack, boolean air) {
        return FluidUtil.getFluidContained(stack).filter(f -> f.is(air ? IndustrialFluids.AIR.get() : Fluids.WATER)).isPresent();
    }

    void emptyContainer() {
        boolean air = owner.machine == Machine.BLAST_FURNACE;
        var input = owner.getItem(air ? 1 : 9);
        int target = air ? 4 : 10;
        if (input.isEmpty() || getSpace() == 0) return;
        var preview = FluidUtil.tryEmptyContainer(input, this, getSpace(), null, false);
        if (!preview.isSuccess()) return;
        var remaining = preview.getResult();
        var output = owner.getItem(target);
        if (!remaining.isEmpty() && !output.isEmpty() && (!ItemStack.isSameItemSameComponents(remaining, output)
                || output.getCount() + remaining.getCount() > output.getMaxStackSize())) return;
        var transfer = FluidUtil.tryEmptyContainer(input, this, getSpace(), null, true);
        if (!transfer.isSuccess()) return;
        input.shrink(1);
        if (output.isEmpty()) owner.setItem(target, transfer.getResult());
        else output.grow(transfer.getResult().getCount());
    }
}
