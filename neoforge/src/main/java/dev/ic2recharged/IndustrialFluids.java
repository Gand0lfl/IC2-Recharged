package dev.ic2recharged;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.templates.FluidHandlerItemStack;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.*;

final class IndustrialFluids {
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
                Materials.CELL.get(), Materials.AIR_CELL.get(), Materials.FILLED_CELL.get());
    }

    private static final class Cell extends FluidHandlerItemStack {
        Cell(ItemStack stack) { super(IC2Port.FLUID, stack, 1000); }

        @Override public FluidStack getFluid() {
            return container.is(Materials.AIR_CELL.get()) ? new FluidStack(AIR.get(), 1000) : super.getFluid();
        }

        @Override protected void setFluid(FluidStack fluid) {
            if (fluid.isEmpty()) setContainerToEmpty();
            else if (fluid.is(AIR.get()) && fluid.getAmount() == capacity) container = new ItemStack(Materials.AIR_CELL.get());
            else {
                container = new ItemStack(Materials.FILLED_CELL.get());
                super.setFluid(fluid);
            }
        }

        @Override protected void setContainerToEmpty() { container = new ItemStack(Materials.CELL.get()); }
    }

    enum Liquid {
        MILK(16579836, 1050, 1000, 300),
        CONSTRUCTION_FOAM(2105376, 10000, 50000, 300),
        COOLANT(1333866, 1000, 3000, 300),
        DISTILLED_WATER(4413173, 1000, 1000, 300),
        CREOSOTE(4012298, 10000, 50000, 300),
        BIOGAS(10983500, 1000, 3000, 300),
        HYDROGEN(14474460, 0, 500, 300),
        OXYGEN(14474460, 0, 500, 300),
        BIOMASS(3632933, 1000, 3000, 300),
        HOT_COOLANT(11872308, 1000, 3000, 1200),
        PAHOEHOE_LAVA(8090732, 50000, 250000, 1200),
        STEAM(12369084, -800, 300, 420),
        SUPERHEATED_STEAM(13291985, -3000, 100, 600),
        HOT_WATER(4644607, 1000, 1000, 350);

        final String id = name().toLowerCase(java.util.Locale.ROOT);
        final int color;
        final DeferredHolder<FluidType, FluidType> type;
        final DeferredHolder<Fluid, BaseFlowingFluid.Source> source;
        final DeferredHolder<Fluid, BaseFlowingFluid.Flowing> flowing;

        Liquid(int tint, int density, int viscosity, int temperature) {
            color = tint | 0xff000000;
            type = TYPES.register(id, () -> new FluidType(FluidType.Properties.create()
                    .density(density).viscosity(viscosity).temperature(temperature)) {});
            source = FLUIDS.register(id, () -> new BaseFlowingFluid.Source(settings()));
            flowing = FLUIDS.register("flowing_" + id, () -> new BaseFlowingFluid.Flowing(settings()));
        }

        private BaseFlowingFluid.Properties settings() { return new BaseFlowingFluid.Properties(type, source, flowing); }
    }

    static void register(IEventBus bus) {
        bus.addListener(IndustrialFluids::cells);
        bus.addListener((net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent event) -> event.enqueueWork(() -> {
            for (var item : java.util.List.of(Materials.CELL, Materials.FILLED_CELL, Materials.AIR_CELL))
                net.minecraft.world.level.block.DispenserBlock.registerBehavior(item.get(),
                        net.neoforged.neoforge.fluids.DispenseFluidContainer.getInstance());
        }));
        Liquid.values();
        TYPES.register(bus);
        FLUIDS.register(bus);
    }
}
