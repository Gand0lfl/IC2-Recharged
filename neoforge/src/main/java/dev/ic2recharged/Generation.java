package dev.ic2recharged;

import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import static dev.ic2recharged.IndustrialFluids.Liquid.*;

final class Generation {
    private final MachineEntity be;
    private int production;
    private final java.util.function.DoubleSupplier sunlight;
    float light = -1;
    int ticker = ThreadLocalRandom.current().nextInt(128);
    int activityClock = ThreadLocalRandom.current().nextInt(256);
    int activity;

    Generation(MachineEntity be) {
        this.be = be;
        production = be.machine.rate;
        sunlight = () -> FluidProcessor.skyLight(be);
    }

    private record Fuel(int euPerMb, int euPerTick) {}
    private static final Fuel GAS = new Fuel(32, 16), TAR = new Fuel(3, 8),
            OIL = new Fuel(16, 8), REFINED = new Fuel(128, 32), BIOMASS_FUEL = new Fuel(8, 8);

    private static Fuel fuel(FluidStack fluid) {
        if (fluid.isEmpty()) return null;
        if (fluid.is(BIOGAS.source.get())) return GAS;
        if (fluid.is(CREOSOTE.source.get())) return TAR;
        // The Experimental registry has distinct names for biomass and ic2biomass.
        var id = BuiltInRegistries.FLUID.getKey(fluid.getFluid());
        if (id.getNamespace().equals(IC2Port.MOD_ID)) return null;
        return switch (id.getPath()) {
            case "oil" -> OIL;
            case "fuel", "bio.ethanol" -> REFINED;
            case "biomass" -> BIOMASS_FUEL;
            default -> null;
        };
    }

    static boolean valid(Machine kind, FluidStack fluid) {
        return kind == Machine.GEO_GENERATOR ? fluid.is(Fluids.LAVA) : fuel(fluid) != null;
    }

    static boolean accepts(Machine kind, int slot, ItemStack stack) {
        if (slot == (kind.liquidGenerator() ? 1 : 0))
            return stack.getItem() instanceof BatteryItem battery && battery.transfer(stack, 1, 1, true, true) > 0;
        return slot == 0 && FluidUtil.getFluidContained(stack.copyWithCount(1)).filter(f -> valid(kind, f)).isPresent();
    }

    boolean tick() {
        var stack = be.getItem(be.machine.liquidGenerator() ? 1 : 0);
        if (stack.getItem() instanceof BatteryItem battery)
            be.energy -= battery.transfer(stack, be.energy, 1, true, false);
        if (be.machine == Machine.SOLAR_GENERATOR) return solar(sunlight);
        boolean active = burn();
        be.logistics.drainContainer();
        return active;
    }

    private boolean burn() {
        double free = be.machine.capacity - be.energy;
        if (free < production) return false;
        var tank = be.logistics.tank;
        if (be.machine == Machine.GEO_GENERATOR) {
            if (be.fuel <= 0) {
                if (tank.getFluidAmount() < 2) return false;
                be.logistics.consume(2);
                be.fuel++;
            }
            be.fuel--;
        } else {
            if (be.fuel < production) {
                var property = fuel(tank.getFluid());
                if (property == null) return false;
                int amount = Math.min(tank.getFluidAmount(), Math.ceilDiv(property.euPerTick, property.euPerMb));
                be.logistics.consume(amount);
                production = property.euPerTick;
                be.fuel += amount * property.euPerMb;
            }
            if (be.fuel < production || free < production) return false;
            be.fuel -= production;
        }
        be.energy += production;
        return true;
    }

    boolean solar(java.util.function.DoubleSupplier sample) {
        boolean refresh = ++ticker % 128 == 0;
        if (light < 0 || refresh) light = (float) sample.getAsDouble();
        if (light > 0) be.energy = Math.min(be.machine.capacity, be.energy + light);
        // BaseGenerator samples the previous window before counting the current tick.
        boolean active = be.getBlockState().getValue(MachineBlock.LIT);
        if (activityClock++ % 256 == 0) {
            active = activity > 0;
            activity = 0;
        }
        activity += light > 0 ? 1 : -1;
        return active;
    }
}
