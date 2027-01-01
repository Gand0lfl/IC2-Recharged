package dev.ic2recharged;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static dev.ic2recharged.IndustrialFluids.Liquid.*;
import static dev.ic2recharged.Machine.*;
import static dev.ic2recharged.TransportGameTests.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

@GameTestHolder(IC2Port.MOD_ID)
@PrefixGameTestTemplate(false)
public class HeatGameTests {
    private static BlockPos center(GameTestHelper test) {
        return test.absolutePos(new BlockPos(4, 4, 4));
    }

    private static ItemStack part(String name) { return new ItemStack(Canning.item(name)); }

    private static MachineEntity facing(GameTestHelper test, BlockPos pos, Machine kind, Direction dir) {
        test.getLevel().setBlockAndUpdate(pos, kind.block.get().defaultBlockState().setValue(MachineBlock.FACING, dir));
        return (MachineEntity) test.getLevel().getBlockEntity(pos);
    }

    @GameTest(template = "grove")
    public static void thermalRecipes(GameTestHelper test) {
        recipe(test, " A BBB C ", "solid_heat_generator", 1, "heat_conductor", "iron_plate", "iron_furnace");
        recipe(test, "ABABCBABA", "fluid_heat_generator", 1, "iron_casing", "fluid_cell", "heat_conductor");
        recipe(test, "AAAABAACA", "rt_heat_generator", 1, "iron_casing", "reactor_chamber", "heat_conductor");
        recipe(test, "ABAABACDC", "liquid_heat_exchanger", 1, "minecraft:glass", "fluid_cell", "iron_casing", "heat_conductor");
        recipe(test, "ABAACAAAA", "stirling_generator", 1, "iron_casing", "heat_conductor", "generator");
        recipe(test, "ABAACAABA", "stirling_kinetic_generator", 1, "minecraft:glass_bottle", "minecraft:piston", "machine");
        recipe(test, "AAAABAACA", "steam_generator", 1, "iron_casing", "copper_boiler", "heat_conductor");
        recipe(test, "AAABCCDAA", "steam_kinetic_generator", 1, "steel_casing", "copper_boiler", "iron_shaft", "fluid_cell");
        recipe(test, "ABAACABDB", "condenser", 1, "fluid_cell", "iron_casing", "machine", "circuit");
        recipe(test, "ABABCBABA", "heat_vent", 1, "minecraft:iron_bars", "iron_plate", "electric_motor");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void heatSources(GameTestHelper test) {
        var pos = center(test);
        var solid = facing(test, pos, SOLID_HEAT_GENERATOR, Direction.SOUTH);
        solid.setItem(0, new ItemStack(Items.COAL));
        solid.logistics.cycle.tick();
        test.assertTrue(solid.heat == 0 && solid.fuel == 399, "Coal burns before the first transfer");
        solid.logistics.cycle.tick();
        test.assertTrue(solid.drawHeat(Direction.NORTH, 20, false) == 0
                && solid.drawHeat(Direction.SOUTH, 100, true) == 20 && solid.heat == 20, "Heat simulation");
        solid.drawHeat(Direction.SOUTH, 5, false);
        solid.logistics.cycle.tick();
        test.assertTrue(solid.heat == 20 && solid.fuel == 397, "Refill only missing heat");
        var bio = facing(test, pos.east(), FLUID_HEAT_GENERATOR, Direction.NORTH);
        bio.logistics.processor.fill(new FluidStack(BIOGAS.source.get(), 20), EXECUTE);
        for (int i = 0; i < 20; i++) {
            bio.logistics.cycle.tick();
            test.assertTrue(bio.drawHeat(Direction.NORTH, 100, false) == 32, "Biogas output");
        }
        test.assertTrue(bio.logistics.tank.getFluidAmount() == 10, "20 production ticks per fuel batch");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void stirlingElectric(GameTestHelper test) {
        var pos = center(test);
        var isotope = facing(test, pos.north(), RT_HEAT_GENERATOR, Direction.SOUTH);
        for (int i = 0; i < 6; i++) isotope.setItem(i, part("nuclear_rtg_pellet"));
        isotope.logistics.cycle.tick();
        var eu = facing(test, pos, STIRLING_GENERATOR, Direction.NORTH);
        test.assertTrue(eu.offer() == 32 && isotope.heat == 64 && !eu.emits(Direction.NORTH), "Heat offer");
        eu.drawEU(1.25);
        test.assertTrue(isotope.heat == 61 && eu.offer() == 30.5, "Rounded heat draw");
        var storage = machine(test, pos.east(), MFSU);
        test.runAfterDelay(10, () -> {
            test.assertTrue(storage.energy >= 32, "Stirling grid connection");
            test.succeed();
        });
    }

    @GameTest(template = "grove")
    public static void heatExchanger(GameTestHelper test) {
        var pos = center(test);
        var exchanger = facing(test, pos.west(), LIQUID_HEAT_EXCHANGER, Direction.EAST);
        var tank = exchanger.logistics.processor;
        tank.fill(new FluidStack(HOT_COOLANT.source.get(), 10), EXECUTE);
        exchanger.setItem(7, part("heat_conductor"));
        exchanger.logistics.cycle.tick();
        test.assertTrue(exchanger.heat == 0, "One conductor cannot convert a whole mB");
        for (int i = 8; i < 17; i++) exchanger.setItem(i, part("heat_conductor"));
        exchanger.logistics.cycle.tick();
        test.assertTrue(exchanger.heat == 100 && tank.input.getFluidAmount() == 5
                && tank.drain(10, EXECUTE).is(COOLANT.source.get()), "5 mB hot coolant");
        var drive = facing(test, pos, STIRLING_KINETIC_GENERATOR, Direction.SOUTH);
        var inlet = drive.logistics.processor;
        test.assertTrue(inlet.fill(new FluidStack(COOLANT.source.get(), 100), SIMULATE) == 0, "Single-direction heatup");
        inlet.fill(new FluidStack(Fluids.WATER, 100), EXECUTE);
        drive.logistics.cycle.tick();
        test.assertTrue(inlet.output.getFluid().is(HOT_WATER.source.get()) && inlet.output.getFluidAmount() == 25
                && drive.kinetics.drawKineticEnergy(Direction.SOUTH, 300, true) == 300 && exchanger.heat == 0, "100 hU to 300 KU");
        test.assertTrue(drive.kinetics.drawKineticEnergy(Direction.WEST, 100, false) == 0
                && drive.kinetics.drawKineticEnergy(Direction.SOUTH, 100, false) == 100 && drive.kinetics.ku == 200, "KU draw");
        tank.input.drain(10, EXECUTE);
        tank.fill(new FluidStack(Fluids.LAVA, 5), EXECUTE);
        exchanger.logistics.cycle.tick();
        test.assertTrue(tank.drain(5, EXECUTE).is(PAHOEHOE_LAVA.source.get()), "Lava cooling");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void steamLoop(GameTestHelper test) {
        var pos = center(test).west();
        var boiler = machine(test, pos, STEAM_GENERATOR);
        var cycle = boiler.logistics.cycle;
        var north = facing(test, pos.north(), ELECTRIC_HEAT_GENERATOR, Direction.SOUTH);
        var south = facing(test, pos.south(), ELECTRIC_HEAT_GENERATOR, Direction.NORTH);
        var high = facing(test, pos.east(), STEAM_KINETIC_GENERATOR, Direction.NORTH);
        var low = facing(test, pos.east(2), STEAM_KINETIC_GENERATOR, Direction.NORTH);
        var condenser = machine(test, pos.east(3), CONDENSER);
        high.setItem(0, part("steam_turbine"));
        low.setItem(0, part("steam_turbine"));
        cycle.flow = 1;
        cycle.pressure = 220;
        cycle.temperature = 374;
        boiler.logistics.processor.fill(new FluidStack(DISTILLED_WATER.source.get(), 112), EXECUTE);
        for (int i = 0; i < 112; i++) {
            north.heat = south.heat = 100;
            cycle.tick();
            test.assertTrue(cycle.produced == 100 && cycle.product == SUPERHEATED_STEAM.source.get(), "Superheated output");
            high.logistics.cycle.tick();
            low.logistics.cycle.tick();
            test.assertTrue(high.kinetics.drawKineticEnergy(Direction.NORTH, 1, true) == 400
                    && low.kinetics.ku == 200 && !low.logistics.cycle.venting, "Two-stage turbine");
            condenser.logistics.cycle.tick();
            TransferUpgrade.transferFluid(low.logistics.processor, boiler.logistics.processor, 100);
            TransferUpgrade.transferFluid(condenser.logistics.processor, boiler.logistics.processor, 100);
        }
        test.assertTrue(condenser.progress == 10080 && low.progress == 20 && cycle.scale == 0, "Remainder accounting");
        condenser.logistics.cycle.tick();
        TransferUpgrade.transferFluid(condenser.logistics.processor, boiler.logistics.processor, 100);
        test.assertTrue(boiler.logistics.tank.getFluidAmount() == 111 && condenser.progress == 80, "Water returned one tick later");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void boilerControls(GameTestHelper test) {
        var pos = center(test);
        var boiler = machine(test, pos, STEAM_GENERATOR);
        var heat = facing(test, pos.west(), SOLID_HEAT_GENERATOR, Direction.EAST);
        var sink = machine(test, pos.east(), CONDENSER);
        var cycle = boiler.logistics.cycle;
        cycle.adjust(0);
        cycle.adjust(3);
        for (int i = 0; i < 4; i++) cycle.adjust(8);
        test.assertTrue(cycle.flow == 1000 && cycle.pressure == 300 && !cycle.adjust(14), "Server limits");
        cycle.adjust(4);
        cycle.adjust(3);
        for (int i = 0; i < 3; i++) cycle.adjust(11);
        cycle.scale = 99999;
        cycle.temperature = 100;
        boiler.logistics.processor.fill(new FluidStack(Fluids.WATER, 2), EXECUTE);
        heat.heat = 100;
        cycle.tick();
        test.assertTrue(cycle.scale == 100000 && sink.logistics.tank.getFluidAmount() == 100, "Scale at 100 buckets");
        heat.heat = 20;
        test.assertTrue(!cycle.tick() && heat.heat == 20, "Calcified boiler stops drawing heat");
        var registry = test.getLevel().registryAccess();
        var saved = boiler.saveWithoutMetadata(registry);
        cycle.scale = cycle.flow = 0;
        boiler.loadWithComponents(saved, registry);
        test.assertTrue(cycle.scale == 100000 && cycle.flow == 1 && cycle.temperature == 99.99F, "Saved valve, heat and scale");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void condenserCooling(GameTestHelper test) {
        var be = machine(test, center(test), CONDENSER);
        var p = be.logistics.processor;
        p.fill(new FluidStack(STEAM.source.get(), 100000), EXECUTE);
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        var menu = new LogisticsMenu(1, player.getInventory(), CONDENSER, be);
        test.assertTrue(menu.value(6) == 100000, "Full tank sync");
        be.logistics.cycle.tick();
        for (int i = 3; i < 7; i++) be.setItem(i, part("heat_vent"));
        be.logistics.cycle.tick();
        test.assertTrue(be.progress == 100, "No passive cooling with unpowered vents");
        be.energy = 8;
        be.logistics.cycle.tick();
        test.assertTrue(be.progress == 600 && be.energy == 0, "Four vents");
        be.setItem(7, new ItemStack(TRANSFORMER.get()));
        be.refreshRates();
        test.assertTrue(be.rates.tier() == 4, "Condenser transformer");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void turbineBackpressure(GameTestHelper test) {
        var pos = center(test);
        var turbine = facing(test, pos, STEAM_KINETIC_GENERATOR, Direction.SOUTH);
        var condenser = machine(test, pos.east(), CONDENSER);
        var p = turbine.logistics.processor;
        turbine.setItem(0, part("steam_turbine"));
        p.fill(new FluidStack(STEAM.source.get(), 1000), EXECUTE);
        p.fill(new FluidStack(DISTILLED_WATER.source.get(), 500), EXECUTE);
        turbine.logistics.cycle.tick();
        test.assertTrue(turbine.kinetics.ku == 1000 && p.output.getFluidAmount() == 501
                && condenser.logistics.tank.getFluidAmount() == 900, "Half throttle before condensation");
        p.fill(new FluidStack(DISTILLED_WATER.source.get(), 499), EXECUTE);
        p.fill(new FluidStack(STEAM.source.get(), 1000), EXECUTE);
        turbine.logistics.cycle.tick();
        test.assertTrue(turbine.logistics.cycle.flooded && turbine.kinetics.ku == 0, "Flooding");
        p.fill(new FluidStack(STEAM.source.get(), 100), EXECUTE);
        test.assertTrue(!turbine.logistics.cycle.tick() && p.input.getFluidAmount() == 100, "Flooded stop");
        p.drain(1000, EXECUTE);
        test.assertTrue(turbine.logistics.cycle.tick() && turbine.kinetics.ku == 200
                && p.output.getFluidAmount() == 1, "Resume after drainage");
        test.succeed();
    }

    @GameTest(template = "grove", batch = "thermal_rupture")
    public static void dryBoiler(GameTestHelper test) {
        var pos = center(test);
        var boiler = machine(test, pos, STEAM_GENERATOR);
        for (var point : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1)))
            if (!point.equals(pos)) test.getLevel().setBlockAndUpdate(point, net.minecraft.world.level.block.Blocks.OBSIDIAN.defaultBlockState());
        var heater = facing(test, pos.west(), SOLID_HEAT_GENERATOR, Direction.EAST);
        boiler.logistics.cycle.temperature = 500;
        heater.heat = 20;
        MachineEntity.tick(test.getLevel(), pos, boiler.getBlockState(), boiler);
        test.assertTrue(test.getLevel().isEmptyBlock(pos), "Ruptured boiler must not be re-created by active-state update");
        test.succeed();
    }
}
