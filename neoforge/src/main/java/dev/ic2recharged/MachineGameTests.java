package dev.ic2recharged;

import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(IC2Port.MOD_ID)
@PrefixGameTestTemplate(false)
public class MachineGameTests {
    private static MachineEntity place(GameTestHelper test, Machine kind, int x) {
        var pos = test.absolutePos(new BlockPos(x, 2, 4));
        test.getLevel().setBlockAndUpdate(pos, kind.block.get().defaultBlockState());
        return (MachineEntity) test.getLevel().getBlockEntity(pos);
    }

    private static void run(int ticks, MachineEntity... machines) {
        for (int i = 0; i < ticks; i++)
            for (var be : machines)
                MachineEntity.tick(be.getLevel(), be.getBlockPos(), be.getBlockState(), be);
    }

    private static ItemStack item(String name) {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(IC2Port.MOD_ID, name)));
    }

    private static void output(GameTestHelper test, MachineEntity be, int slot, String name, int count) {
        var stack = be.getItem(slot);
        test.assertTrue(stack.is(item(name).getItem()) && stack.getCount() == count, name + " x" + count + ", got " + stack);
    }

    @GameTest(template = "grove")
    public static void copperProcessing(GameTestHelper test) {
        var mill = place(test, Machine.MACERATOR, 1);
        var wash = place(test, Machine.ORE_WASHING_PLANT, 3);
        var spin = place(test, Machine.CENTRIFUGE, 5);
        var furnace = place(test, Machine.ELECTRIC_FURNACE, 7);
        var recipes = test.getLevel().getRecipeManager();
        test.assertTrue(recipes.getAllRecipesFor(wash.machine.recipes(0)).size() == 8, "Washer recipe count");
        test.assertTrue(recipes.getAllRecipesFor(spin.machine.recipes(0)).size() == 26, "Centrifuge recipe count");
        test.assertTrue(wash.inputVoltage() == 32 && spin.inputVoltage() == 128, "Machine tiers");
        mill.setItem(0, new ItemStack(Items.RAW_COPPER));
        mill.energy = 600;
        run(300, mill);
        output(test, mill, 2, "crushed_copper", 2);
        wash.setItem(0, mill.removeItemNoUpdate(2));
        wash.energy = 16000;
        wash.setItem(9, new ItemStack(Items.WATER_BUCKET));
        run(1, wash);
        test.assertTrue(wash.progress == 0 && wash.tank.getFluidAmount() == 1000 && wash.getItem(10).is(Items.BUCKET),
                "Fill after processing");
        run(499, wash);
        test.assertTrue(wash.progress == 499 && wash.tank.getFluidAmount() == 1000, "Early water consumption");
        var registry = test.getLevel().registryAccess();
        var saved = wash.saveWithoutMetadata(registry);
        wash.tank.consume(1000);
        wash.loadWithComponents(saved, registry);
        run(2, wash);
        test.assertTrue(wash.progress == 0 && wash.energy == 8000 && wash.tank.isEmpty(), "Dry washer");
        wash.setItem(9, new ItemStack(Items.WATER_BUCKET));
        run(501, wash);
        output(test, wash, 2, "purified_copper", 2);
        output(test, wash, 7, "small_copper_dust", 4);
        output(test, wash, 8, "stone_dust", 2);
        spin.setItem(0, wash.removeItemNoUpdate(2));
        spin.energy = 48000;
        run(500, spin);
        test.assertTrue(spin.heat == 500 && spin.progress == 0 && spin.energy == 47500, "Initial warmup");
        run(1, spin);
        test.assertTrue(spin.heat == 501 && spin.progress == 1 && spin.energy == 47451, "Heat at set point");
        spin.energy += 1500;
        run(999, spin);
        test.assertTrue(spin.energy == 1 && spin.heat == 500, "Final cooling tick");
        output(test, spin, 2, "small_tin_dust", 2);
        output(test, spin, 7, "copper_dust", 2);
        furnace.setItem(0, spin.removeItemNoUpdate(7));
        furnace.energy = 600;
        run(200, furnace);
        test.assertTrue(furnace.getItem(2).is(Items.COPPER_INGOT) && furnace.getItem(2).getCount() == 2, "Copper yield");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void washerAutomation(GameTestHelper test) {
        var wash = place(test, Machine.ORE_WASHING_PLANT, 3);
        var port = test.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, wash.getBlockPos(), Direction.NORTH);
        var execute = FluidAction.EXECUTE;
        test.assertTrue(port.fill(new FluidStack(Fluids.LAVA, 1000), execute) == 0, "Lava accepted");
        test.assertTrue(port.fill(new FluidStack(Fluids.WATER, 9000), execute) == 8000
                && port.drain(1000, execute).isEmpty(), "Insert-only tank");
        wash.tank.consume(7000);
        wash.setItem(0, item("crushed_iron"));
        wash.setItem(8, new ItemStack(Items.DIRT));
        wash.setItem(9, new ItemStack(Items.WATER_BUCKET));
        wash.setItem(10, new ItemStack(Items.BUCKET, 16));
        wash.energy = 8000;
        run(1, wash);
        test.assertTrue(wash.energy == 8000 && wash.tank.getFluidAmount() == 1000 && wash.getItem(9).is(Items.WATER_BUCKET),
                "Blocked outputs must prevent processing and emptying");
        wash.setItem(8, ItemStack.EMPTY);
        run(500, wash);
        test.assertTrue(wash.canTakeItemThroughFace(7, wash.getItem(7), Direction.DOWN), "Byproduct extraction");
        output(test, wash, 8, "stone_dust", 1);
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void washerOverclock(GameTestHelper test) {
        var wash = place(test, Machine.ORE_WASHING_PLANT, 3);
        wash.setItem(3, new ItemStack(Machine.SPEED.get(), 19));
        wash.refreshRates();
        test.assertTrue(wash.rates.operations() == 2 && wash.rates.ticks() == 1, "Overclocked washer speed");
        wash.setItem(0, item("crushed_tin").copyWithCount(3));
        wash.tank.fill(new FluidStack(Fluids.WATER, 1999), FluidAction.EXECUTE);
        wash.energy = wash.rates.demand();
        run(1, wash);
        output(test, wash, 2, "purified_tin", 1);
        test.assertTrue(wash.energy == 0 && wash.tank.getFluidAmount() == 999, "Water check between operations");
        wash.tank.fill(new FluidStack(Fluids.WATER, 1001), FluidAction.EXECUTE);
        wash.energy = wash.rates.demand();
        run(1, wash);
        output(test, wash, 2, "purified_tin", 3);
        output(test, wash, 7, "small_tin_dust", 6);
        test.assertTrue(wash.energy == 0 && wash.tank.isEmpty() && wash.getItem(0).isEmpty(), "Double operation");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void centrifugePreheat(GameTestHelper test) {
        var spin = place(test, Machine.CENTRIFUGE, 4);
        var world = test.getLevel();
        var signal = spin.getBlockPos().above();
        world.setBlockAndUpdate(signal, net.minecraft.world.level.block.Blocks.REDSTONE_BLOCK.defaultBlockState());
        spin.energy = 30000;
        run(5001, spin);
        test.assertTrue(spin.heat == 5001 && spin.energy == 24999, "Redstone preheat");
        run(1, spin);
        test.assertTrue(spin.heat == 5000 && spin.energy == 24999, "Redstone cooling");
        world.removeBlock(signal, false);
        var saved = spin.saveWithoutMetadata(world.registryAccess());
        spin.heat = 0;
        spin.loadWithComponents(saved, world.registryAccess());
        spin.setItem(0, item("nuclear_uranium").copyWithCount(20));
        run(1, spin);
        test.assertTrue(spin.heat == 4001 && spin.progress == 1, "Clamp after recipe change");
        run(499, spin);
        output(test, spin, 2, "nuclear_uranium_238", 64);
        output(test, spin, 7, "nuclear_uranium_238", 48);
        output(test, spin, 8, "nuclear_uranium_235", 7);
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void inductionChannels(GameTestHelper test) {
        var be = place(test, Machine.INDUCTION_FURNACE, 3);
        test.assertTrue(be.inputVoltage() == 128 && be.rates.capacity() == 10000, "Induction tier");
        be.energy = 10000;
        be.setItem(0, new ItemStack(Items.RAW_IRON));
        be.setItem(3, new ItemStack(Items.RAW_GOLD));
        run(29, be);
        test.assertTrue(be.heat == 29 && be.progress == 0 && be.energy == 9536, "Cold start");
        run(1, be);
        test.assertTrue(be.progress == 1 && be.energy == 9520, "First progress");
        be.energy = 0;
        run(1, be);
        test.assertTrue(be.progress == 1 && be.heat == 26, "Pause on power loss");
        be.heat = 10000;
        be.energy = 1000;
        run(12, be);
        test.assertTrue(be.progress == 3997 && be.getItem(2).isEmpty(), "Integer rounding");
        run(1, be);
        test.assertTrue(be.progress == 4330 && be.getItem(4).isEmpty(), "Completion deferred");
        run(1, be);
        test.assertTrue(be.energy == 792 && be.getItem(2).is(Items.IRON_INGOT)
                && be.getItem(4).is(Items.GOLD_INGOT) && be.heat == 9996, "Parallel smelting");
        be.setItem(0, new ItemStack(Items.RAW_GOLD));
        be.setItem(3, new ItemStack(Items.RAW_GOLD));
        run(14, be);
        test.assertTrue(be.getItem(0).getCount() == 1 && be.getItem(4).getCount() == 2, "Blocked channel");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void furnaceInverter(GameTestHelper test) {
        var be = place(test, Machine.INDUCTION_FURNACE, 3);
        be.energy = 100;
        be.setItem(5, new ItemStack(Machine.INVERTER.get(), 2));
        run(10, be);
        test.assertTrue(be.heat == 10 && be.energy == 90 && be.progress == 0, "One inversion per slot");
        be.setItem(6, new ItemStack(Machine.INVERTER.get()));
        run(1, be);
        test.assertTrue(be.heat == 6 && be.energy == 90, "Double inversion");
        test.assertTrue(!be.canPlaceItem(5, new ItemStack(Machine.SPEED.get())), "Unsupported overclocker");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void steelProduction(GameTestHelper test) {
        var world = test.getLevel();
        var press = place(test, Machine.COMPRESSOR, 1);
        var blast = place(test, Machine.BLAST_FURNACE, 3);
        var heater = place(test, Machine.ELECTRIC_HEAT_GENERATOR, 4);
        test.assertTrue(world.getRecipeManager().getAllRecipesFor(blast.machine.recipes(0)).size() == 5, "Steel recipes");
        test.assertTrue(!blast.acceptsEnergy(Direction.UP) && heater.inputVoltage() == 2048, "Heat and EU ports");
        press.setItem(0, item("fluid_cell").copyWithCount(6));
        for (int i = 0; i < 6; i++) {
            press.energy = 600;
            run(300, press);
        }
        output(test, press, 2, "air_cell", 6);
        test.assertTrue(blast.canPlaceItem(1, press.getItem(2)), "Compressed air cell");
        blast.setItem(1, press.removeItemNoUpdate(2));
        blast.setItem(0, new ItemStack(Items.IRON_INGOT));
        heater.energy = 10000;
        var coils = world.getCapability(Capabilities.ItemHandler.BLOCK, heater.getBlockPos(), Direction.UP);
        var remaining = item("coil").copyWithCount(11);
        test.assertTrue(coils.getSlots() == 10, "Coil slots");
        for (int i = 0; i < 10; i++) remaining = coils.insertItem(i, remaining, false);
        test.assertTrue(remaining.getCount() == 1 && coils.extractItem(0, 1, false).isEmpty(), "Single coil per slot");
        run(6, heater, blast);
        test.assertTrue(heater.heat == 100 && heater.energy == 9900 && blast.heat == 0, "Misaligned heat ports");
        test.assertTrue(blast.tank.getFluidAmount() == 6000, "Air stored");
        output(test, blast, 4, "fluid_cell", 6);
        world.setBlockAndUpdate(blast.getBlockPos(), blast.getBlockState().setValue(MachineBlock.FACING, Direction.EAST));
        world.setBlockAndUpdate(heater.getBlockPos(), heater.getBlockState().setValue(MachineBlock.FACING, Direction.WEST));
        for (int i = 0; i < 5; i++) {
            heater.energy = 10000;
            run(100, heater, blast);
        }
        test.assertTrue(blast.heat == 50000 && blast.progress == 1 && blast.tank.getFluidAmount() == 5999, "Ignition");
        heater.energy = 10000;
        run(1, heater, blast);
        var tag = blast.saveWithoutMetadata(world.registryAccess());
        blast.heat = 0;
        blast.loadWithComponents(tag, world.registryAccess());
        test.assertTrue(blast.heat == 50100 && blast.progress == 2 && blast.tank.getFluidAmount() == 5998, "Reload");
        run(5998, heater, blast);
        output(test, blast, 2, "steel_ingot", 1);
        output(test, blast, 3, "slag", 1);
        test.assertTrue(blast.tank.isEmpty() && blast.getItem(0).isEmpty(), "Air and iron consumed");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void verticalHeatPorts(GameTestHelper test) {
        var world = test.getLevel();
        var blast = place(test, Machine.BLAST_FURNACE, 3);
        var face = net.minecraft.world.level.block.state.properties.BlockStateProperties.ATTACH_FACE;
        var pos = blast.getBlockPos();
        world.setBlockAndUpdate(pos, blast.getBlockState().setValue(face, net.minecraft.world.level.block.state.properties.AttachFace.CEILING));
        world.setBlockAndUpdate(pos.below(), Machine.ELECTRIC_HEAT_GENERATOR.block.get().defaultBlockState()
                .setValue(face, net.minecraft.world.level.block.state.properties.AttachFace.FLOOR));
        var heater = (MachineEntity) world.getBlockEntity(pos.below());
        heater.energy = 17;
        heater.setItem(0, item("coil"));
        blast.setItem(5, new ItemStack(Machine.INVERTER.get()));
        run(2, heater, blast);
        test.assertTrue(blast.heat == 17 && heater.energy == 0 && heater.transmitted == 7, "Vertical preheat");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void blastPause(GameTestHelper test) {
        var blast = place(test, Machine.BLAST_FURNACE, 3);
        var handler = test.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, blast.getBlockPos(), Direction.DOWN);
        test.assertTrue(handler.fill(new FluidStack(Fluids.WATER, 1000), FluidAction.EXECUTE) == 0, "Reject water");
        blast.heat = 50003;
        blast.setItem(0, item("iron_dust"));
        handler.fill(new FluidStack(IndustrialFluids.AIR.get(), 1), FluidAction.EXECUTE);
        run(2, blast);
        test.assertTrue(blast.progress == 1 && blast.getBlockState().getValue(MachineBlock.LIT), "Pause without air");
        handler.fill(new FluidStack(IndustrialFluids.AIR.get(), 10), FluidAction.EXECUTE);
        run(2, blast);
        test.assertTrue(blast.progress == 2 && blast.tank.getFluidAmount() == 9, "Pause below threshold");
        blast.setItem(3, new ItemStack(Items.DIRT));
        run(1, blast);
        test.assertTrue(blast.progress == 0, "Reset on blocked output");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void bladeHardness(GameTestHelper test) {
        var cutter = place(test, Machine.BLOCK_CUTTER, 3);
        test.assertTrue(test.getLevel().getRecipeManager().getAllRecipesFor(cutter.machine.recipes(0)).size() == 17, "Cutter recipes");
        cutter.energy = 3600;
        cutter.setItem(0, new ItemStack(Items.IRON_BLOCK));
        run(1, cutter);
        test.assertTrue(cutter.weakBlade && cutter.energy == 3600, "Missing blade");
        cutter.setItem(7, item("iron_block_cutting_blade"));
        run(1, cutter);
        test.assertTrue(cutter.weakBlade && cutter.progress == 0, "Soft blade");
        cutter.setItem(7, item("steel_block_cutting_blade"));
        run(449, cutter);
        test.assertTrue(!cutter.weakBlade && cutter.progress == 449, "Steel cut timing");
        run(1, cutter);
        output(test, cutter, 2, "iron_plate", 9);
        output(test, cutter, 7, "steel_block_cutting_blade", 1);
        cutter.removeItemNoUpdate(2);
        cutter.setItem(0, new ItemStack(Items.OBSIDIAN));
        run(1, cutter);
        test.assertTrue(cutter.weakBlade && cutter.energy == 1800, "Obsidian hardness");
        cutter.setItem(7, item("diamond_block_cutting_blade"));
        run(450, cutter);
        output(test, cutter, 2, "obsidian_plate", 4);
        cutter.removeItemNoUpdate(2);
        cutter.energy = 1800;
        cutter.setItem(0, item("rubber_wood"));
        run(450, cutter);
        test.assertTrue(cutter.getItem(2).is(Items.JUNGLE_PLANKS) && cutter.getItem(2).getCount() == 4, "Rubber wood");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void solidPackaging(GameTestHelper test) {
        var solid = place(test, Machine.SOLID_CANNER, 3);
        solid.energy = 800;
        solid.setItem(0, new ItemStack(Items.CAKE));
        solid.setItem(7, item("tin_can").copyWithCount(11));
        run(1, solid);
        test.assertTrue(solid.energy == 800, "Not enough cans");
        solid.getItem(7).grow(1);
        run(200, solid);
        output(test, solid, 2, "filled_tin_can", 12);
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        player.getFoodData().setFoodLevel(17);
        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        player.setItemInHand(hand, solid.removeItemNoUpdate(2));
        player.getItemInHand(hand).use(test.getLevel(), player, hand);
        test.assertTrue(player.getFoodData().getFoodLevel() == 20 && player.getItemInHand(hand).getCount() == 9
                && player.getInventory().countItem(item("tin_can").getItem()) == 3, "Food and empty cans");
        solid.setItem(0, new ItemStack(Items.ROTTEN_FLESH, 2));
        solid.setItem(7, item("tin_can"));
        run(200, solid);
        output(test, solid, 2, "filled_tin_can", 1);
        test.assertTrue(solid.getItem(0).isEmpty() && solid.energy == 0, "Double input");
        var canner = place(test, Machine.CANNER, 5);
        canner.setItem(0, item("nuclear_mox"));
        canner.setItem(7, item("fuel_rod"));
        canner.energy = 800;
        run(200, canner);
        output(test, canner, 2, "mox_fuel_rod", 1);
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void cannerModes(GameTestHelper test) {
        var be = place(test, Machine.CANNER, 3);
        var world = test.getLevel();
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(be.getBlockPos().getCenter());
        var menu = (MachineMenu) be.createMenu(1, player.getInventory());
        var port = world.getCapability(Capabilities.FluidHandler.BLOCK, be.getBlockPos(), Direction.DOWN);
        var execute = FluidAction.EXECUTE;
        test.assertTrue(menu.clickMenuButton(player, 1) && menu.mode() == 1, "Drain mode");
        be.energy = 1600;
        be.setItem(7, new ItemStack(Items.WATER_BUCKET));
        run(199, be);
        test.assertTrue(!menu.clickMenuButton(player, 5) && be.progress == 199, "Swap locked");
        run(1, be);
        test.assertTrue(be.getItem(2).is(Items.BUCKET) && port.getFluidInTank(1).getAmount() == 1000, "Bucket drain");
        test.assertTrue(menu.clickMenuButton(player, 5) && port.drain(1000, execute).isEmpty(), "Input protected");
        be.removeItemNoUpdate(2);
        menu.clickMenuButton(player, 3);
        be.setItem(0, item("lapis_dust").copyWithCount(7));
        run(1, be);
        test.assertTrue(be.energy == 800, "Insufficient lapis");
        be.getItem(0).grow(1);
        run(200, be);
        var coolant = IndustrialFluids.Liquid.COOLANT.source.get();
        test.assertTrue(port.getFluidInTank(1).is(coolant) && port.getFluidInTank(0).isEmpty(), "Coolant recipe");
        var saved = be.saveWithoutMetadata(world.registryAccess());
        port.drain(1000, execute);
        be.loadWithComponents(saved, world.registryAccess());
        test.assertTrue(menu.mode() == 3 && menu.data.get(18) == 1000, "Tank and mode reload");
        menu.clickMenuButton(player, 5);
        menu.clickMenuButton(player, 2);
        be.setItem(7, item("fluid_cell"));
        be.energy = 1600;
        run(200, be);
        output(test, be, 2, "filled_cell", 1);
        be.setItem(7, be.removeItemNoUpdate(2));
        menu.clickMenuButton(player, 1);
        run(200, be);
        output(test, be, 2, "fluid_cell", 1);
        test.assertTrue(port.drain(1000, execute).is(coolant) && be.energy == 0, "Coolant round trip");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void enrichDirectly(GameTestHelper test) {
        var be = place(test, Machine.CANNER, 3);
        be.mode = 3;
        be.energy = 1600;
        be.canner.fill(new FluidStack(IndustrialFluids.Liquid.DISTILLED_WATER.source.get(), 1000), FluidAction.EXECUTE);
        be.canner.output.fill(new FluidStack(Fluids.LAVA, 8000), FluidAction.EXECUTE);
        be.setItem(0, item("lapis_dust"));
        run(1, be);
        test.assertTrue(be.energy == 1600 && be.canner.input.getFluidAmount() == 1000, "Blocked enrichment");
        be.setItem(7, item("fluid_cell"));
        run(200, be);
        var product = be.removeItemNoUpdate(2).get(IC2Port.FLUID.get());
        test.assertTrue(product != null && product.is(IndustrialFluids.Liquid.COOLANT.source.get())
                && be.canner.output.getFluidAmount() == 8000, "Direct filling");
        be.canner.drain(8000, FluidAction.EXECUTE);
        be.canner.fill(new FluidStack(Fluids.WATER, 6000), FluidAction.EXECUTE);
        be.setItem(0, new ItemStack(Items.STICK));
        run(200, be);
        var hot = be.canner.drain(8000, FluidAction.EXECUTE);
        test.assertTrue(hot.is(IndustrialFluids.Liquid.HOT_WATER.source.get()) && hot.getAmount() == 1000
                && be.canner.input.isEmpty(), "Hot water ratio");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void workbenchTools(GameTestHelper test) {
        var world = test.getLevel();
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        var bench = place(test, Machine.INDUSTRIAL_WORKBENCH, 3);
        player.setPos(bench.getBlockPos().getCenter());
        var input = net.minecraft.world.item.crafting.CraftingInput.of(3, 2, java.util.List.of(
                ItemStack.EMPTY, new ItemStack(Items.CRAFTING_TABLE), ItemStack.EMPTY,
                item("forge_hammer"), item("machine"), item("cutter")));
        var recipe = world.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING,
                input, world).orElseThrow().value();
        var crafted = recipe.assemble(input, world.registryAccess());
        test.assertTrue(crafted.is(bench.machine.block.get().asItem())
                && recipe.getRemainingItems(input).stream().allMatch(ItemStack::isEmpty), "Consume both tools");
        bench.machine.block.get().setPlacedBy(world, bench.getBlockPos(), bench.getBlockState(), player, crafted);
        output(test, bench, 27, "forge_hammer", 1);
        output(test, bench, 29, "cutter", 1);
        bench.setItem(28, new ItemStack(Items.IRON_INGOT, 2));
        bench.setItem(30, item("copper_plate"));
        var menu = (MachineMenu) bench.createMenu(1, player.getInventory());
        test.assertTrue(menu.slots.size() == 70 && menu.getSlot(32).getItem().is(item("iron_plate").getItem())
                && menu.getSlot(33).getItem().getCount() == 2, "Two tool outputs");
        menu.quickMoveStack(player, 32);
        menu.quickMoveStack(player, 33);
        test.assertTrue(bench.getItem(27).getDamageValue() == 1 && bench.getItem(29).getDamageValue() == 1
                && bench.getItem(28).getCount() == 1 && bench.getItem(30).isEmpty(), "Tool wear");
        output(test, bench, 26, "iron_plate", 1);
        output(test, bench, 25, "copper_cable_0", 2);
        var drop = net.minecraft.world.level.block.Block.getDrops(bench.getBlockState(), world,
                bench.getBlockPos(), bench).getFirst();
        var second = place(test, Machine.INDUSTRIAL_WORKBENCH, 5);
        second.machine.block.get().setPlacedBy(world, second.getBlockPos(), second.getBlockState(), player, drop);
        test.assertTrue(second.getItem(27).isEmpty() && second.getItem(29).isEmpty(), "Repeated placement duplicates tools");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void workbenchGrid(GameTestHelper test) {
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        var bench = place(test, Machine.INDUSTRIAL_WORKBENCH, 3);
        player.setPos(bench.getBlockPos().getCenter());
        bench.setItem(1, new ItemStack(Items.OAK_PLANKS));
        bench.setItem(4, new ItemStack(Items.OAK_PLANKS));
        bench.setItem(9, new ItemStack(Items.OAK_PLANKS, 5));
        var menu = (MachineMenu) bench.createMenu(1, player.getInventory());
        test.assertTrue(menu.getSlot(31).getItem().is(Items.STICK), "Offset stick recipe");
        menu.quickMoveStack(player, 31);
        test.assertTrue(bench.getItem(1).getCount() == 3 && bench.getItem(4).getCount() == 2
                && bench.getItem(9).isEmpty() && bench.getItem(26).getCount() == 4, "Refill before consumption");
        var data = bench.saveWithoutMetadata(test.getLevel().registryAccess());
        bench.loadWithComponents(data, test.getLevel().registryAccess());
        test.assertTrue(menu.clickMenuButton(player, 0) && bench.getItem(1).isEmpty() && bench.getItem(4).isEmpty()
                && bench.getItem(9).getCount() == 5 && !menu.getSlot(31).hasItem(), "Clear grid after reload");
        var handler = test.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, bench.getBlockPos(), Direction.DOWN);
        test.assertTrue(handler.getSlots() == 22 && handler.extractItem(0, 1, false).isEmpty(), "Storage insert only");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void batchTemplate(GameTestHelper test) {
        var be = place(test, Machine.BATCH_CRAFTER, 3);
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        var menu = (MachineMenu) be.createMenu(1, player.getInventory());
        var pick = net.minecraft.world.inventory.ClickType.PICKUP;
        menu.setCarried(new ItemStack(Items.OAK_PLANKS, 5));
        menu.clicked(25, 0, pick, player);
        menu.clicked(28, 1, pick, player);
        test.assertTrue(menu.getCarried().getCount() == 5 && menu.getSlot(25).getItem().getCount() == 1
                && menu.quickMoveStack(player, 28).isEmpty(), "Template must not consume or supply items");
        menu.setCarried(ItemStack.EMPTY);
        run(1, be);
        test.assertTrue(menu.getSlot(33).getItem().is(Items.STICK) && !menu.getSlot(33).mayPickup(player), "Preview");
        menu.clicked(33, 0, pick, player);
        test.assertTrue(menu.getCarried().isEmpty() && menu.quickMoveStack(player, 33).isEmpty(), "Virtual result");
        player.getInventory().setItem(9, new ItemStack(Items.BIRCH_PLANKS, 5));
        menu.quickMoveStack(player, 34);
        test.assertTrue(be.getItem(7).getCount() == 3 && be.getItem(10).getCount() == 2, "Alternative planks balanced");
        test.assertTrue(be.rates.capacity() == 20080 && be.inputVoltage() == 32, "Batch storage and tier");
        be.energy = 80;
        run(20, be);
        test.assertTrue(be.progress == 20 && be.getBlockState().getAnalogOutputSignal(test.getLevel(), be.getBlockPos()) == 7,
                "Half cycle comparator");
        var saved = be.saveWithoutMetadata(test.getLevel().registryAccess());
        be.batch.grid.clearContent();
        be.loadWithComponents(saved, test.getLevel().registryAccess());
        be.setItem(2, new ItemStack(Items.STICK, 61));
        run(1, be);
        test.assertTrue(be.progress == 20 && be.energy == 40, "Full output pauses");
        be.removeItemNoUpdate(2);
        run(20, be);
        test.assertTrue(be.getItem(2).is(Items.STICK) && be.getItem(2).getCount() == 4 && be.energy == 0,
                "Saved batch completed for 80 EU");
        be.energy = 80;
        run(3, be);
        be.removeItemNoUpdate(7);
        be.removeItemNoUpdate(10);
        run(1, be);
        test.assertTrue(be.progress == 3 && be.energy == 74, "Missing input retains progress");
        menu.clicked(25, 0, pick, player);
        menu.clicked(28, 0, pick, player);
        run(1, be);
        test.assertTrue(be.progress == 0 && menu.getSlot(33).getItem().isEmpty(), "Invalid recipe resets progress");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void batchOverclock(GameTestHelper test) {
        var be = place(test, Machine.BATCH_CRAFTER, 3);
        be.batch.grid.setItem(0, new ItemStack(Items.OAK_LOG));
        be.setItem(0, new ItemStack(Items.OAK_LOG));
        be.setItem(3, new ItemStack(Machine.SPEED.get(), 12));
        be.energy = 2000;
        run(1, be);
        test.assertTrue(be.rates.operations() == 2 && be.rates.ticks() == 1, "12 overclockers");
        test.assertTrue(be.getItem(0).isEmpty() && be.getItem(2).is(Items.OAK_PLANKS)
                && be.getItem(2).getCount() == 8 && be.energy == 1437, "Experimental checks stock once per tick");
        run(1, be);
        test.assertTrue(be.energy == 1437 && be.getItem(2).getCount() == 8, "Stop on next tick");
        be.setItem(0, new ItemStack(Items.OAK_LOG, 2));
        be.setItem(2, new ItemStack(Items.OAK_PLANKS, 60));
        run(1, be);
        test.assertTrue(be.getItem(2).getCount() == 64 && be.getItem(0).getCount() == 1, "Check each output");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void batchReturns(GameTestHelper test) {
        var be = place(test, Machine.BATCH_CRAFTER, 4);
        var cake = new net.minecraft.world.item.Item[]{Items.MILK_BUCKET, Items.MILK_BUCKET, Items.MILK_BUCKET,
                Items.SUGAR, Items.EGG, Items.SUGAR, Items.WHEAT, Items.WHEAT, Items.WHEAT};
        for (int i = 0; i < 9; i++) {
            be.batch.grid.setItem(i, new ItemStack(cake[i]));
            be.setItem(BatchCrafter.input(i), new ItemStack(cake[i]));
        }
        be.energy = 80;
        run(40, be);
        test.assertTrue(be.getItem(2).is(Items.CAKE) && be.getItem(15).is(Items.BUCKET)
                && be.getItem(15).getCount() == 3, "Cake and three buckets");
        test.assertTrue(be.canTakeItemThroughFace(2, be.getItem(2), Direction.EAST)
                && !be.canTakeItemThroughFace(15, be.getItem(15), Direction.EAST)
                && be.canTakeItemThroughFace(15, be.getItem(15), Direction.DOWN), "Side output priority");
        be.removeItemNoUpdate(2);
        test.assertTrue(be.canTakeItemThroughFace(15, be.getItem(15), Direction.EAST), "Side fallback");
        be.batch.grid.clearContent();
        be.batch.grid.setItem(4, item("forge_hammer"));
        be.batch.grid.setItem(5, new ItemStack(Items.IRON_INGOT));
        be.setItem(10, item("forge_hammer"));
        be.setItem(11, new ItemStack(Items.IRON_INGOT, 2));
        be.energy = 160;
        run(80, be);
        output(test, be, 2, "iron_plate", 2);
        test.assertTrue(be.getItem(10).getDamageValue() == 2 && be.getItem(11).isEmpty(), "Tool returned to offset cell");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void assemblyPatterns(GameTestHelper test) {
        var be = place(test, Machine.UU_ASSEMBLY_BENCH, 3);
        var recipes = test.getLevel().getRecipeManager().getAllRecipesFor(Machine.ASSEMBLY.get());
        test.assertTrue(recipes.size() == 41, "Expected 41 solid UU recipes");
        test.assertTrue(!be.canPlaceItem(3, new ItemStack(Machine.SPEED.get()))
                && !be.canPlaceItem(3, new ItemStack(Machine.STORAGE.get()))
                && be.canPlaceItem(3, new ItemStack(Machine.TRANSFORMER.get())), "Assembly upgrade restrictions");
        var shapes = new java.util.HashSet<String>();
        for (var holder : recipes) {
            var recipe = holder.value();
            var shape = String.join("", recipe.pattern());
            test.assertTrue(shapes.add(shape), "Duplicate UU shape");
            for (int i = 0; i < 9; i++) {
                var stack = shape.charAt(i) == 'U' ? item("matter") : ItemStack.EMPTY;
                be.batch.grid.setItem(i, stack.copy());
                be.setItem(BatchCrafter.input(i), stack);
            }
            be.energy = 80;
            run(40, be);
            var result = be.removeItemNoUpdate(2);
            test.assertTrue(ItemStack.matches(result, recipe.result()) && be.energy == 0, "Failed " + holder.id());
            if (shape.equals(" U       ")) test.assertTrue(result.is(Items.OAK_LOG) && result.getCount() == 8, "Top centre");
            if (shape.equals("    U    ")) test.assertTrue(result.is(Items.STONE) && result.getCount() == 16, "Centre");
            if (shape.equals("UUUUUUUUU")) test.assertTrue(result.is(Items.DIAMOND) && result.getCount() == 1, "Diamond");
            for (int i = 0; i < 9; i++) test.assertTrue(be.getItem(BatchCrafter.input(i)).isEmpty(), "Unconsumed matter");
        }
        be.batch.grid.clearContent();
        be.batch.grid.setItem(0, new ItemStack(Items.OAK_LOG));
        run(1, be);
        test.assertTrue(be.batch.grid.getItem(9).isEmpty(), "Vanilla recipes unavailable on UU table");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void creativeTab(GameTestHelper test) {
        var world = test.getLevel();
        var tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(ResourceLocation.fromNamespaceAndPath(IC2Port.MOD_ID, "industrial"));
        tab.buildContents(new CreativeModeTab.ItemDisplayParameters(world.enabledFeatures(), false, world.registryAccess()));
        for (var machine : Machine.values())
            test.assertTrue(tab.contains(new ItemStack(machine.block.get())), machine.id);
        for (var battery : IC2Port.BATTERIES) {
            test.assertTrue(tab.contains(battery.get().full()), "Missing charged battery");
            test.assertTrue(tab.contains(new ItemStack(battery.get())), "Missing empty battery");
        }
        test.assertTrue(tab.contains(item("resin")) && tab.contains(item("tin_ore")), "Missing materials");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void copperLine(GameTestHelper test) {
        var mill = place(test, Machine.MACERATOR, 3);
        var gen = place(test, Machine.GENERATOR, 4);
        var furnace = place(test, Machine.ELECTRIC_FURNACE, 5);
        gen.setItem(1, new ItemStack(Items.COAL));
        mill.setItem(0, new ItemStack(Items.RAW_COPPER));
        var grid = new EuGrid(test.getLevel());
        grid.add(gen.getBlockPos());
        grid.add(mill.getBlockPos());
        for (int tick = 0; tick < 299; tick++) {
            run(1, gen);
            grid.transfer();
            run(1, mill, furnace);
        }
        test.assertTrue(mill.getItem(2).isEmpty(), "Macerator finished early");
        run(1, gen);
        grid.transfer();
        run(1, mill, furnace);
        grid.add(furnace.getBlockPos());
        test.assertTrue(mill.getItem(2).is(item("crushed_copper").getItem()) && mill.getItem(2).getCount() == 2, "Copper yield");
        furnace.setItem(0, mill.removeItem(2, 2));
        for (int tick = 0; tick < 200; tick++) {
            run(1, gen);
            grid.transfer();
            run(1, mill, furnace);
        }
        test.assertTrue(furnace.getItem(2).is(Items.COPPER_INGOT) && furnace.getItem(2).getCount() == 2, "Smelting yield");
        test.assertTrue(gen.energy + furnace.energy + mill.energy == 2800 && gen.fuel == 0, "EU balance");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void batteryAndSave(GameTestHelper test) {
        var gen = place(test, Machine.GENERATOR, 2);
        var extractor = place(test, Machine.EXTRACTOR, 6);
        gen.setItem(0, item("re_battery"));
        gen.setItem(1, new ItemStack(Items.COAL));
        run(400, gen);
        test.assertTrue(gen.energy == 10 && gen.getItem(0).getOrDefault(IC2Port.EU.get(), 0.0) == 3990,
                "Managed slots must run before generation");
        run(1, gen);
        var cell = gen.removeItem(0, 1);
        test.assertTrue(cell.getOrDefault(IC2Port.EU.get(), 0.0) == 4000, "Charge");
        extractor.setItem(1, cell);
        extractor.setItem(0, item("resin"));
        run(150, extractor);
        var provider = test.getLevel().registryAccess();
        var tag = extractor.saveWithoutMetadata(provider);
        extractor.clearContent();
        extractor.progress = 0;
        extractor.energy = 0;
        extractor.loadWithComponents(tag, provider);
        run(150, extractor);
        test.assertTrue(extractor.getItem(2).is(item("rubber").getItem()) && extractor.getItem(2).getCount() == 3, "Resin yield after reload");
        test.assertTrue(extractor.energy + extractor.getItem(1).getOrDefault(IC2Port.EU.get(), 0.0) == 3400, "Battery discharge");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void transferDirection(GameTestHelper test) {
        var be = place(test, Machine.MACERATOR, 4);
        var furnace = place(test, Machine.ELECTRIC_FURNACE, 5);
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        var stack = item("ejector_upgrade");
        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        player.setItemInHand(hand, stack);
        var pos = be.getBlockPos();
        var hit = new net.minecraft.world.phys.BlockHitResult(pos.getCenter(), Direction.EAST, pos, false);
        var context = new net.minecraft.world.item.context.UseOnContext(player, hand, hit);
        stack.getItem().useOn(context);
        test.assertTrue(TransferUpgrade.side(stack) == 6, "East selected");
        be.setItem(3, stack.copy());
        be.setItem(2, new ItemStack(Items.RAW_IRON, 2));
        run(1, be);
        test.assertTrue(furnace.getItem(0).is(Items.RAW_IRON) && furnace.getItem(0).getCount() == 1
                && be.getItem(2).getCount() == 1, "Opposite machine faces");
        stack.getItem().useOn(context);
        test.assertTrue(ItemStack.matches(stack, item("ejector_upgrade")), "Reset side and stack with fresh modules");
        test.assertTrue(place(test, Machine.INDUCTION_FURNACE, 2).canPlaceItem(5, stack)
                && place(test, Machine.BLAST_FURNACE, 6).canPlaceItem(6, item("pulling_upgrade")),
                "Special furnaces accept item transfer upgrades");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void advancedFilters(GameTestHelper test) {
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        var module = item("advanced_pulling_upgrade");
        player.setItemInHand(hand, module);
        var menu = new FilterMenu(1, player.getInventory(), hand);
        var pick = net.minecraft.world.inventory.ClickType.PICKUP;
        test.assertTrue(!FilterMenu.matches(module, item("iron_dust")), "Empty whitelist");
        menu.setCarried(item("iron_dust").copyWithCount(16));
        menu.clicked(8, 1, pick, player);
        test.assertTrue(menu.getCarried().getCount() == 16 && menu.getSlot(8).getItem().getCount() == 1
                && menu.quickMoveStack(player, 8).isEmpty(), "Filter samples are virtual");
        test.assertTrue(FilterMenu.matches(module, item("tin_dust")) && !FilterMenu.matches(module, item("tin_plate")),
                "Original dust item family");
        menu.clickMenuButton(player, 0);
        test.assertTrue(!FilterMenu.matches(module, item("tin_dust")) && FilterMenu.matches(module, item("iron_dust")),
                "Metadata distinguishes dust subtypes");
        var battery = item("re_battery");
        battery.set(IC2Port.EU.get(), 300.0);
        menu.setCarried(battery);
        menu.clicked(0, 0, pick, player);
        menu.clickMenuButton(player, 1);
        battery.set(IC2Port.EU.get(), 300.000001);
        test.assertTrue(FilterMenu.matches(module, battery) && !FilterMenu.matches(module, item("iron_dust")),
                "Direct energy match uses tolerance and requires an electric item");
        battery.set(IC2Port.EU.get(), 300.0001);
        test.assertTrue(!FilterMenu.matches(module, battery), "Charge differs");
        menu.setCarried(ItemStack.EMPTY);
        menu.clicked(0, 0, pick, player);
        menu.clickMenuButton(player, 1);
        var reopened = new FilterMenu(2, player.getInventory(), hand);
        test.assertTrue(reopened.getSlot(0).getItem().isEmpty() && reopened.getSlot(8).getItem().is(item("iron_dust").getItem())
                && reopened.enabled(0) && !reopened.enabled(1), "Reopen sparse filter");
        reopened.clicked(36, 0, pick, player);
        test.assertTrue(reopened.getCarried().isEmpty() && reopened.stillValid(player), "Held module locked");
        test.succeed();
    }

    private static ItemStack filtered(String type, Direction direction, String sample) {
        var stack = directed(type, direction, 2);
        stack.set(IC2Port.FILTER.get(), net.minecraft.world.item.component.ItemContainerContents.fromItems(
                java.util.List.of(item(sample))));
        stack.set(IC2Port.FILTER_FLAGS.get(), 1);
        return stack;
    }

    @GameTest(template = "grove")
    public static void filteredTransfer(GameTestHelper test) {
        var be = place(test, Machine.ELECTRIC_FURNACE, 4);
        var input = barrel(be, Direction.WEST);
        var output = barrel(be, Direction.EAST);
        input.setItem(0, item("gold_dust").copyWithCount(8));
        input.setItem(1, item("iron_dust").copyWithCount(8));
        be.setItem(3, filtered("advanced_pulling_upgrade", Direction.WEST, "iron_dust"));
        be.setItem(4, filtered("advanced_ejector_upgrade", Direction.EAST, "tin_ingot"));
        var registry = test.getLevel().registryAccess();
        var saved = be.saveWithoutMetadata(registry);
        be.clearContent();
        be.loadWithComponents(saved, registry);
        be.setItem(2, item("lead_ingot"));
        run(1, be);
        test.assertTrue(input.getItem(0).getCount() == 8 && input.getItem(1).getCount() == 4
                && be.getItem(0).getCount() == 4 && output.isEmpty(), "Filter before budget and reject wrong output");
        be.setItem(2, item("tin_ingot").copyWithCount(6));
        run(1, be);
        test.assertTrue(output.getItem(0).getCount() == 4 && be.getItem(2).getCount() == 2, "Filtered output limit");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void fluidUpgradeRecipes(GameTestHelper test) {
        var world = test.getLevel();
        for (boolean dense : new boolean[]{false, true}) for (boolean pulling : new boolean[]{false, true}) {
            var plate = item(dense ? "dense_tin_plate" : "tin_plate");
            var input = net.minecraft.world.item.crafting.CraftingInput.of(3, 3, java.util.List.of(
                    plate, pulling ? item("treetap") : ItemStack.EMPTY, plate,
                    ItemStack.EMPTY, item("electric_motor"), ItemStack.EMPTY,
                    plate, ItemStack.EMPTY, plate));
            var recipe = world.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING,
                    input, world).orElseThrow().value();
            var result = recipe.assemble(input, world.registryAccess());
            test.assertTrue(result.is(pulling ? Machine.FLUID_PULLING.get() : Machine.FLUID_EJECTOR.get())
                    && result.getCount() == (dense ? 9 : 1), "Fluid module recipe");
        }
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void fluidTransfer(GameTestHelper test) {
        var source = place(test, Machine.CANNER, 3);
        var washer = place(test, Machine.ORE_WASHING_PLANT, 4);
        var blast = place(test, Machine.BLAST_FURNACE, 2);
        var pull = directed("fluid_pulling_upgrade", Direction.WEST, 2);
        var push = item("fluid_ejector_upgrade");
        test.assertTrue(washer.canPlaceItem(3, pull) && !washer.canPlaceItem(3, push)
                && blast.canPlaceItem(5, pull) && !blast.canPlaceItem(5, push)
                && source.canPlaceItem(3, push) && source.canPlaceItem(4, pull)
                && !place(test, Machine.MACERATOR, 6).canPlaceItem(3, pull), "Fluid upgrade properties");
        source.canner.output.setFluid(new FluidStack(Fluids.WATER, 1000));
        source.setItem(3, push);
        run(1, source);
        test.assertTrue(washer.tank.getFluidAmount() == 50 && blast.tank.isEmpty()
                && source.canner.output.getFluidAmount() == 950, "50 mB and no water in blast furnace");
        washer.setItem(3, pull);
        run(1, washer);
        test.assertTrue(washer.tank.getFluidAmount() == 250 && source.canner.output.getFluidAmount() == 750,
                "Two pullers transfer 200 mB");
        washer.tank.restore(7973);
        run(2, washer);
        test.assertTrue(washer.tank.getFluidAmount() == 8000 && source.canner.output.getFluidAmount() == 723,
                "Repeat simulation for remaining 27 mB, stop when full");
        source.canner.output.setFluid(new FluidStack(IndustrialFluids.AIR.get(), 4000));
        blast.setItem(5, directed("fluid_pulling_upgrade", Direction.EAST, 4));
        run(1, blast);
        test.assertTrue(blast.tank.getFluidAmount() == 3200 && source.canner.output.getFluidAmount() == 800,
                "Compressed air into blast furnace");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void fluidOrder(GameTestHelper test) {
        var source = place(test, Machine.CANNER, 4);
        var east = place(test, Machine.CANNER, 5);
        var west = place(test, Machine.CANNER, 3);
        source.canner.output.setFluid(new FluidStack(Fluids.WATER, 1200));
        source.setItem(3, item("fluid_ejector_upgrade").copyWithCount(3));
        run(1, source);
        test.assertTrue(west.canner.input.getFluidAmount() == 800 && east.canner.input.getFluidAmount() == 400
                && source.canner.output.isEmpty(), "Fluid order west before east with independent budgets");
        source.canner.output.setFluid(new FluidStack(Fluids.LAVA, 8000));
        source.setItem(3, directed("fluid_ejector_upgrade", Direction.EAST, 5));
        run(1, source);
        test.assertTrue(source.canner.output.getFluidAmount() == 8000, "Incompatible input");
        east.canner.input.setFluid(FluidStack.EMPTY);
        run(1, source);
        test.assertTrue(east.canner.input.getFluidAmount() == 8000 && source.canner.output.isEmpty(),
                "Five ejectors can empty an 8000 mB tank");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void logisticsRecipes(GameTestHelper test) {
        var world = test.getLevel();
        var casing = item("iron_casing");
        var machine = item("machine");
        var chest = new ItemStack(Items.CHEST);
        var eject = item("ejector_upgrade");
        var cell = item("fluid_cell");
        var fluid = item("fluid_ejector_upgrade");
        var recipes = java.util.Map.of(
                Machine.ITEM_BUFFER, java.util.List.of(casing, casing, casing, chest, machine, chest, casing, casing, casing),
                Machine.ITEM_BUFFER_2, java.util.List.of(casing, chest, casing, casing, machine, casing, casing, chest, casing),
                Machine.SORTING_MACHINE, java.util.List.of(eject, item("circuit"), eject, eject, machine, eject, eject, chest, eject),
                Machine.WEIGHTED_ITEM_DISTRIBUTOR, java.util.List.of(chest, eject, chest, eject, machine, eject,
                        chest, item("pulling_upgrade"), chest),
                Machine.WEIGHTED_FLUID_DISTRIBUTOR, java.util.List.of(cell, fluid, cell, fluid, machine, fluid,
                        cell, item("fluid_pulling_upgrade"), cell));
        for (var entry : recipes.entrySet()) {
            var input = net.minecraft.world.item.crafting.CraftingInput.of(3, 3, entry.getValue());
            var recipe = world.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING,
                    input, world).orElseThrow(() -> new AssertionError(entry.getKey().id)).value();
            test.assertTrue(recipe.assemble(input, world.registryAccess()).is(entry.getKey().block.get().asItem()),
                    entry.getKey().id);
            if (entry.getKey() == Machine.WEIGHTED_FLUID_DISTRIBUTOR)
                test.assertTrue(recipe.getRemainingItems(input).stream().allMatch(ItemStack::isEmpty), "Consume all cells");
        }
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void bufferRouting(GameTestHelper test) {
        var be = place(test, Machine.ITEM_BUFFER, 4);
        var east = barrel(be, Direction.EAST);
        var west = barrel(be, Direction.WEST);
        var stack = new ItemStack(Items.STONE, 6);
        test.assertTrue(!be.canPlaceItem(48, item("pulling_upgrade"))
                && be.canPlaceItem(49, item("advanced_ejector_upgrade")), "Large buffer ejects only");
        test.assertTrue(!be.canPlaceItemThroughFace(24, stack, Direction.NORTH)
                && be.canPlaceItemThroughFace(24, stack, Direction.UP), "Preferred horizontal bank");
        be.setItem(0, stack);
        be.setItem(24, new ItemStack(Items.DIRT));
        test.assertTrue(!be.canTakeItemThroughFace(24, be.getItem(24), Direction.WEST), "Right bank first");
        be.setItem(48, directed("ejector_upgrade", Direction.EAST, 1));
        be.setItem(49, directed("ejector_upgrade", Direction.WEST, 1));
        run(3, be);
        test.assertTrue(east.getItem(0).getCount() == 2 && west.getItem(0).getCount() == 1, "Left right left");
        be.removeItemNoUpdate(48);
        run(3, be);
        test.assertTrue(west.getItem(0).getCount() == 4 && be.canTakeItemThroughFace(24, be.getItem(24), Direction.WEST),
                "Single upgrade every tick, fallback to left bank");
        be.removeItemNoUpdate(24);
        test.assertTrue(be.logistics.comparator() == 0, "Upgrades excluded from comparator");
        for (int i = 0; i < 24; i++) be.setItem(i, new ItemStack(Items.STONE, 64));
        test.assertTrue(be.logistics.comparator() == 8, "Half full");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void compactBuffer(GameTestHelper test) {
        var be = place(test, Machine.ITEM_BUFFER_2, 4);
        var west = barrel(be, Direction.WEST);
        var east = barrel(be, Direction.EAST);
        west.setItem(0, new ItemStack(Items.DIRT, 4));
        be.setItem(9, directed("pulling_upgrade", Direction.WEST, 2));
        for (int i = 10; i < 13; i++) be.setItem(i, directed("ejector_upgrade", Direction.EAST, 1));
        run(1, be);
        test.assertTrue(west.isEmpty() && east.getItem(0).getCount() == 3 && be.getItem(0).getCount() == 1,
                "Compact buffer runs all four slots in order");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void sortingRoutes(GameTestHelper test) {
        var be = place(test, Machine.SORTING_MACHINE, 4);
        var east = barrel(be, Direction.EAST);
        var west = barrel(be, Direction.WEST);
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        var menu = (LogisticsMenu) be.createMenu(1, player.getInventory());
        var pick = net.minecraft.world.inventory.ClickType.PICKUP;
        menu.setCarried(new ItemStack(Items.GOLD_INGOT, 6));
        menu.clicked(50, 0, pick, player);
        test.assertTrue(menu.getCarried().getCount() == 6 && menu.quickMoveStack(player, 50).isEmpty(), "Ghost sample");
        menu.setCarried(ItemStack.EMPTY);
        menu.clicked(50, 1, pick, player);
        test.assertTrue(menu.getSlot(50).getItem().getCount() == 3, "Halve sample");
        be.logistics.button(Direction.WEST.ordinal());
        var reg = test.getLevel().registryAccess();
        var tag = be.saveWithoutMetadata(reg);
        be.logistics.button(0);
        be.logistics.filters.clearContent();
        be.loadWithComponents(tag, reg);
        test.assertTrue(be.logistics.route == Direction.WEST && be.logistics.filters.getItem(35).getCount() == 3,
                "Route and samples restored");
        be.setItem(0, new ItemStack(Items.GOLD_INGOT, 5));
        be.energy = 59;
        run(1, be);
        test.assertTrue(east.isEmpty() && west.isEmpty() && be.energy == 59 && be.inputVoltage() == 128
                && be.rates.capacity() == 15000 && !be.canPlaceItem(1, new ItemStack(Items.REDSTONE)), "Tier and low EU");
        be.setItem(3, item("transformer_upgrade"));
        be.energy = 100;
        for (int i = 0; i < east.getContainerSize(); i++) east.setItem(i, new ItemStack(Items.STONE, 64));
        east.setItem(0, new ItemStack(Items.GOLD_INGOT, 62));
        run(1, be);
        test.assertTrue(be.energy == 100 && west.isEmpty() && be.inputVoltage() == 512, "No partial batch");
        east.setItem(0, ItemStack.EMPTY);
        be.setItem(2, new ItemStack(Items.DIRT, 2));
        run(1, be);
        test.assertTrue(east.getItem(0).getCount() == 3 && west.getItem(0).is(Items.DIRT)
                && west.getItem(0).getCount() == 1 && be.energy == 20, "3 filtered and 1 default for 80 EU");
        run(1, be);
        test.assertTrue(be.getItem(0).getCount() == 2 && be.energy == 0 && west.getItem(0).getCount() == 2,
                "Short batches never spill to default");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void weightedItems(GameTestHelper test) {
        var be = place(test, Machine.WEIGHTED_ITEM_DISTRIBUTOR, 4);
        var east = barrel(be, Direction.EAST);
        var west = barrel(be, Direction.WEST);
        be.setItem(0, new ItemStack(Items.STONE, 20));
        run(1, be);
        var l = be.logistics;
        test.assertTrue(east.isEmpty() && west.isEmpty() && !l.button(Direction.NORTH.ordinal()), "No default or front");
        l.button(5);
        l.button(10);
        l.button(5);
        test.assertTrue(l.priority.equals(java.util.List.of(Direction.WEST)), "Remove and compact");
        l.button(5);
        l.button(28);
        var provider = test.getLevel().registryAccess();
        var saved = be.saveWithoutMetadata(provider);
        l.priority.clear();
        be.loadWithComponents(saved, provider);
        test.assertTrue(l.priority.equals(java.util.List.of(Direction.EAST, Direction.WEST)), "Priority persistence");
        for (int i = 0; i < east.getContainerSize(); i++) east.setItem(i, new ItemStack(Items.DIRT, 64));
        east.setItem(0, new ItemStack(Items.STONE, 61));
        run(1, be);
        test.assertTrue(east.getItem(0).getCount() == 64 && west.getItem(0).getCount() == 17 && be.getItem(0).isEmpty(),
                "Remainder reaches second priority");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void weightedFluids(GameTestHelper test) {
        var be = place(test, Machine.WEIGHTED_FLUID_DISTRIBUTOR, 4);
        var east = place(test, Machine.CANNER, 5);
        var west = place(test, Machine.CANNER, 3);
        var level = test.getLevel();
        var front = level.getCapability(Capabilities.FluidHandler.BLOCK, be.getBlockPos(), Direction.NORTH);
        test.assertTrue(front != null && level.getCapability(Capabilities.FluidHandler.BLOCK, be.getBlockPos(),
                Direction.SOUTH) == null, "Fill only through facing");
        be.logistics.button(5);
        be.logistics.button(10);
        int accepted = front.fill(new FluidStack(Fluids.WATER, 1300), FluidAction.EXECUTE);
        test.assertTrue(accepted == 1000 && front.drain(500, FluidAction.EXECUTE).isEmpty(), "One bucket input only");
        be.setItem(0, new ItemStack(Items.BUCKET));
        run(1, be);
        test.assertTrue(be.getItem(1).is(Items.WATER_BUCKET) && east.canner.input.isEmpty() && west.canner.input.isEmpty(),
                "Container before distribution");
        be.removeItemNoUpdate(1);
        be.setItem(0, item("fluid_cell"));
        front.fill(new FluidStack(Fluids.WATER, 250), FluidAction.EXECUTE);
        run(1, be);
        test.assertTrue(be.getItem(0).is(Materials.FILLED_CELL.get()) && be.getItem(1).isEmpty()
                && be.logistics.tank.isEmpty(), "Partial cell stays in place");
        front.fill(new FluidStack(Fluids.WATER, 750), FluidAction.EXECUTE);
        run(1, be);
        test.assertTrue(be.getItem(0).isEmpty() && be.getItem(1).is(Materials.FILLED_CELL.get())
                && be.logistics.tank.isEmpty(), "Complete cell to output");
        front.fill(new FluidStack(Fluids.WATER, 1000), FluidAction.EXECUTE);
        east.canner.input.setFluid(new FluidStack(Fluids.WATER, 7813));
        var provider = level.registryAccess();
        var saved = be.saveWithoutMetadata(provider);
        be.logistics.tank.setFluid(FluidStack.EMPTY);
        be.loadWithComponents(saved, provider);
        run(1, be);
        test.assertTrue(east.canner.input.getFluidAmount() == 8000 && west.canner.input.getFluidAmount() == 813
                && be.logistics.tank.isEmpty(), "Distribute 187 and 813 mB after reload");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void transferCycle(GameTestHelper test) {
        var be = place(test, Machine.EXTRACTOR, 4);
        var source = barrel(be, Direction.WEST);
        var target = barrel(be, Direction.EAST);
        source.setItem(0, new ItemStack(Items.DIRT));
        source.setItem(1, item("resin").copyWithCount(5));
        target.setItem(3, item("rubber").copyWithCount(63));
        be.setItem(3, directed("pulling_upgrade", Direction.WEST, 2));
        be.setItem(4, directed("ejector_upgrade", Direction.EAST, 2));
        be.energy = 600;
        run(1, be);
        test.assertTrue(be.progress == 0 && be.energy == 600 && be.getItem(0).getCount() == 4
                && source.getItem(1).getCount() == 1, "Pull four after processing, skip invalid input");
        run(300, be);
        test.assertTrue(be.energy == 0 && be.getItem(0).getCount() == 4 && be.getItem(2).isEmpty()
                && target.getItem(3).getCount() == 64 && target.getItem(0).getCount() == 2,
                "Same-tick ejection and merge before empty slots");
        test.succeed();
    }

    private static net.minecraft.world.Container barrel(MachineEntity be, Direction side) {
        var level = be.getLevel();
        var pos = be.getBlockPos().relative(side);
        level.setBlockAndUpdate(pos, net.minecraft.world.level.block.Blocks.BARREL.defaultBlockState());
        return (net.minecraft.world.Container) level.getBlockEntity(pos);
    }

    private static ItemStack directed(String name, Direction side, int count) {
        var stack = item(name).copyWithCount(count);
        stack.set(IC2Port.TRANSFER_SIDE.get(), side.get3DDataValue() + 1);
        return stack;
    }

    @GameTest(template = "grove")
    public static void transferNeighbors(GameTestHelper test) {
        var be = place(test, Machine.MACERATOR, 4);
        var west = barrel(be, Direction.WEST);
        var east = barrel(be, Direction.EAST);
        be.setItem(3, item("ejector_upgrade"));
        be.setItem(2, new ItemStack(Items.IRON_INGOT, 3));
        run(2, be);
        test.assertTrue(east.getItem(0).getCount() == 2 && west.getItem(0).getCount() == 1,
                "One per neighbor, east first");
        be.setItem(3, directed("ejector_upgrade", Direction.WEST, 3));
        var registry = test.getLevel().registryAccess();
        var saved = be.saveWithoutMetadata(registry);
        be.clearContent();
        be.loadWithComponents(saved, registry);
        be.setItem(2, new ItemStack(Items.IRON_INGOT, 20));
        run(1, be);
        test.assertTrue(west.getItem(0).getCount() == 17 && be.getItem(2).getCount() == 4, "Saved west limit 16");
        for (int i = 0; i < west.getContainerSize(); i++) west.setItem(i, new ItemStack(Items.STONE, 64));
        run(1, be);
        test.assertTrue(be.getItem(2).getCount() == 4 && east.getItem(0).getCount() == 2, "No fallback or loss");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void transferLimit(GameTestHelper test) {
        var be = place(test, Machine.UU_ASSEMBLY_BENCH, 4);
        var target = barrel(be, Direction.DOWN);
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        var menu = (MachineMenu) be.createMenu(1, player.getInventory());
        player.getInventory().setItem(9, item("ejector_upgrade").copyWithCount(6));
        menu.quickMoveStack(player, 34);
        test.assertTrue(be.getItem(3).getCount() == 6, "Shift-click upgrade into assembly bench");
        for (int i = 15; i < 20; i++) be.setItem(i, new ItemStack(Items.STONE, 64));
        run(1, be);
        test.assertTrue(target.getItem(3).getCount() == 64 && target.getItem(4).isEmpty()
                && be.getItem(19).getCount() == 64, "Six upgrades capped at 256");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void dischargeAndUpgrades(GameTestHelper test) {
        var mill = place(test, Machine.MACERATOR, 4);
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        var menu = (MachineMenu) mill.createMenu(1, player.getInventory());
        test.assertTrue(menu.slots.size() == 43 && menu.getSlot(6).x == 152 && menu.getSlot(6).y == 62, "Upgrade grid");
        test.assertTrue(menu.getSlot(1).mayPlace(new ItemStack(Items.REDSTONE)), "Redstone slot");
        test.assertTrue(!menu.getSlot(3).mayPlace(item("resin")), "Upgrade filter");
        test.assertTrue(!mill.canPlaceItemThroughFace(1, new ItemStack(Items.REDSTONE), Direction.EAST),
                "InvSlotDischarge must be manual");
        test.assertTrue(!menu.getSlot(0).mayPlace(item("re_battery")), "Invalid crushing ingredient");
        mill.setItem(1, new ItemStack(Items.REDSTONE, 3));
        run(3, mill);
        test.assertTrue(menu.capacity() == 1200 && menu.energy() == 1600 && mill.getItem(1).getCount() == 1,
                "Whole-item discharge should preserve surplus EU");
        mill.removeItem(1, 1);
        mill.setItem(0, new ItemStack(Items.RAW_COPPER));
        run(150, mill);
        mill.setItem(3, item("overclocker_upgrade"));
        mill.setItem(4, item("energy_storage_upgrade").copyWithCount(7));
        mill.setItem(5, item("transformer_upgrade"));
        run(1, mill);
        test.assertTrue(mill.rates.ticks() == 210 && mill.progress == 106 && mill.energy == 1297, "Rescaled progress");
        test.assertTrue(menu.capacity() == 71230 && mill.rates.tier() == 2, "Storage and transformer");
        mill.setItem(1, item("single_use_battery"));
        run(1, mill);
        test.assertTrue(mill.energy == 2494 && mill.getItem(1).isEmpty(), "Disposable battery");
        mill.setItem(1, item("energium_dust"));
        run(1, mill);
        test.assertTrue(mill.energy == 18491, "Energium");
        run(102, mill);
        test.assertTrue(mill.getItem(2).getCount() == 2, "Upgraded macerator output");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void liveAutomation(GameTestHelper test) {
        var world = test.getLevel();
        var gen = place(test, Machine.GENERATOR, 2);
        var press = place(test, Machine.COMPRESSOR, 3);
        var input = world.getCapability(Capabilities.ItemHandler.BLOCK, press.getBlockPos(), Direction.UP);
        var power = world.getCapability(Capabilities.ItemHandler.BLOCK, gen.getBlockPos(), Direction.NORTH);
        test.assertTrue(input.insertItem(0, new ItemStack(Items.IRON_INGOT, 9), false).isEmpty(), "Top input");
        test.assertTrue(power.insertItem(0, new ItemStack(Items.COAL), false).isEmpty(), "Side fuel");
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        var menu = (MachineMenu) press.createMenu(1, player.getInventory());
        test.assertTrue(menu.kind() == Machine.COMPRESSOR && !menu.getSlot(2).mayPlace(item("resin")), "Output slot");
        test.runAfterDelay(10, () -> {
            test.assertTrue(press.progress > 0 && press.getBlockState().getValue(MachineBlock.LIT), "Server ticker");
            test.assertTrue(menu.data.get(2) == press.progress, "Menu progress");
            test.succeed();
        });
    }

    @GameTest(template = "grove")
    public static void blockersAndFuel(GameTestHelper test) {
        var press = place(test, Machine.COMPRESSOR, 2);
        press.energy = 600;
        press.setItem(0, new ItemStack(Items.IRON_INGOT, 8));
        run(2, press);
        test.assertTrue(press.energy == 600, "Partial input consumed EU");
        press.setItem(0, new ItemStack(Items.IRON_INGOT, 9));
        press.setItem(2, new ItemStack(Items.DIRT));
        run(2, press);
        test.assertTrue(press.energy == 600, "Blocked output consumed EU");
        press.removeItem(2, 1);
        run(300, press);
        test.assertTrue(press.getItem(2).is(Items.IRON_BLOCK) && press.getItem(0).isEmpty(), "Compression");
        var iron = place(test, Machine.IRON_FURNACE, 6);
        iron.setItem(0, item("tin_ore"));
        iron.setItem(1, new ItemStack(Items.COAL));
        run(160, iron);
        test.assertTrue(iron.getItem(2).is(item("tin_ingot").getItem()) && iron.fuel == 1440, "Iron furnace");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void metalFormerModes(GameTestHelper test) {
        var world = test.getLevel();
        var former = place(test, Machine.METAL_FORMER, 4);
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(former.getBlockPos().getCenter());
        var menu = (MachineMenu) former.createMenu(1, player.getInventory());
        test.assertTrue(menu.getSlot(0).x == 17 && menu.getSlot(1).x == 17 && menu.mode() == 0, "Former layout");
        int[] counts = {10, 14, 5};
        var outputs = new String[]{"copper_cable_0", "copper_plate", "copper_cable_0"};
        for (int mode = 0; mode < 3; mode++) {
            var recipes = world.getRecipeManager().getAllRecipesFor(Machine.METAL_FORMER.recipes(mode));
            test.assertTrue(recipes.size() == counts[mode], "Recipe count in mode " + mode);
            var input = mode == 2 ? item("copper_plate") : new ItemStack(Items.COPPER_INGOT);
            test.assertTrue(menu.getSlot(0).mayPlace(input) && former.canPlaceItem(0, input), "Mode input filter");
            test.assertTrue(menu.getSlot(0).mayPlace(new ItemStack(Items.COPPER_INGOT)) == (mode != 2), "Cutting filter");
            former.setItem(0, input);
            former.energy = 2000;
            run(199, former);
            test.assertTrue(former.energy == 10 && former.getItem(2).isEmpty(), "Former time or cost");
            var tag = former.saveWithoutMetadata(world.registryAccess());
            former.mode = 0;
            former.loadWithComponents(tag, world.registryAccess());
            test.assertTrue(menu.mode() == mode && former.progress == 199, "Former mode after reload");
            run(1, former);
            var output = former.removeItem(2, 64);
            test.assertTrue(former.energy == 0 && output.is(item(outputs[mode]).getItem())
                    && output.getCount() == new int[]{3, 1, 2}[mode], "Copper output in mode " + mode);
            test.assertTrue(menu.clickMenuButton(player, 0), "Cannot switch mode");
        }
        test.assertTrue(menu.mode() == 0, "Former mode wrap");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void storageControls(GameTestHelper test) {
        var world = test.getLevel();
        var box = place(test, Machine.MFSU, 4);
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(box.getBlockPos().getCenter());
        var menu = (MachineMenu) box.createMenu(1, player.getInventory());
        box.energy = 40_000_000;
        test.assertTrue(menu.energy() == 40_000_000 && menu.capacity() == menu.energy(), "MFSU 32-bit display");
        test.assertTrue(menu.slots.size() == 42 && menu.getSlot(6).y == 114, "Storage layout");
        test.assertTrue(menu.getSlot(2).mayPlace(new ItemStack(Items.IRON_BOOTS))
                && !menu.getSlot(2).mayPlace(new ItemStack(Items.IRON_HELMET)), "Armor filter");
        test.assertTrue(!menu.clickMenuButton(player, 1), "Invalid action");
        double[] samples = {40_000_000, 40_000_000 - 2048 * 20, 2049, 0, 2047};
        for (int mode = 0; mode < samples.length; mode++) {
            box.energy = samples[mode];
            run(1, box);
            test.assertTrue(box.emitting == (mode != 0), "Storage signal " + mode);
            test.assertTrue(menu.clickMenuButton(player, 0), "Mode change " + mode);
        }
        world.setBlockAndUpdate(box.getBlockPos().above(), net.minecraft.world.level.block.Blocks.REDSTONE_BLOCK.defaultBlockState());
        box.energy = 40_000_000;
        run(1, box);
        test.assertTrue(!box.sendingEnabled(), "Redstone inhibition");
        menu.clickMenuButton(player, 0);
        box.energy -= 2048 * 20;
        run(1, box);
        test.assertTrue(!box.sendingEnabled(), "Strict surplus threshold");
        box.energy++;
        run(1, box);
        test.assertTrue(box.sendingEnabled(), "Surplus output");
        var tag = box.saveWithoutMetadata(world.registryAccess());
        menu.clickMenuButton(player, 0);
        test.assertTrue(menu.mode() == 0, "Storage mode wrap");
        box.loadWithComponents(tag, world.registryAccess());
        test.assertTrue(menu.mode() == 6, "Storage mode after reload");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void padControls(GameTestHelper test) {
        var world = test.getLevel();
        var pad = place(test, Machine.CHARGEPAD_MFSU, 4);
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(pad.getBlockPos().getCenter());
        var menu = (MachineMenu) pad.createMenu(1, player.getInventory());
        test.assertTrue(menu.slots.size() == 38 && menu.getSlot(2).y == 79, "Charging pad inventory");
        var cell = item("re_battery");
        var standing = test.makeMockServerPlayerInLevel();
        standing.setPos(pad.getBlockPos().getCenter().add(0, 0.4375, 0));
        standing.getInventory().setItem(0, cell);
        pad.energy = 4096;
        run(2, pad);
        test.assertTrue(cell.getOrDefault(IC2Port.EU.get(), 0.0) == 4096 && pad.energy == 0, "Charging pad rate");
        standing.discard();
        run(3, pad);
        test.assertTrue(!pad.emitting, "Inactive pad signal");
        menu.clickMenuButton(player, 0);
        run(1, pad);
        test.assertTrue(menu.mode() == 1 && pad.emitting, "Inverted pad signal");
        menu.clickMenuButton(player, 0);
        test.assertTrue(menu.mode() == 0, "Pad mode wrap");
        test.succeed();
    }
}
