package dev.ic2recharged;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

// ItemInfo, InvSlotUpgrade and TileEntityStandardMachine in IC2 2.8.222-ex112.
record MachineRates(int ticks, int operations, int demand, int capacity, int tier) {
    static MachineRates calculate(Machine machine, int speed, int storage, int transformers) {
        if (machine == Machine.CONDENSER) return new MachineRates(1, 1, 0, 100000, Math.min(13, 3 + transformers));
        if (machine == Machine.ELECTROLYZER) return new MachineRates(200, 1, 32, 32000, 2);
        if (machine == Machine.FLUID_REGULATOR) return new MachineRates(1, 1, 10, 10000, 4);
        if (machine == Machine.SORTING_MACHINE) return new MachineRates(1, 1, 20, 15000, 2 + transformers);
        if (machine == Machine.INDUCTION_FURNACE) return new MachineRates(4000, 1, 15, 10000, 2);
        if (machine == Machine.ELECTRIC_HEAT_GENERATOR) return new MachineRates(1, 1, 100, 10000, 4);
        if (machine == Machine.ELECTRIC_KINETIC_GENERATOR) return new MachineRates(1, 1, 0, 10000, 4);
        if (!machine.electric()) return new MachineRates(machine.ticks, 1, machine.rate, machine.capacity, Math.max(1, machine.gridTier));
        double duration = machine.ticks * Math.pow(0.7, speed);
        int operations = (int) Math.ceil(1 / duration);
        int ticks = Math.max(1, (int) Math.round(duration * operations));
        int demand = (int) Math.min(Integer.MAX_VALUE, Math.round(machine.rate * Math.pow(1.6, speed)));
        long capacity = machine.capacity + 10000L * storage + (long) ticks * demand;
        return new MachineRates(ticks, operations, demand, (int) Math.min(Integer.MAX_VALUE, capacity), (machine == Machine.CENTRIFUGE ? 2 : 1) + transformers);
    }

    private static final ResourceLocation ENERGIUM = ResourceLocation.fromNamespaceAndPath(IC2Port.MOD_ID, "energium_dust");

    static int disposableEnergy(ItemStack stack) {
        if (stack.isEmpty()) return 0;
        if (stack.is(Items.REDSTONE)) return 800;
        if (stack.is(Machine.SINGLE.get())) return 1200;
        return stack.is(BuiltInRegistries.ITEM.get(ENERGIUM)) ? 16000 : 0;
    }

    static boolean upgrade(ItemStack stack) {
        return stack.is(Machine.SPEED.get()) || stack.is(Machine.STORAGE.get()) || stack.is(Machine.TRANSFORMER.get());
    }
}
