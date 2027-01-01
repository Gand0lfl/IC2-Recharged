package dev.ic2recharged;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static dev.ic2recharged.TransportGameTests.*;
import static dev.ic2recharged.Machine.*;

@GameTestHolder(IC2Port.MOD_ID)
@PrefixGameTestTemplate(false)
public class KineticGameTests {
    private static BlockPos center(GameTestHelper test) {
        return test.absolutePos(new BlockPos(4, 4, 4));
    }

    @GameTest(template = "grove")
    public static void rotorRecipes(GameTestHelper test) {
        recipe(test, "ABABCBABA", "water_generator", 2, "minecraft:stick", "minecraft:oak_planks", "generator");
        recipe(test, "A A B A A", "wind_generator", 1, "minecraft:iron_ingot", "generator");
        recipe(test, " A ABA A ", "reactor_chamber", 1, "lead_plate", "machine");
        recipe(test, "AAAABAACA", "rt_generator", 1, "iron_casing", "reactor_chamber", "generator");
        recipe(test, "AAABCDAAA", "kinetic_generator", 1, "iron_casing", "generator", "electric_motor", "iron_shaft");
        recipe(test, "ABAACAADA", "electric_kinetic_generator", 1, "iron_casing", "re_battery", "iron_shaft", "electric_motor");
        recipe(test, "ABA", "wind_kinetic_generator", 1, "iron_shaft", "machine");
        recipe(test, "A A B A A", "water_kinetic_generator", 1, "iron_shaft", "machine");
        for (Rotor rotor : Rotor.values()) {
            String shaft = switch (rotor) {
                case WOOD -> "minecraft:iron_ingot";
                case BRONZE -> "bronze_shaft";
                case IRON, STEEL -> "iron_shaft";
                case CARBON -> "steel_shaft";
            };
            recipe(test, " A ABA A ", "rotor_" + rotor.id(), 1, rotor.id() + "_rotor_blade", shaft);
        }
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void waterMill(GameTestHelper test) {
        var pos = center(test);
        var be = machine(test, pos, WATER_GENERATOR);
        var gen = be.logistics.generation;
        for (var side : Direction.values()) test.getLevel().setBlockAndUpdate(pos.relative(side), Blocks.WATER.defaultBlockState());
        gen.scan();
        gen.ticker = 0;
        for (int i = 0; i < 17; i++) gen.tick();
        test.assertTrue(be.energy == 1 && gen.microStorage == 2, "Six water blocks, 17 ticks");
        var bucket = new ItemStack(Items.WATER_BUCKET);
        test.assertTrue(be.canPlaceItem(1, bucket) && !be.canPlaceItemThroughFace(1, bucket, Direction.UP), "Manual fuel only");
        be.setItem(1, bucket);
        gen.tick();
        test.assertTrue(be.energy == 2 && be.fuel == 499 && be.getItem(1).is(Items.BUCKET), "Water bucket returns container");
        for (int i = 0; i < 499; i++) gen.tick();
        test.assertTrue(be.energy == 4 && be.fuel == 0, "Full buffer still consumes water");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void windMill(GameTestHelper test) {
        test.assertTrue(Wind.profile(256, 64, 0) == 0 && Wind.profile(256, 64, 160) == 1
                && Wind.profile(256, 64, 288) == 0, "WindSim height coefficients");
        var be = machine(test, center(test), WIND_GENERATOR);
        var gen = be.logistics.generation;
        gen.ticker = 126;
        gen.tick();
        test.assertTrue(be.energy == 4 && be.angularSpeed == 0.4F, "Initial production");
        gen.surroundings = 567;
        gen.tick();
        test.assertTrue(be.energy == 4 && be.angularSpeed == 0, "Obstructed at 128 ticks");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void isotopePower(GameTestHelper test) {
        var be = machine(test, center(test), RT_GENERATOR);
        var pellet = new ItemStack(Canning.item("nuclear_rtg_pellet"));
        for (int i = 0; i < 6; i++) {
            test.assertTrue(be.canPlaceItem(i, pellet), "Pellet slot " + i);
            be.setItem(i, pellet.copy());
            be.logistics.generation.tick();
            test.assertTrue(be.energy == (2 << i) - 1, "Exponential output " + i);
        }
        be.energy = 19999;
        be.logistics.generation.tick();
        test.assertTrue(be.energy == 20000 && be.getItem(0).getCount() == 1, "Clamp and retain pellets");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void rotorSpace(GameTestHelper test) {
        var pos = center(test);
        var be = machine(test, pos, WIND_KINETIC_GENERATOR);
        var wood = new ItemStack(Canning.item("rotor_wood"));
        test.assertTrue(be.canPlaceItem(0, wood) && !Kinetics.accepts(WATER_KINETIC_GENERATOR, 0, wood), "Gearbox material");
        be.setItem(0, wood);
        var axis = be.getBlockState().getValue(MachineBlock.FACING);
        test.assertTrue(be.kinetics.scan(5, true) == 0, "Clear rotor plane");
        test.getLevel().setBlockAndUpdate(pos.relative(axis).above(2), Blocks.STONE.defaultBlockState());
        be.kinetics.clock = 0;
        test.assertTrue(!be.kinetics.tick() && be.angularSpeed == 0 && be.diameter == 5, "Blocked edge");
        test.assertTrue(Kinetics.wear(Rotor.WOOD, 9.99) == 0 && Kinetics.wear(Rotor.WOOD, 10) == 1
                && Kinetics.wear(Rotor.WOOD, 60) == 1 && Kinetics.wear(Rotor.WOOD, 60.01) == 4, "Wind limits");
        test.assertTrue(Kinetics.tide(3000, 200, 1) == 2 && Kinetics.tide(9000, 200, 0.75) == -1.5F, "Tide reversal");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void kineticBuffer(GameTestHelper test) {
        var motor = machine(test, center(test), ELECTRIC_KINETIC_GENERATOR);
        var out = HeatPortBlock.port(motor.getBlockState());
        motor.energy = 300;
        motor.kinetics.tick();
        test.assertTrue(motor.energy == 50 && motor.kinetics.ku == 1000 && motor.kinetics.output() == 0, "No motors");
        motor.setItem(0, new ItemStack(Canning.item("electric_motor")));
        test.assertTrue(motor.kinetics.drawKineticEnergy(out.getOpposite(), 1000, false) == 0 && !motor.acceptsEnergy(out), "Motor face");
        test.assertTrue(motor.kinetics.drawKineticEnergy(out, 500, true) == 100 && motor.kinetics.ku == 1000, "Simulated draw");
        motor.kinetics.drawKineticEnergy(out, 1, false);
        test.assertTrue(!motor.kinetics.tick() && motor.kinetics.ku == 999, "Strict room threshold");
        motor.kinetics.drawKineticEnergy(out, 99, false);
        motor.kinetics.tick();
        test.assertTrue(motor.energy == 25 && motor.kinetics.ku == 1000, "4 KU per EU");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void kineticSlots(GameTestHelper test) {
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var be = machine(test, center(test), ELECTRIC_KINETIC_GENERATOR);
        var menu = new LogisticsMenu(1, player.getInventory(), be.machine, be);
        var motor = new ItemStack(Canning.item("electric_motor"));
        for (int i = 0; i < 10; i++) {
            var slot = menu.getSlot(i);
            test.assertTrue(slot.mayPlace(motor) && slot.getMaxStackSize() == 1, "Motor slot " + i);
            slot.set(motor.copy());
        }
        test.assertTrue(be.kinetics.bandwidth() == 1000 && !menu.getSlot(10).mayPlace(motor)
                && menu.getSlot(10).mayPlace(new ItemStack(Items.REDSTONE)), "Separate discharge slot");
        var rt = machine(test, center(test).east(), RT_GENERATOR);
        var charge = new ItemStack(IC2Port.BATTERIES.getFirst().get());
        test.assertTrue(rt.canPlaceItemThroughFace(6, charge, Direction.UP), "Inherited automated charge slot");
        rt.setItem(6, charge);
        rt.energy = 32;
        rt.logistics.generation.tick();
        test.assertTrue(rt.energy == 0 && charge.getOrDefault(IC2Port.EU.get(), 0.0) == 32, "RTG charge");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void handCrank(GameTestHelper test) {
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var crank = machine(test, center(test), MANUAL_KINETIC_GENERATOR).kinetics;
        player.getFoodData().setFoodLevel(6);
        crank.click(player);
        test.assertTrue(crank.ku == 0, "Hunger threshold");
        player.getFoodData().setFoodLevel(7);
        for (int i = 0; i < 10; i++) {
            crank.click(player);
            test.assertTrue(crank.drawKineticEnergy(Direction.UP, 400, false) == 400, "Manual input");
        }
        crank.click(player);
        test.assertTrue(crank.ku == 0, "Ten activations per tick");
        crank.tick();
        for (int i = 0; i < 3; i++) crank.click(player);
        test.assertTrue(crank.ku == 1000, "Manual buffer limit");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void kineticNetwork(GameTestHelper test) {
        var pos = center(test);
        var converter = machine(test, pos, KINETIC_GENERATOR);
        Direction front = HeatPortBlock.port(converter.getBlockState());
        var hand = machine(test, pos.relative(front), MANUAL_KINETIC_GENERATOR);
        hand.kinetics.ku = 401;
        test.assertTrue(converter.offer() == 100.25 && !converter.emits(front) && converter.outputVoltage() == 128, "Front intake");
        converter.drawEU(0.1);
        test.assertTrue(hand.kinetics.ku == 400 && converter.energy == 0, "Round consumed KU upward");
        test.runAfterDelay(5, () -> {
            test.assertTrue(hand.kinetics.ku == 400, "Idle converter leaves KU untouched");
            var sink = machine(test, pos.east(), MFSU);
            test.runAfterDelay(8, () -> {
                test.assertTrue(hand.kinetics.ku == 0 && sink.energy == 100, "400 KU to grid, received " + sink.energy);
                test.succeed();
            });
        });
    }
}
