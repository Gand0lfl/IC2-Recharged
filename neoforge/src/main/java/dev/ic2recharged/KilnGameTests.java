package dev.ic2recharged;

import java.util.ArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static dev.ic2recharged.IndustrialFluids.Liquid.*;
import static dev.ic2recharged.Machine.*;
import static dev.ic2recharged.TransportGameTests.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

@GameTestHolder(IC2Port.MOD_ID)
@PrefixGameTestTemplate(false)
public class KilnGameTests {
    private record Oven(BlockPos center, MachineEntity controller, MachineEntity hatch, MachineEntity grate) {
        void run(int ticks) {
            for (int i = 0; i < ticks; i++)
                MachineEntity.tick(controller.getLevel(), controller.getBlockPos(), controller.getBlockState(), controller);
        }
    }

    private static Oven build(GameTestHelper test, Direction front) {
        var world = test.getLevel();
        var center = test.absolutePos(new BlockPos(4, 4, 4));
        for (var pos : BlockPos.betweenClosed(center.offset(-1, -1, -1), center.offset(1, 1, 1)))
            world.setBlockAndUpdate(pos, pos.equals(center) ? Blocks.AIR.defaultBlockState() : Materials.REFRACTORY.get().defaultBlockState());
        var face = BlockStateProperties.ATTACH_FACE;
        world.setBlockAndUpdate(center.above(), COKE_KILN_HATCH.block.get().defaultBlockState().setValue(face, AttachFace.FLOOR));
        world.setBlockAndUpdate(center.below(), COKE_KILN_GRATE.block.get().defaultBlockState().setValue(face, AttachFace.CEILING));
        world.setBlockAndUpdate(center.relative(front), COKE_KILN.block.get().defaultBlockState().setValue(MachineBlock.FACING, front));
        var controller = (MachineEntity) world.getBlockEntity(center.relative(front));
        controller.logistics.kiln.clock = 1;
        return new Oven(center, controller, (MachineEntity) world.getBlockEntity(center.above()),
                (MachineEntity) world.getBlockEntity(center.below()));
    }

