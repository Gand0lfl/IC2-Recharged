package dev.ic2recharged;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static dev.ic2recharged.IndustrialFluids.Liquid.*;
import static dev.ic2recharged.TransportGameTests.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

@GameTestHolder(IC2Port.MOD_ID)
@PrefixGameTestTemplate(false)
public class GenerationGameTests {
    private static BlockPos pos(GameTestHelper test) { return test.absolutePos(new BlockPos(4, 3, 4)); }
    private static void run(MachineEntity be, int ticks) {
        for (int i = 0; i < ticks; i++)
            MachineEntity.tick(be.getLevel(), be.getBlockPos(), be.getBlockState(), be);
    }

    @GameTest(template = "grove")
    public static void generatorRecipes(GameTestHelper test) {
        recipe(test, "ABAABACDC", "geo_generator", 1, "minecraft:glass", "fluid_cell", "iron_casing", "generator");
        recipe(test, "ABABABCDC", "solar_generator", 1, "coal_dust", "minecraft:glass", "circuit", "generator");
        recipe(test, "ABABCBABA", "semifluid_generator", 1, "iron_casing", "fluid_cell", "geo_generator");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void geothermal(GameTestHelper test) {
        var be = machine(test, pos(test), Machine.GEO_GENERATOR);
        var tank = be.logistics.tank;
        test.assertTrue(!be.canPlaceItem(0, new ItemStack(Items.WATER_BUCKET)), "Reject water");
        be.setItem(0, new ItemStack(Items.LAVA_BUCKET));
        run(be, 1);
        test.assertTrue(be.energy == 0 && tank.getFluidAmount() == 1000 && be.getItem(2).is(Items.BUCKET),
                "Container is drained after the generation step");
        run(be, 120);
        test.assertTrue(be.energy == 2400 && tank.getFluidAmount() == 760, "Two mB per 20 EU");
        be.energy = 2381;
        run(be, 1);
        test.assertTrue(be.energy == 2381 && tank.getFluidAmount() == 760, "Need space for the full tick");
        var cell = new ItemStack(IC2Port.BATTERIES.getFirst().get());
        be.setItem(1, cell);
        run(be, 1);
        test.assertTrue(cell.getOrDefault(IC2Port.EU.get(), 0.0) == 100 && be.energy == 2301
                && tank.getFluidAmount() == 758, "Charge before burning fuel");
        test.assertTrue(!be.canPlaceItem(1, new ItemStack(IC2Port.BATTERIES.get(1).get())), "Only tier 1");
        be.removeItem(1, 1);
        be.energy = 0;
        tank.setFluid(new FluidStack(Fluids.LAVA, 1));
        run(be, 1);
        test.assertTrue(be.energy == 0 && tank.getFluidAmount() == 1 && tank.drain(1, EXECUTE).isEmpty(),
                "Preserve single mB and disallow external drain");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void solarDay(GameTestHelper test) {
        var be = machine(test, pos(test), Machine.SOLAR_GENERATOR);
        double clear = day(be, 0, false, 15);
        double storm = day(be, 1, false, 15);
        test.assertTrue(Math.abs(clear - 12462.76) < 0.1 && Math.abs(storm - 5890.60) < 0.1, "Day totals " + clear + ", " + storm);
        test.assertTrue(day(be, 1, true, 15) == clear && day(be, 0, false, 0) == 0, "Sandy climate and complete shade");
        test.succeed();
    }

    // Fixed starting phase, empty the buffer every tick without moving the test world's clock.
    private static double day(MachineEntity be, float weather, boolean sandy, int light) {
        var panel = be.logistics.generation;
        var dimension = be.getLevel().dimensionType();
        panel.ticker = 0;
        panel.light = -1;
        double total = 0;
        for (int tick = 1; tick <= 24000; tick++) {
            int time = tick == 1 ? 0 : tick;
            be.energy = 0;
            panel.solar(() -> FluidProcessor.sunlight(dimension.timeOfDay(time) * (float) (2 * Math.PI),
                    weather, weather, sandy, light));
            total += be.energy;
        }
        return total;
    }

    @GameTest(template = "grove")
    public static void solarTiming(GameTestHelper test) {
        var be = machine(test, pos(test), Machine.SOLAR_GENERATOR);
        var gen = be.logistics.generation;
        gen.ticker = 0;
        gen.activityClock = 0;
        gen.light = 0.375F;
        run(be, 3);
        test.assertTrue(be.energy == 1.125 && !be.getBlockState().getValue(MachineBlock.LIT), "Fractional daylight");
        run(be, 124);
        test.assertTrue(be.energy == 2 && gen.light == 0.375F, "Two EU capacity, light held for 127 ticks");
        run(be, 1);
        test.assertTrue(gen.light == FluidProcessor.skyLight(be), "Resample on tick 128");
        gen.light = 1;
        run(be, 128);
        test.assertTrue(!be.getBlockState().getValue(MachineBlock.LIT), "Activity still delayed");
        run(be, 1);
        test.assertTrue(be.getBlockState().getValue(MachineBlock.LIT), "Previous 256 ticks determine active state");
        gen.light = 0;
        var cell = new ItemStack(IC2Port.BATTERIES.getFirst().get());
        be.setItem(0, cell);
        run(be, 1);
        test.assertTrue(be.energy == 0 && cell.getOrDefault(IC2Port.EU.get(), 0.0) == 2, "Charge after sundown");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void semifluid(GameTestHelper test) {
        var be = machine(test, pos(test), Machine.SEMIFLUID_GENERATOR);
        var tank = be.logistics.tank;
        test.assertTrue(tank.fill(new FluidStack(BIOMASS.source.get(), 100), EXECUTE) == 0, "ic2biomass requires fermentation");
        tank.fill(new FluidStack(CREOSOTE.source.get(), 2), EXECUTE);
        run(be, 1);
        test.assertTrue(be.fuel == 6 && tank.isEmpty() && be.energy == 0, "Retain insufficient fuel");
        tank.fill(new FluidStack(CREOSOTE.source.get(), 3), EXECUTE);
        run(be, 1);
        test.assertTrue(be.fuel == 7 && be.energy == 8, "Ceiling consumption and energy remainder");
        var registry = test.getLevel().registryAccess();
        var saved = be.saveWithoutMetadata(registry);
        be.fuel = 0;
        be.loadWithComponents(saved, registry);
        test.assertTrue(be.fuel == 7, "Persist unconverted fuel");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void biogasPower(GameTestHelper test) {
        var pos = pos(test);
        var vat = machine(test, pos.west(2), Machine.FERMENTER);
        vat.logistics.processor.output.fill(new FluidStack(BIOGAS.source.get(), 400), EXECUTE);
        var pipe = pipe(test, pos.west(), 7);
        pipe.connect(Direction.WEST, true);
        pipe.attach(Direction.WEST, 2);
        pipe.connect(Direction.EAST, true);
        var be = machine(test, pos, Machine.SEMIFLUID_GENERATOR);
        for (int i = 0; i < 4; i++) pipe.tick();
        test.assertTrue(be.logistics.tank.getFluidAmount() == 400 && vat.logistics.processor.output.isEmpty(), "Biogas pipeline");
        run(be, 799);
        test.assertTrue(be.energy == 12784 && be.fuel == 16 && be.logistics.tank.isEmpty(), "Second half of last mB");
        run(be, 2);
        test.assertTrue(be.energy == 12800 && be.fuel == 0, "400 mB biogas produces 12800 EU");
        test.succeed();
    }
}
