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
import static dev.ic2recharged.TransportGameTests.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

@GameTestHolder(IC2Port.MOD_ID)
@PrefixGameTestTemplate(false)
public class FluidProcessGameTests {
    private static BlockPos pos(GameTestHelper test) { return test.absolutePos(new BlockPos(4, 3, 4)); }

    private static void run(MachineEntity be, int count) {
        for (int i = 0; i < count; i++)
            MachineEntity.tick(be.getLevel(), be.getBlockPos(), be.getBlockState(), be);
    }

    @GameTest(template = "grove")
    public static void processRecipes(GameTestHelper test) {
        recipe(test, " A  A BCB", "fluid_bottler", 1, "fluid_cell", "circuit", "machine");
        recipe(test, "AAAA ABCB", "solar_distiller", 1, "minecraft:glass", "fluid_cell", "machine");
        recipe(test, "A AABACDC", "electrolyzer", 1, "copper_cable_1", "circuit", "fluid_cell", "machine");
        recipe(test, "AAABBBACA", "fermenter", 1, "iron_casing", "fluid_cell", "heat_conductor");
        recipe(test, "AB ", "fertilizer", 2, "scrap", "minecraft:bone_meal");
        recipe(test, "AAB", "fertilizer", 2, "scrap", "fertilizer");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void bottlePriority(GameTestHelper test) {
        var be = machine(test, pos(test), Machine.FLUID_BOTTLER);
        var tank = be.logistics.tank;
        tank.fill(new FluidStack(Fluids.WATER, 1000), EXECUTE);
        test.assertTrue(!be.canPlaceItem(0, new ItemStack(Items.LAVA_BUCKET)), "Reject incompatible drain input");
        be.setItem(0, new ItemStack(Items.WATER_BUCKET));
        be.setItem(7, new ItemStack(Materials.CELL.get()));
        be.energy = 198;
        run(be, 100);
        test.assertTrue(be.progress == 99 && be.energy == 0 && tank.getFluidAmount() == 1000, "Pause without EU");
        be.energy = 202;
        run(be, 1);
        test.assertTrue(be.getItem(2).is(Items.BUCKET) && tank.getFluidAmount() == 2000, "Drain before fill");
        run(be, 1);
        test.assertTrue(be.energy == 200 && be.progress == 0, "Blocked result costs nothing");
        be.removeItem(2, 1);
        run(be, 100);
        test.assertTrue(tank.getFluidAmount() == 1000 && be.energy == 0 && be.getItem(2).is(Materials.FILLED_CELL.get()),
                "Fill one cell in 100 ticks");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void bottlePartial(GameTestHelper test) {
        var be = machine(test, pos(test), Machine.FLUID_BOTTLER);
        var tank = be.logistics.tank;
        tank.fill(new FluidStack(Fluids.WATER, 375), EXECUTE);
        be.setItem(7, new ItemStack(Materials.CELL.get(), 2));
        be.energy = 400;
        run(be, 1);
        test.assertTrue(be.energy == 400 && be.progress == 0, "Partial stacks do not split");
        be.setItem(7, new ItemStack(Materials.CELL.get()));
        run(be, 100);
        test.assertTrue(be.getItem(7).get(IC2Port.FLUID.get()).getAmount() == 375 && tank.isEmpty()
                && be.getItem(2).isEmpty(), "Partial cell stays in place");
        tank.fill(new FluidStack(Fluids.WATER, 625), EXECUTE);
        run(be, 100);
        test.assertTrue(be.getItem(2).get(IC2Port.FLUID.get()).getAmount() == 1000 && be.getItem(7).isEmpty(),
                "Completed cell moves to output");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void electrolysis(GameTestHelper test) {
        var pos = pos(test);
        var be = machine(test, pos, Machine.ELECTROLYZER);
        var process = be.logistics.processor;
        test.assertTrue(be.inputVoltage() == 128 && process.fill(new FluidStack(Fluids.LAVA, 40), EXECUTE) == 0,
                "Tier 2 water input");
        process.fill(new FluidStack(Fluids.WATER, 40), EXECUTE);
        test.assertTrue(process.drain(10, EXECUTE).isEmpty(), "Input only");
        var lower = machine(test, pos.below(), Machine.TANK).logistics.tank;
        machine(test, pos.above(), Machine.IRON_TANK);
        be.energy = 6432;
        run(be, 1);
        test.assertTrue(be.progress == 0 && be.energy == 6432, "Portable tank cannot replace machine tank");
        var upper = machine(test, pos.above(), Machine.TANK).logistics.tank;
        run(be, 1);
        test.assertTrue(be.progress == 1, "Both tanks ready");
        upper.fill(new FluidStack(OXYGEN.source.get(), 23988), EXECUTE);
        run(be, 1);
        test.assertTrue(be.progress == 0 && be.energy == 6400 && lower.isEmpty(), "Missing 1 mB resets progress");
        upper.drain(1, EXECUTE);
        run(be, 199);
        test.assertTrue(be.progress == 199 && lower.isEmpty(), "Delay until tick 200");
        run(be, 1);
        test.assertTrue(be.energy == 0 && process.input.isEmpty() && lower.getFluid().is(HYDROGEN.source.get())
                && lower.getFluidAmount() == 26 && upper.getFluidAmount() == 24000, "Hydrogen below and oxygen above");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void bioLine(GameTestHelper test) {
        var pos = pos(test);
        var canner = machine(test, pos.west(2), Machine.CANNER);
        canner.mode = 3;
        canner.energy = 800;
        canner.canner.input.fill(new FluidStack(Fluids.WATER, 1000), EXECUTE);
        canner.setItem(0, new ItemStack(Canning.item("bio_chaff")));
        run(canner, 200);
        var feed = pipe(test, pos.west(), 7);
        feed.connect(Direction.WEST, true);
        feed.connect(Direction.EAST, true);
        feed.attach(Direction.WEST, 2);
        var vat = machine(test, pos, Machine.FERMENTER);
        for (int i = 0; i < 8; i++) feed.tick();
        var processor = vat.logistics.processor;
        test.assertTrue(processor.input.getFluidAmount() == 1000 && canner.canner.output.isEmpty(), "Biomass from canner");
        var heater = machine(test, pos.north(), Machine.ELECTRIC_HEAT_GENERATOR);
        test.getLevel().setBlockAndUpdate(pos.north(), heater.getBlockState().setValue(MachineBlock.FACING, Direction.SOUTH));
        for (int i = 0; i < 11; i++) if (i != 1) heater.setItem(i, new ItemStack(Materials.COIL.get()));
        heater.energy = 4000;
        for (int i = 0; i < 40; i++) {
            run(heater, 1);
            run(vat, 1);
        }
        test.assertTrue(heater.energy == 0 && processor.output.getFluidAmount() == 400
                && processor.input.getFluidAmount() == 980, "Ten coils yield 100 hU per tick");
        var outlet = pipe(test, pos.east(), 7);
        outlet.connect(Direction.WEST, true);
        outlet.connect(Direction.EAST, true);
        outlet.attach(Direction.WEST, 2);
        var bottler = machine(test, pos.east(2), Machine.FLUID_BOTTLER);
        for (int i = 0; i < 4; i++) outlet.tick();
        bottler.energy = 200;
        bottler.setItem(7, new ItemStack(Materials.CELL.get()));
        run(bottler, 100);
        var content = bottler.getItem(7).get(IC2Port.FLUID.get());
        test.assertTrue(content != null && content.getAmount() == 400 && content.copy().is(BIOGAS.source.get())
                && processor.output.isEmpty() && bottler.logistics.tank.isEmpty(), "Biogas in partial cell");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void fermenterLimits(GameTestHelper test) {
        var pos = pos(test);
        var vat = machine(test, pos, Machine.FERMENTER);
        var heater = machine(test, pos.north(), Machine.ELECTRIC_HEAT_GENERATOR);
        test.getLevel().setBlockAndUpdate(pos.north(), heater.getBlockState().setValue(MachineBlock.FACING, Direction.SOUTH));
        var processor = vat.logistics.processor;
        processor.input.fill(new FluidStack(BIOMASS.source.get(), 20), EXECUTE);
        processor.output.fill(new FluidStack(BIOGAS.source.get(), 1601), EXECUTE);
        vat.heat = 3950;
        heater.heat = 100;
        run(vat, 1);
        test.assertTrue(heater.heat == 100 && vat.heat == 3950, "Insufficient output space");
        vat.setItem(2, new ItemStack(Materials.CELL.get()));
        run(vat, 1);
        test.assertTrue(vat.getItem(3).is(Materials.FILLED_CELL.get()) && processor.output.getFluidAmount() == 1001
                && vat.heat == 50 && heater.heat == 0, "Fill cell before work and retain heat remainder");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void fermentation(GameTestHelper test) {
        var pos = pos(test);
        var be = machine(test, pos, Machine.FERMENTER);
        var process = be.logistics.processor;
        var heater = machine(test, pos.north(), Machine.ELECTRIC_HEAT_GENERATOR);
        test.getLevel().setBlockAndUpdate(pos.north(), heater.getBlockState().setValue(MachineBlock.FACING, Direction.SOUTH));
        test.assertTrue(process.fill(new FluidStack(Fluids.WATER, 1), EXECUTE) == 0, "Reject water");
        process.fill(new FluidStack(BIOMASS.source.get(), 500), EXECUTE);
        for (int i = 0; i < 25; i++) {
            for (int tick = 0; tick < 39; tick++) {
                heater.heat = 100;
                run(be, 1);
            }
            test.assertTrue(be.heat == 3900 && process.output.isEmpty(), "Heat before completion");
            if (i == 0) {
                var provider = test.getLevel().registryAccess();
                var saved = be.saveWithoutMetadata(provider);
                be.heat = 0;
                be.loadWithComponents(saved, provider);
                test.assertTrue(be.heat == 3900, "Persist heat");
            }
            heater.heat = 100;
            run(be, 1);
            var result = process.drain(1000, EXECUTE);
            test.assertTrue(result.is(BIOGAS.source.get()) && result.getAmount() == 400, "400 mB biogas per cycle");
        }
        test.assertTrue(be.progress == 500 && process.input.isEmpty() && be.getItem(4).isEmpty(), "Fertilizer delayed");
        run(be, 1);
        test.assertTrue(be.getItem(4).is(Materials.FERTILIZER.get()) && be.progress == 0, "Fertilizer next tick");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void distillation(GameTestHelper test) {
        test.assertTrue(FluidProcessor.period(true, true) == 36 && FluidProcessor.period(false, true) == 144
                && FluidProcessor.period(false, false) == 72, "Hot takes priority");
        test.assertTrue(FluidProcessor.sunlight(0, 1, 1, false, 15) <= 0.5F
                && FluidProcessor.sunlight(0, 1, 1, true, 15) == 1F
                && FluidProcessor.sunlight((float) Math.PI, 0, 0, true, 15) == 0, "Thunder, sand and night");
        var be = machine(test, pos(test), Machine.SOLAR_DISTILLER);
        var processor = be.logistics.processor;
        be.setItem(0, new ItemStack(Items.WATER_BUCKET));
        processor.period = 72;
        processor.clock = 70;
        run(be, 1);
        test.assertTrue(processor.input.getFluidAmount() == 1000 && be.getItem(1).is(Items.BUCKET)
                && processor.output.isEmpty(), "Drain before solar check");
        run(be, 1);
        test.assertTrue(processor.clock == 0 && processor.input.getFluidAmount() == 999
                && processor.output.getFluid().is(DISTILLED_WATER.source.get()) && processor.output.getFluidAmount() == 1,
                "One mB at daylight");
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        var menu = new LogisticsMenu(1, player.getInventory(), be.machine, be);
        test.assertTrue(menu.slots.size() == 42, "Only two visible upgrade slots");
        player.getInventory().setItem(9, new ItemStack(Machine.FLUID_EJECTOR.get()));
        menu.quickMoveStack(player, 6);
        test.assertTrue(be.getItem(4).is(Machine.FLUID_EJECTOR.get()) && be.getItem(6).isEmpty(), "Visible upgrade only");
        test.succeed();
    }
}