    @GameTest(template = "grove")
    public static void kilnProducts(GameTestHelper test) {
        var oven = build(test, Direction.WEST);
        oven.hatch.setItem(0, new ItemStack(Items.COAL, 2));
        oven.run(1799);
        test.assertTrue(oven.controller.progress == 1780 && oven.hatch.getItem(0).getCount() == 2, "No premature consumption");
        oven.run(1);
        var output = oven.controller.getItem(0);
        test.assertTrue(output.is(Canning.item("coke")) && oven.hatch.getItem(0).getCount() == 1
                && oven.grate.logistics.tank.getFluidAmount() == 500, "Coal and creosote");
        oven.hatch.setItem(0, new ItemStack(Items.OAK_LOG));
        oven.run(20);
        test.assertTrue(oven.controller.progress == 0, "Incompatible output");
        oven.controller.removeItem(0, 1);
        oven.run(1800);
        test.assertTrue(oven.controller.getItem(0).is(Items.CHARCOAL) && oven.hatch.isEmpty()
                && oven.grate.logistics.tank.getFluidAmount() == 750, "Wood and creosote");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void kilnStructure(GameTestHelper test) {
        var oven = build(test, Direction.EAST);
        var be = oven.controller;
        oven.hatch.setItem(0, new ItemStack(Items.COAL));
        oven.run(60);
        oven.hatch.removeItem(0, 1);
        oven.run(40);
        test.assertTrue(be.progress == 60 && !be.getBlockState().getValue(MachineBlock.LIT), "Empty hatch pauses");
        oven.hatch.setItem(0, new ItemStack(Materials.LOG.get()));
        oven.run(20);
        test.assertTrue(be.progress == 20, "Changed recipe restarts with rubber wood");
        test.getLevel().setBlockAndUpdate(oven.center, Blocks.STONE.defaultBlockState());
        oven.run(19);
        test.assertTrue(be.progress == 20, "Structure checked every second");
        oven.run(1);
        test.assertTrue(be.progress == 0, "Middle must be air");
        test.getLevel().setBlockAndUpdate(oven.center, Blocks.AIR.defaultBlockState());
        oven.run(40);
        test.assertTrue(be.progress == 40, "Repaired oven");
        test.getLevel().setBlockAndUpdate(oven.center.above().north().west(), Blocks.BRICKS.defaultBlockState());
        oven.run(20);
        test.assertTrue(be.progress == 0, "Wrong roof corner");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void kilnAutomation(GameTestHelper test) {
        var oven = build(test, Direction.SOUTH);
        var level = test.getLevel();
        var items = Capabilities.ItemHandler.BLOCK;
        var fluids = Capabilities.FluidHandler.BLOCK;
        var input = new ItemStack(Items.COAL);
        var hatch = level.getCapability(items, oven.center.above(), Direction.UP);
        test.assertTrue(!level.getCapability(items, oven.center.above(), Direction.EAST).insertItem(0, input, true).isEmpty()
                && hatch.insertItem(0, input, false).isEmpty() && hatch.extractItem(0, 1, true).isEmpty(), "Hatch direction");
        var grate = level.getCapability(fluids, oven.center.below(), Direction.DOWN);
        var tar = new FluidStack(CREOSOTE.source.get(), 64000);
        test.assertTrue(level.getCapability(fluids, oven.center.below(), Direction.UP) == null
                && grate.fill(tar, EXECUTE) == 0, "Drain only at bottom");
        oven.run(40);
        oven.grate.logistics.tank.setFluid(tar.copyWithAmount(63501));
        oven.run(20);
        test.assertTrue(oven.controller.progress == 40 && !oven.hatch.isEmpty(), "One mB short pauses the batch");
        grate.drain(1, EXECUTE);
        var registry = level.registryAccess();
        var saved = oven.controller.saveWithoutMetadata(registry);
        oven.controller.progress = 0;
        oven.controller.loadWithComponents(saved, registry);
        oven.run(1760);
        var out = level.getCapability(items, oven.controller.getBlockPos(), Direction.SOUTH);
        test.assertTrue(out.extractItem(0, 1, false).is(Canning.item("coke")) && grate.getFluidInTank(0).getAmount() == 64000,
                "Exact fit and output extraction");
        var generator = machine(test, oven.center.below(2), SEMIFLUID_GENERATOR);
        TransferUpgrade.transferFluid(grate, generator.logistics.fluidPort(Direction.UP), 3);
        generator.logistics.generation.tick();
        test.assertTrue(generator.energy == 8 && generator.fuel == 1 && grate.getFluidInTank(0).getAmount() == 63997,
                "Creosote feeds semifluid generator");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void refractoryCrafting(GameTestHelper test) {
        recipe(test, "ABABCBABA", "refractory_bricks", 1, "minecraft:clay_ball", "minecraft:brick", "minecraft:water_bucket");
        recipe(test, "AAABCBADA", "steam_repressurizer", 1, "iron_casing", "tank", "copper_boiler", "heat_conductor");
        recipe(test, "AAABCBADA", "steam_repressurizer", 1, "iron_casing", "iron_tank", "copper_boiler", "heat_conductor");
        var world = test.getLevel();
        var slots = new ArrayList<ItemStack>();
        for (int i = 0; i < 9; i++) slots.add(new ItemStack(i % 2 == 0 ? Items.CLAY_BALL : Items.BRICK));
        var cell = FluidUtil.getFluidHandler(new ItemStack(Materials.CELL.get())).orElseThrow();
        cell.fill(new FluidStack(Fluids.WATER, 999), EXECUTE);
        slots.set(4, cell.getContainer().copy());
        test.assertTrue(world.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, CraftingInput.of(3, 3, slots), world).isEmpty(),
                "Partial water container");
        cell.fill(new FluidStack(Fluids.WATER, 1), EXECUTE);
        slots.set(4, cell.getContainer());
        var grid = CraftingInput.of(3, 3, slots);
        var recipe = world.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, world).orElseThrow().value();
        test.assertTrue(recipe.getRemainingItems(grid).get(4).is(Materials.CELL.get()), "Empty cell returned");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void steamRepressurizer(GameTestHelper test) {
        var pos = test.absolutePos(new BlockPos(4, 4, 4));
        var be = machine(test, pos, STEAM_REPRESSURIZER);
        var source = machine(test, pos.north(), RT_HEAT_GENERATOR);
        test.getLevel().setBlockAndUpdate(pos.north(), source.getBlockState().setValue(MachineBlock.FACING, Direction.SOUTH));
        source.heat = 8;
        var p = be.logistics.processor;
        var cycle = be.logistics.cycle;
        p.fill(new FluidStack(STEAM.source.get(), 29), EXECUTE);
        cycle.repressurize(p, Fluids.EMPTY);
        test.assertTrue(source.heat == 8 && p.input.getFluidAmount() == 29, "No external steam");
        // Stand-in for a third-party output fluid, only in this test.
        cycle.repressurize(p, Fluids.WATER);
        test.assertTrue(source.heat == 6 && p.input.getFluidAmount() == 9 && p.drain(1000, EXECUTE).getAmount() == 32, "16 per ten");
        p.input.drain(9, EXECUTE);
        p.fill(new FluidStack(SUPERHEATED_STEAM.source.get(), 20), EXECUTE);
        p.output.fill(new FluidStack(Fluids.WATER, 9969), EXECUTE);
        cycle.repressurize(p, Fluids.WATER);
        test.assertTrue(be.heat == 2 && p.input.getFluidAmount() == 20, "Do not split output portions");
        p.drain(10000, EXECUTE);
        cycle.repressurize(p, Fluids.WATER);
        test.assertTrue(source.heat == 4 && be.heat == 0 && p.output.getFluidAmount() == 64, "32 per ten using stored heat");
        test.succeed();
    }
}
