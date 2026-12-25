package dev.ic2recharged;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.*;

final class CompressedAir {
    private static final DeferredRegister<FluidType> TYPES = DeferredRegister.create(NeoForgeRegistries.FLUID_TYPES, IC2Port.MOD_ID);
    private static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(Registries.FLUID, IC2Port.MOD_ID);
    static final DeferredHolder<FluidType, FluidType> TYPE = TYPES.register("compressed_air",
            () -> new FluidType(FluidType.Properties.create().density(0).viscosity(500).temperature(300)) {});
    static final DeferredHolder<Fluid, BaseFlowingFluid.Source> AIR = FLUIDS.register("compressed_air",
            () -> new BaseFlowingFluid.Source(properties()));
    static final DeferredHolder<Fluid, BaseFlowingFluid.Flowing> FLOWING = FLUIDS.register("flowing_compressed_air",
            () -> new BaseFlowingFluid.Flowing(properties()));

    private static BaseFlowingFluid.Properties properties() {
        return new BaseFlowingFluid.Properties(TYPE, AIR, FLOWING);
    }

    private static void cells(RegisterCapabilitiesEvent event) {
        event.registerItem(Capabilities.FluidHandler.ITEM, (stack, context) -> new Cell(stack),
                Materials.CELL.get(), Materials.AIR_CELL.get());
    }

    private static final class Cell implements IFluidHandlerItem {
        private ItemStack container;
        Cell(ItemStack stack) { container = stack; }
        public ItemStack getContainer() { return container; }
        public int getTanks() { return 1; }
        public int getTankCapacity(int tank) { return 1000; }
        public boolean isFluidValid(int tank, FluidStack fluid) { return fluid.is(AIR.get()); }
        public FluidStack getFluidInTank(int tank) {
            return container.is(Materials.AIR_CELL.get()) ? new FluidStack(AIR.get(), 1000) : FluidStack.EMPTY;
        }
        public int fill(FluidStack fluid, FluidAction action) {
            if (container.getCount() != 1 || !container.is(Materials.CELL.get())
                    || !isFluidValid(0, fluid) || fluid.getAmount() < 1000) return 0;
            if (action.execute()) container = new ItemStack(Materials.AIR_CELL.get());
            return 1000;
        }
        public FluidStack drain(int amount, FluidAction action) {
            if (container.getCount() != 1 || amount < 1000) return FluidStack.EMPTY;
            var fluid = getFluidInTank(0);
            if (!fluid.isEmpty() && action.execute()) container = new ItemStack(Materials.CELL.get());
            return fluid;
        }
        public FluidStack drain(FluidStack stack, FluidAction action) {
            return stack.is(AIR.get()) ? drain(stack.getAmount(), action) : FluidStack.EMPTY;
        }
    }

    static void register(IEventBus bus) {
        bus.addListener(CompressedAir::cells);
        TYPES.register(bus);
        FLUIDS.register(bus);
    }
}
