package dev.ic2recharged;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

final class WasherTank extends FluidTank {
    private final MachineEntity owner;

    WasherTank(MachineEntity owner) {
        super(8000, stack -> stack.is(Fluids.WATER));
        this.owner = owner;
    }

    @Override protected void onContentsChanged() { owner.setChanged(); }
    @Override public FluidStack drain(int amount, FluidAction action) { return FluidStack.EMPTY; }
    @Override public FluidStack drain(FluidStack fluid, FluidAction action) { return FluidStack.EMPTY; }

    void consume(int amount) { super.drain(amount, FluidAction.EXECUTE); }
    void restore(int amount) {
        setFluid(new FluidStack(Fluids.WATER, Math.clamp(amount, 0, getCapacity())));
    }

    static boolean accepts(ItemStack stack) {
        return FluidUtil.getFluidContained(stack).filter(f -> f.is(Fluids.WATER)).isPresent();
    }

    void emptyContainer() {
        var input = owner.getItem(9);
        if (input.isEmpty() || getSpace() == 0) return;
        var preview = FluidUtil.tryEmptyContainer(input, this, getSpace(), null, false);
        if (!preview.isSuccess()) return;
        var remaining = preview.getResult();
        var output = owner.getItem(10);
        if (!remaining.isEmpty() && !output.isEmpty() && (!ItemStack.isSameItemSameComponents(remaining, output)
                || output.getCount() + remaining.getCount() > output.getMaxStackSize())) return;
        var transfer = FluidUtil.tryEmptyContainer(input, this, getSpace(), null, true);
        if (!transfer.isSuccess()) return;
        input.shrink(1);
        if (output.isEmpty()) owner.setItem(10, transfer.getResult());
        else output.grow(transfer.getResult().getCount());
    }
}
