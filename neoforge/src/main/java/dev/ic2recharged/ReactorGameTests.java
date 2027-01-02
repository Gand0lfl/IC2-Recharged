package dev.ic2recharged;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static dev.ic2recharged.Machine.*;
import static dev.ic2recharged.ReactorPart.wear;
import static dev.ic2recharged.TransportGameTests.*;

@GameTestHolder(IC2Port.MOD_ID)
@PrefixGameTestTemplate(false)
public class ReactorGameTests {
    private static MachineEntity reactor(GameTestHelper test) {
        return machine(test, test.absolutePos(new BlockPos(4, 3, 4)), NUCLEAR_REACTOR);
    }

    private static ItemStack part(String id) { return new ItemStack(Canning.item(id)); }

    @GameTest(template = "grove")
    public static void reactorRecipes(GameTestHelper test) {
        recipe(test, "ABACCCADA", "nuclear_reactor", 1, "dense_lead_plate", "advanced_circuit", "reactor_chamber", "generator");
        for (String id : List.of("uranium_fuel_rod", "mox_fuel_rod")) {
            recipe(test, "ABA", "dual_" + id, 1, id, "iron_plate");
            recipe(test, "ABACBCABA", "quad_" + id, 1, id, "iron_plate", "copper_plate");
            recipe(test, " A CBC A ", "quad_" + id, 1, "dual_" + id, "iron_plate", "copper_plate");
            var used = part(id);
            wear(used, 1);
            var input = CraftingInput.of(3, 1, List.of(used, part("iron_plate"), part(id)));
            var world = test.getLevel();
            test.assertTrue(world.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, world).isEmpty(),
                    "Spent cycles must not be reset by crafting a dual rod");
        }
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void reactorCoolingRecipes(GameTestHelper test) {
        var world = test.getLevel();
        var tin = part("tin_plate");
        var cell = part("filled_cell");
        var e = ItemStack.EMPTY;
        var input = CraftingInput.of(3, 3, List.of(e, tin, e, tin, cell, tin, e, tin, e));
        cell.set(IC2Port.FLUID.get(), SimpleFluidContent.copyOf(new FluidStack(IndustrialFluids.Liquid.COOLANT.source.get(), 1000)));
        var recipe = world.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, world).orElseThrow().value();
        test.assertTrue(recipe.assemble(input, world.registryAccess()).is(Canning.item("heat_storage"))
                && recipe.getRemainingItems(input).get(4).is(Materials.CELL.get()), "Return empty coolant cell");
        cell.set(IC2Port.FLUID.get(), SimpleFluidContent.copyOf(new FluidStack(IndustrialFluids.Liquid.COOLANT.source.get(), 999)));
        test.assertTrue(!recipe.matches(input, world), "Reject partial coolant");
        var lzh = part("lzh_condensator");
        wear(lzh, 90000);
        var lapis = new ItemStack(Items.LAPIS_LAZULI);
        var refill = CraftingInput.of(3, 1, List.of(lapis, lzh, lapis));
        var charge = world.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, refill, world).orElseThrow().value();
        test.assertTrue(wear(charge.assemble(refill, world.registryAccess())) == 10000 && wear(lzh) == 90000,
                "LZH counts occupied slots, preserves the input");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void reactorFuelLifetime(GameTestHelper test) {
        var be = reactor(test);
        var r = be.reactor;
        int index = 0;
        for (String prefix : List.of("", "dual_", "quad_")) {
            for (String fuel : List.of("uranium", "mox")) {
                var rod = part(prefix + fuel + "_fuel_rod");
                be.setItem(0, rod);
                be.heat = 0;
                r.cycle(3, false);
                test.assertTrue(r.output == 0 && wear(rod) == 0 && be.heat == 0, "Redstone off");
                r.cycle(3, true);
                int heat = new int[]{4, 24, 96}[index];
                float output = new int[]{1, 4, 12}[index] * (fuel.equals("mox") ? 1 + 4f * heat / 10000 : 1);
                test.assertTrue(be.heat == heat && Math.abs(r.output - output) < .0001 && wear(rod) == 1, "Isolated " + rod);
                wear(rod, fuel.equals("mox") ? 9999 : 19999);
                r.cycle(3, true);
                test.assertTrue(be.getItem(0).is(Canning.item("nuclear_depleted_" + prefix + fuel))
                        && be.heat == 2 * heat && r.output > 0, "Last cycle " + rod);
            }
            index++;
        }
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void reactorPulseOrder(GameTestHelper test) {
        var be = reactor(test);
        var r = be.reactor;
        be.setItem(0, part("uranium_fuel_rod"));
        be.setItem(1, part("neutron_reflector"));
        wear(be.getItem(1), 29999);
        r.cycle(3, true);
        test.assertTrue(be.heat == 12 && r.output == 1 && be.getItem(1).isEmpty(), "Reflector wears out during heat pass");
        be.heat = 0;
        be.setItem(1, part("mox_fuel_rod"));
        be.setItem(9, part("heat_plating"));
        r.cycle(3, true);
        test.assertTrue(r.maxHeat == 12000 && be.heat == 24 && Math.abs(r.output - 4.016f) < .0001, "MOX receives pulses after plating");
        be.setItem(1, part("iridium_reflector"));
        be.setItem(9, part("heat_vent"));
        be.setItem(10, part("component_heat_vent"));
        r.cycle(3, true);
        test.assertTrue(r.output == 2 && be.heat == 24 && wear(be.getItem(9)) == 2 && r.emitted == 10, "Row order and cooling");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void reactorHeatExchange(GameTestHelper test) {
        var be = reactor(test);
        var r = be.reactor;
        be.heat = 5000;
        be.setItem(0, part("reactor_heat_exchanger"));
        be.setItem(1, part("overclocked_heat_vent"));
        r.cycle(3, false);
        test.assertTrue(be.heat == 4892 && wear(be.getItem(0)) == 72 && wear(be.getItem(1)) == 16 && r.emitted == 20,
                "Cooling continues without redstone");
        be.clearContent();
        be.setItem(0, part("uranium_fuel_rod"));
        be.setItem(1, part("rsh_condensator"));
        wear(be.getItem(1), 19999);
        be.setItem(9, part("heat_storage"));
        r.cycle(3, true);
        test.assertTrue(wear(be.getItem(1)) == 20000 && wear(be.getItem(9)) == 3, "Redistribute rejected heat");
        wear(be.getItem(9), 9996);
        r.cycle(3, true);
        test.assertTrue(wear(be.getItem(9)) == 10000, "Storage at limit survives");
        r.cycle(3, true);
        test.assertTrue(be.getItem(9).isEmpty() && be.heat == 4892, "Signed overflow in ItemReactorHeatStorage");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void reactorChambers(GameTestHelper test) {
        var be = reactor(test);
        var level = test.getLevel();
        var pos = be.getBlockPos();
        var r = be.reactor;
        test.assertTrue(r.width() == 3, "Base width");
        for (Direction side : Direction.values()) machine(test, pos.relative(side), REACTOR_CHAMBER);
        var handler = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.DOWN);
        test.assertTrue(handler.getSlots() == 54, "All six chambers connected");
        var rods = part("uranium_fuel_rod").copyWithCount(3);
        test.assertTrue(handler.insertItem(8, rods, false).getCount() == 2 && be.getItem(8).getCount() == 1,
                "Automation inserts exactly one rod");
        be.setItem(9, part("uranium_fuel_rod"));
        r.cycle(9, true);
        test.assertTrue(r.output == 2 && be.heat == 8, "No wrap between rows");
        var registry = level.registryAccess();
        var tag = be.saveWithoutMetadata(registry);
        be.clearContent();
        be.loadWithComponents(tag, registry);
        test.assertTrue(wear(be.getItem(8)) == 1 && be.heat == 8, "Persist component wear and core heat");
        var port = level.getCapability(Capabilities.ItemHandler.BLOCK, pos.east(), Direction.EAST);
        test.assertTrue(port.getSlots() == 54 && wear(port.getStackInSlot(8)) == 1, "Chamber exposes shared inventory");
        level.removeBlock(pos.above(), false);
        r.clock = 0;
        r.tick();
        test.assertTrue(r.width() == 8 && be.getItem(8).isEmpty() && !be.getItem(9).isEmpty(), "Eject inaccessible column");
        level.removeBlock(pos, false);
        test.assertTrue(level.isEmptyBlock(pos.east()), "Detached chamber drops itself");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void reactorCompleteFuelCycles(GameTestHelper test) {
        var be = reactor(test);
        be.setItem(0, part("uranium_fuel_rod"));
        be.setItem(1, part("heat_vent"));
        be.setItem(2, part("mox_fuel_rod"));
        be.setItem(11, part("heat_vent"));
        long eu = 0;
        for (int i = 1; i <= 20000; i++) {
            be.reactor.cycle(3, true);
            eu += Math.round(be.reactor.output * 100);
            if (i == 10000) test.assertTrue(be.getItem(2).is(Canning.item("nuclear_depleted_mox"))
                    && wear(be.getItem(0)) == 10000, "MOX expires halfway through the uranium lifetime");
        }
        test.assertTrue(eu == 3000000 && be.heat == 0 && be.getItem(0).is(Canning.item("nuclear_depleted_uranium")),
                "Two isolated rods with adequate cooling, total EU " + eu);
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void reactorMeltdown(GameTestHelper test) {
        var be = reactor(test);
        var pos = be.getBlockPos();
        var world = test.getLevel();
        machine(test, pos.east(), REACTOR_CHAMBER);
        be.setItem(0, part("containment_plating"));
        be.reactor.cycle(4, false);
        test.assertTrue(be.reactor.maxHeat == 10500 && Math.abs(be.reactor.blastPower() - 8.1f) < .001,
                "Containment affects both heat effects and blast");
        // Nine reflectors keep the test blast inside the structure.
        for (int i = 0; i < 9; i++) be.setItem(i / 3 * 9 + i % 3, part("neutron_reflector"));
        be.heat = 10000;
        be.reactor.clock = 0;
        MachineEntity.tick(world, pos, be.getBlockState(), be);
        test.assertTrue(world.isEmptyBlock(pos) && world.isEmptyBlock(pos.east()), "Meltdown removes hull and chamber");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void reactorSharedOutput(GameTestHelper test) {
        var be = reactor(test);
        var pos = be.getBlockPos();
        var chamber = machine(test, pos.east(), REACTOR_CHAMBER);
        var a = machine(test, pos.west(), MACERATOR);
        var b = machine(test, pos.east(2), MACERATOR);
        test.getLevel().setBlockAndUpdate(chamber.getBlockPos().above(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        be.setItem(0, part("uranium_fuel_rod"));
        be.reactor.clock = 0;
        // A private grid keeps unrelated world updates from shifting transfers across test tick boundaries.
        var grid = new EuGrid(test.getLevel());
        for (var node : List.of(be, chamber, a, b)) grid.add(node.getBlockPos());
        for (int tick = 1; tick <= 20; tick++) {
            MachineEntity.tick(test.getLevel(), pos, be.getBlockState(), be);
            grid.transfer();
            test.assertTrue(a.energy + b.energy == tick * 5, "Shared 5 EU/t at tick " + tick);
        }
        test.assertTrue(be.reactor.output == 1 && be.heat == 4 && wear(be.getItem(0)) == 1, "One cycle per 20 ticks");
        // Force all of the next packet through the chamber.
        a.energy = a.rates.capacity();
        test.assertTrue(a.demandedEnergy() == 0, "Hull-side sink is full");
        double before = b.energy;
        MachineEntity.tick(test.getLevel(), pos, be.getBlockState(), be);
        grid.transfer();
        test.assertTrue(be.heat == 8 && wear(be.getItem(0)) == 2 && b.energy == before + 5, "Chamber output on tick 21");
        test.succeed();
    }
}
