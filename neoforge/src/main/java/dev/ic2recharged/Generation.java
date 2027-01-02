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
    private double production;
    int surroundings, microStorage;
    double overheat;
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
        if (kind == Machine.RT_GENERATOR && slot < 6) return stack.is(Canning.item("nuclear_rtg_pellet"));
        if (kind == Machine.WATER_GENERATOR && slot == 1)
            return FluidUtil.getFluidContained(stack.copyWithCount(1)).filter(f -> f.is(Fluids.WATER)).isPresent();
        if (slot == chargeSlot(kind))
            return stack.getItem() instanceof ElectricItem battery && battery.transfer(stack, 1, 1, true, true) > 0;
        return slot == 0 && FluidUtil.getFluidContained(stack.copyWithCount(1)).filter(f -> valid(kind, f)).isPresent();
    }

    private static int chargeSlot(Machine kind) {
        // RTGenerator inherits the charge slot, but its XML only displays the six fuel slots.
        return kind == Machine.RT_GENERATOR ? 6 : kind.liquidGenerator() ? 1 : 0;
    }

    boolean tick() {
        var stack = be.getItem(chargeSlot(be.machine));
        if (stack.getItem() instanceof ElectricItem battery)
            be.energy -= battery.transfer(stack, be.energy, 1, true, false);
        if (be.machine == Machine.RT_GENERATOR) {
            int count = 0;
            for (int i = 0; i < 6; i++) if (!be.getItem(i).isEmpty()) count++;
            if (count > 0) be.energy = Math.min(be.machine.capacity, be.energy + (1 << (count - 1)));
            return delayed(count > 0);
        }
        if (be.machine == Machine.SOLAR_GENERATOR) return solar(sunlight);
        if (be.machine == Machine.WATER_GENERATOR) return delayed(water());
        if (be.machine == Machine.WIND_GENERATOR) return delayed(wind());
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
        return delayed(light > 0);
    }

    void scan() {
        boolean water = be.machine == Machine.WATER_GENERATOR;
        int r = water ? 1 : 4;
        surroundings = water ? 0 : -1;
        var pos = be.getBlockPos();
        for (var p : net.minecraft.core.BlockPos.betweenClosed(pos.offset(-r, water ? -1 : -2, -r), pos.offset(r, r, r))) {
            var state = be.getLevel().getBlockState(p);
            if (water ? state.is(net.minecraft.world.level.block.Blocks.WATER) : !state.isAir()) surroundings++;
        }
    }

    private boolean water() {
        var input = be.getItem(1);
        if (be.fuel <= 1500 && !input.isEmpty()) {
            if (accepts(be.machine, 1, input)) {
                boolean cell = input.getItem() instanceof FluidCell;
                var rest = cell ? new ItemStack(Materials.CELL.get()) : input.getCraftingRemainingItem();
                if (rest.isEmpty() || input.getCount() == 1) {
                    if (rest.isEmpty()) input.shrink(1);
                    else be.setItem(1, rest);
                    production = rest.isEmpty() ? 2 : 1;
                    be.fuel += 500;
                }
            }
        } else if (be.fuel <= 0) {
            if (++ticker % 128 == 0) scan();
            microStorage += surroundings;
            production = microStorage / 100;
            microStorage %= 100;
            if (production > 0) be.fuel++;
        }
        boolean running = be.fuel > 0;
        if (running) {
            be.energy = Math.min(be.machine.capacity, be.energy + production);
            be.fuel--;
        }
        be.spin(Rotor.IRON, 2, 0.4F * (be.fuel > 0 ? 1 : surroundings / 25F));
        return running;
    }

    private boolean wind() {
        if (++ticker % 128 == 0) {
            if (ticker % 1024 == 0) scan();
            double strength = Wind.at(be) * (1 - surroundings / 567.0);
            overheat = Math.max(0, (strength / 108 - 0.5) / 0.5);
            // Experimental clears production before testing random <= production - 5.
            if (strength > 54) be.getLevel().random.nextInt(5000);
            production = Math.max(0, strength * 0.1);
            if (production == 0) {
                be.spin(Rotor.IRON, 2, 0);
                return false;
            }
        }
        be.spin(Rotor.IRON, 2, production > 0 ? 0.4F : 0);
        if (be.machine.capacity - be.energy < production) return false;
        be.energy += production;
        be.fuel--;
        return true;
    }

    private boolean delayed(boolean producing) {
        // BaseGenerator samples the previous window before counting the current tick.
        boolean active = be.getBlockState().getValue(MachineBlock.LIT);
        if (activityClock++ % 256 == 0) {
            active = activity > 0;
            activity = 0;
        }
        activity += producing ? 1 : -1;
        return active;
    }
}
