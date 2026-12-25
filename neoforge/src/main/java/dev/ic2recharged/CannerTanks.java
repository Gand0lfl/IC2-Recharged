package dev.ic2recharged;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

final class CannerTanks implements IFluidHandler {
    private final MachineEntity owner;
    final FluidTank input = tank(), output = tank();

    CannerTanks(MachineEntity owner) { this.owner = owner; }
    private FluidTank tank() {
        return new FluidTank(8000) {
            @Override protected void onContentsChanged() { owner.setChanged(); }
        };
    }

    boolean swap() {
        if (owner.progress != 0) return false;
        var old = input.getFluid();
        input.setFluid(output.getFluid());
        output.setFluid(old);
        owner.setChanged();
        return true;
    }

    int data(int index) {
        var stack = getFluidInTank(index / 2);
        return index % 2 == 0 ? stack.getAmount() : BuiltInRegistries.FLUID.getId(stack.getFluid());
    }

    void save(CompoundTag tag, HolderLookup.Provider registry) {
        tag.put("inputTank", input.writeToNBT(registry, new CompoundTag()));
        tag.put("outputTank", output.writeToNBT(registry, new CompoundTag()));
    }

    void load(CompoundTag tag, HolderLookup.Provider registry) {
        input.readFromNBT(registry, tag.getCompound("inputTank"));
        output.readFromNBT(registry, tag.getCompound("outputTank"));
    }

    public int getTanks() { return 2; }
    public int getTankCapacity(int tank) { return 8000; }
    public FluidStack getFluidInTank(int tank) { return (tank == 0 ? input : output).getFluid(); }
    public boolean isFluidValid(int tank, FluidStack fluid) { return tank == 0; }
    public int fill(FluidStack fluid, FluidAction action) { return input.fill(fluid, action); }
    public FluidStack drain(int amount, FluidAction action) { return output.drain(amount, action); }
    public FluidStack drain(FluidStack fluid, FluidAction action) { return output.drain(fluid, action); }
}
