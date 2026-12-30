package dev.ic2recharged;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

@GameTestHolder(IC2Port.MOD_ID)
@PrefixGameTestTemplate(false)
public class TransportGameTests {
    private static BlockPos pos(GameTestHelper test) { return test.absolutePos(new BlockPos(4, 3, 4)); }

    private static MachineEntity machine(GameTestHelper test, BlockPos pos, Machine kind) {
        test.getLevel().setBlockAndUpdate(pos, kind.block.get().defaultBlockState());
        return (MachineEntity) test.getLevel().getBlockEntity(pos);
    }

    private static PipeEntity pipe(GameTestHelper test, BlockPos pos, int variant) {
        test.getLevel().setBlockAndUpdate(pos, FluidPipe.PIPES.get(variant).get().defaultBlockState());
        return (PipeEntity) test.getLevel().getBlockEntity(pos);
    }

    private static FluidStack water(int amount) { return new FluidStack(Fluids.WATER, amount); }

    @GameTest(template = "grove")
    public static void worldCell(GameTestHelper test) {
        var world = test.getLevel();
        var pos = pos(test);
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        var hand = InteractionHand.MAIN_HAND;
        world.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        world.setBlockAndUpdate(pos, Blocks.WATER.defaultBlockState());
        player.moveTo(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 0, 90);
        player.setItemInHand(hand, new ItemStack(Materials.CELL.get()));
        var filled = Materials.CELL.get().use(world, player, hand).getObject();
        test.assertTrue(world.getFluidState(pos).isEmpty() && filled.is(Materials.FILLED_CELL.get())
                && filled.get(IC2Port.FLUID.get()).getAmount() == 1000, "Collect water source");
        player.setItemInHand(hand, filled);
        var empty = filled.getItem().use(world, player, hand).getObject();
        test.assertTrue(world.getFluidState(pos).isSourceOfType(Fluids.WATER) && empty.is(Materials.CELL.get()),
                "Place water against solid face");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void cellInteraction(GameTestHelper test) {
        var world = test.getLevel();
        var pos = pos(test);
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        var hand = InteractionHand.MAIN_HAND;
        var be = machine(test, pos, Machine.IRON_TANK);
        var tank = be.logistics.tank;
        tank.fill(water(713), EXECUTE);
        var block = be.machine.block.get();
        var hit = new BlockHitResult(pos.getCenter().add(0, 0.5, 0), Direction.UP, pos, false);
        player.setItemInHand(hand, new ItemStack(Materials.CELL.get()));
        block.useItemOn(player.getItemInHand(hand), be.getBlockState(), world, pos, player, hand, hit);
        var filled = player.getItemInHand(hand);
        test.assertTrue(tank.isEmpty() && filled.is(Materials.FILLED_CELL.get())
                && filled.get(IC2Port.FLUID.get()).getAmount() == 713, "Partial universal fluid cell");
        block.useItemOn(filled, be.getBlockState(), world, pos, player, hand, hit);
        test.assertTrue(tank.getFluidAmount() == 713 && player.getItemInHand(hand).is(Materials.CELL.get()), "Empty into tank");
        tank.fill(water(287), EXECUTE);
        player.setItemInHand(hand, new ItemStack(Items.BUCKET));
        block.useItemOn(player.getItemInHand(hand), be.getBlockState(), world, pos, player, hand, hit);
        test.assertTrue(tank.isEmpty() && player.getItemInHand(hand).is(Items.WATER_BUCKET), "Vanilla bucket");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void tankUpgrades(GameTestHelper test) {
        var pos = pos(test);
        var tank = machine(test, pos, Machine.TANK);
        var neighbor = machine(test, pos.east(), Machine.STEEL_TANK).logistics.tank;
        neighbor.fill(water(800), EXECUTE);
        tank.setItem(0, new ItemStack(Machine.FLUID_PULLING.get(), 2));
        test.assertTrue(tank.canPlaceItem(0, tank.getItem(0)) && !tank.canPlaceItem(1, new ItemStack(Machine.SPEED.get())),
                "Tank accepts fluid transfer upgrades only");
        tank.logistics.tick();
        test.assertTrue(tank.logistics.tank.getFluidAmount() == 200 && tank.logistics.comparator() == 1, "Pull 200 mB");
        tank.setItem(0, new ItemStack(Machine.FLUID_EJECTOR.get()));
        tank.logistics.tick();
        test.assertTrue(neighbor.getFluidAmount() == 650 && tank.logistics.tank.getFluidAmount() == 150, "Eject 50 mB");
        var pump = machine(test, pos.west(), Machine.PUMP);
        pump.progress = 10;
        pump.setItem(3, new ItemStack(Machine.SPEED.get()));
        pump.setItem(4, new ItemStack(Machine.TRANSFORMER.get()));
        pump.refreshRates();
        test.assertTrue(pump.rates.ticks() == 14 && pump.rates.demand() == 2 && pump.rates.capacity() == 48
                && pump.progress == 7 && pump.inputVoltage() == 128, "Pump upgrade rescaling");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void tankDrops(GameTestHelper test) {
        var world = test.getLevel();
        var pos = pos(test);
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        world.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        for (var kind : List.of(Machine.BRONZE_TANK, Machine.IRON_TANK, Machine.STEEL_TANK, Machine.IRIDIUM_TANK)) {
            var be = machine(test, pos, kind);
            int size = kind == Machine.IRIDIUM_TANK ? 1024000 : kind == Machine.STEEL_TANK ? 128000 : 32000;
            var port = world.getCapability(Capabilities.FluidHandler.BLOCK, pos, Direction.DOWN);
            test.assertTrue(port.fill(water(size + 1), EXECUTE) == size, kind.id + " capacity");
            port.drain(17, EXECUTE);
            test.assertTrue(port.fill(new FluidStack(Fluids.LAVA, 17), EXECUTE) == 0, "No mixing");
            var menu = new LogisticsMenu(1, player.getInventory(), kind, be);
            test.assertTrue(menu.value(6) == size - 17, "Large amount sync");
            world.destroyBlock(pos, true);
            var drops = world.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(0.5));
            test.assertTrue(drops.size() == 1, "Single packed tank");
            var packed = drops.getFirst().getItem().copy();
            drops.getFirst().discard();
            test.assertTrue(packed.has(IC2Port.FLUID.get()), "Drop lost fluid");
            player.setItemInHand(InteractionHand.MAIN_HAND, packed);
            var hit = new BlockHitResult(pos.getCenter().add(0, -0.5, 0), Direction.UP, pos.below(), false);
            packed.getItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
            var restored = (MachineEntity) world.getBlockEntity(pos);
            test.assertTrue(restored.logistics.tank.getFluidAmount() == size - 17, "Placement restores amount");
            world.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        }
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void pumpCycle(GameTestHelper test) {
        var world = test.getLevel();
        var pos = pos(test);
        var pump = machine(test, pos, Machine.PUMP);
        world.setBlockAndUpdate(pos.north(), Blocks.WATER.defaultBlockState());
        pump.energy = 19;
        pump.logistics.runMachine();
        test.assertTrue(pump.progress == 0, "Requires a full cycle reserve");
        pump.energy = 40;
        for (int i = 0; i < 20; i++) pump.logistics.runMachine();
        test.assertTrue(pump.progress == 20 && pump.energy == 20 && pump.logistics.tank.isEmpty(), "20 paid ticks");
        pump.logistics.runMachine();
        test.assertTrue(pump.progress == 0 && pump.energy == 20 && pump.logistics.tank.getFluidAmount() == 1000
                && world.getFluidState(pos.north()).isEmpty(), "World source on tick 21");
        pump.setItem(0, new ItemStack(Materials.CELL.get()));
        pump.logistics.runMachine();
        test.assertTrue(pump.logistics.tank.isEmpty() && pump.getItem(2).is(Materials.FILLED_CELL.get()), "Cell filled");
        var regulator = machine(test, pos.south(), Machine.FLUID_REGULATOR);
        regulator.setItem(0, pump.removeItem(2, 1));
        regulator.logistics.runMachine();
        test.assertTrue(regulator.logistics.tank.getFluidAmount() == 1000 && regulator.getItem(2).is(Materials.CELL.get()),
                "Regulator drains cell before processing");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void regulatorRate(GameTestHelper test) {
        var pos = pos(test);
        var be = machine(test, pos, Machine.FLUID_REGULATOR);
        var regulator = be.logistics;
        var target = machine(test, pos.north(), Machine.TANK).logistics;
        test.assertTrue(be.inputVoltage() == 2048 && regulator.fluidPort(Direction.NORTH) == null, "Tier and output face");
        regulator.fluidPort(Direction.EAST).fill(water(3000), EXECUTE);
        regulator.button(0);
        regulator.button(3);
        regulator.button(7);
        be.energy = 20;
        regulator.clock = 1;
        for (int i = 0; i < 19; i++) regulator.runMachine();
        test.assertTrue(target.tank.isEmpty(), "Seconds mode phase");
        regulator.runMachine();
        test.assertTrue(target.tank.getFluidAmount() == 999 && be.energy == 10, "One dose per second");
        target.tank.setFluid(water(23990));
        regulator.button(8);
        var provider = test.getLevel().registryAccess();
        var saved = be.saveWithoutMetadata(provider);
        regulator.button(4);
        regulator.button(9);
        be.loadWithComponents(saved, provider);
        regulator.runMachine();
        test.assertTrue(target.tank.getFluidAmount() == 24000 && target.comparator() == 15
                && regulator.tank.getFluidAmount() == 1002 && be.energy == 0, "Partial acceptance consumes full dose");
        be.energy = 10;
        regulator.runMachine();
        test.assertTrue(be.energy == 10 && regulator.tank.getFluidAmount() == 1002, "Blocked output is free");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void circulatingWater(GameTestHelper test) {
        var pos = pos(test);
        var pump = machine(test, pos, Machine.PUMP);
        var source = machine(test, pos.north(), Machine.IRON_TANK).logistics.tank;
        var feed = pipe(test, pos.east(), 7);
        var regulator = machine(test, pos.east().north(), Machine.FLUID_REGULATOR);
        var world = test.getLevel();
        world.setBlockAndUpdate(regulator.getBlockPos(), regulator.getBlockState().setValue(MachineBlock.FACING, Direction.WEST));
        feed.connect(Direction.WEST, true);
        feed.attach(Direction.WEST, 2);
        feed.connect(Direction.NORTH, true);
        source.fill(water(1000), EXECUTE);
        pump.energy = 40;
        regulator.energy = 100;
        regulator.logistics.button(1);
        regulator.logistics.button(8);
        for (int i = 0; i < 21; i++) MachineEntity.tick(world, pos, pump.getBlockState(), pump);
        test.assertTrue(source.isEmpty(), "First leg pumped");
        for (int i = 0; i < 10; i++) {
            feed.tick();
            MachineEntity.tick(world, regulator.getBlockPos(), regulator.getBlockState(), regulator);
        }
        test.assertTrue(source.getFluidAmount() == 1000 && pump.logistics.tank.isEmpty() && feed.tank.isEmpty()
                && regulator.logistics.tank.isEmpty() && regulator.energy == 0 && pump.energy == 20,
                "Closed circuit returns all water for 120 EU");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void fluidLoop(GameTestHelper test) {
        var pos = pos(test);
        var source = machine(test, pos.north(), Machine.IRON_TANK).logistics.tank;
        var pump = machine(test, pos, Machine.PUMP);
        var pipe = pipe(test, pos.south(), 7);
        var dest = machine(test, pos.south(2), Machine.BRONZE_TANK).logistics.tank;
        pipe.connect(Direction.NORTH, true);
        pipe.connect(Direction.SOUTH, true);
        pipe.attach(Direction.NORTH, 2);
        source.fill(water(837), EXECUTE);
        pump.energy = 40;
        for (int i = 0; i < 21; i++) pump.logistics.runMachine();
        test.assertTrue(source.isEmpty() && pump.logistics.tank.getFluidAmount() == 837, "Partial tank pumping");
        for (int i = 0; i < 7; i++) pipe.tick();
        test.assertTrue(dest.getFluidAmount() == 837 && pipe.tank.isEmpty() && pump.logistics.tank.isEmpty(),
                "Pump to MV attachment to tank conserves fluid");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void fluidCrafting(GameTestHelper test) {
        recipe(test, "A AA AABA", "mining_pipe", 16, "iron_plate", "treetap");
        recipe(test, "ABAACADED", "pump", 1, "fluid_cell", "circuit", "machine", "mining_pipe", "treetap");
        recipe(test, "AAABCBADA", "fluid_regulator", 1, "iron_casing", "fluid_cell", "electric_motor", "circuit");
        for (String material : List.of("bronze", "iron", "steel", "iridium"))
            recipe(test, "ABAB BABA", material + "_tank", 1,
                    material.equals("iridium") ? material : material + "_plate", "fluid_cell");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void pipeTools(GameTestHelper test) {
        var world = test.getLevel();
        var pos = pos(test);
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        var hand = InteractionHand.MAIN_HAND;
        var origin = pipe(test, pos, 0);
        var stack = new ItemStack(FluidPipe.PIPES.get(6).get());
        player.setItemInHand(hand, stack);
        var hit = new BlockHitResult(pos.getCenter().add(0.5, 0, 0), Direction.EAST, pos, false);
        stack.getItem().useOn(new UseOnContext(player, hand, hit));
        var neighbor = (PipeEntity) world.getBlockEntity(pos.east());
        test.assertTrue(neighbor != null && neighbor.connected(Direction.WEST) && origin.connected(Direction.EAST),
                "Placement connects only the clicked neighbor");
        var wrench = new ItemStack(Materials.NEW_WRENCH.get());
        player.setItemInHand(hand, wrench);
        var block = (FluidPipe) origin.getBlockState().getBlock();
        block.useItemOn(wrench, origin.getBlockState(), world, pos, player, hand, hit);
        test.assertTrue(!neighbor.connected(Direction.WEST) && !origin.connected(Direction.EAST), "Wrench closes both ends");
        var edge = new BlockHitResult(pos.getCenter().add(0.25, 0.5, 0), Direction.UP, pos, false);
        var corner = new BlockHitResult(pos.getCenter().add(0.25, 0.5, -0.25), Direction.UP, pos, false);
        test.assertTrue(FluidPipe.select(edge) == Direction.EAST && FluidPipe.select(corner) == Direction.DOWN,
                "Quarter boundaries and corners");
        block.useItemOn(wrench, origin.getBlockState(), world, pos, player, hand, edge);
        test.assertTrue(origin.connected(Direction.EAST) && neighbor.connected(Direction.WEST), "Wrench reopens");
        var cover = new ItemStack(FluidPipe.LV.get(), 2);
        player.setItemInHand(hand, cover);
        block.useItemOn(cover, origin.getBlockState(), world, pos, player, hand, hit);
        block.useItemOn(cover, origin.getBlockState(), world, pos, player, hand, hit);
        test.assertTrue(cover.getCount() == 1, "Do not replace an installed pump");
        test.assertTrue(origin.getBlockState().getCollisionShape(world, pos).max(Direction.Axis.X) == 1,
                "Connected pump reaches face");
        player.setItemInHand(hand, wrench);
        block.useItemOn(wrench, origin.getBlockState(), world, pos, player, hand, hit);
        test.assertTrue(origin.getBlockState().getCollisionShape(world, pos).max(Direction.Axis.X) == 0.625,
                "Closed pump leaves only the tiny pipe core for collision");
        var tool = new ItemStack(FluidPipe.CROWBAR.get());
        player.setItemInHand(hand, tool);
        block.useItemOn(tool, origin.getBlockState(), world, pos, player, hand, hit);
        test.assertTrue(tool.getDamageValue() == 1 && world.getEntitiesOfClass(ItemEntity.class,
                new AABB(pos).inflate(1)).stream().anyMatch(e -> e.getItem().is(FluidPipe.LV.get())), "Remove and drop pump");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void pipeBreak(GameTestHelper test) {
        var world = test.getLevel();
        var pos = pos(test);
        pipe(test, pos, 2).tank.fill(water(1000), EXECUTE);
        world.destroyBlock(pos, true);
        test.assertTrue(world.getFluidState(pos).isEmpty(), "Exactly 1000 mB must not spill");
        pipe(test, pos, 2).tank.fill(water(1001), EXECUTE);
        world.destroyBlock(pos, true);
        test.assertTrue(world.getFluidState(pos).isSourceOfType(Fluids.WATER), "Spill above 1000 mB");
        test.succeed();
    }

    private static void recipe(GameTestHelper test, String pattern, String expected, int count, String... ids) {
        var items = new java.util.ArrayList<ItemStack>();
        var world = test.getLevel();
        for (char c : pattern.toCharArray()) items.add(c == ' ' ? ItemStack.EMPTY :
                new ItemStack(item(ids[c - 'A'])));
        var input = CraftingInput.of(3, items.size() / 3, items);
        var recipe = world.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, world)
                .orElseThrow(() -> new AssertionError("Missing " + expected)).value();
        var result = recipe.assemble(input, world.registryAccess());
        test.assertTrue(result.is(item(expected)) && result.getCount() == count, "Expected " + expected + ", got " + result);
        if (expected.equals("fluid_distributor"))
            test.assertTrue(recipe.getRemainingItems(input).stream().allMatch(ItemStack::isEmpty), "Consume fluid cells");
    }

    private static Item item(String name) {
        var id = net.minecraft.resources.ResourceLocation.parse(name.contains(":") ? name : IC2Port.MOD_ID + ":" + name);
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.get(id);
    }

    @GameTest(template = "grove")
    public static void transportCrafting(GameTestHelper test) {
        for (var metal : List.of("bronze", "steel")) {
            recipe(test, "AAA   AAA", metal + "_pipe_tiny", 6, metal + "_casing");
            recipe(test, "A AA AA A", metal + "_pipe_small", 3, metal + "_casing");
            recipe(test, "AAA   AAA", metal + "_pipe_medium", 2, metal + "_plate");
            recipe(test, "A AA AA A", metal + "_pipe_large", 1, metal + "_plate");
        }
        recipe(test, "ABC", "pump_lv", 1, "bronze_pipe_medium", "minecraft:piston", "copper_cable_1");
        recipe(test, "ABC", "pump_mv", 1, "steel_pipe_medium", "minecraft:piston", "gold_cable_1");
        recipe(test, " ABABABA ", "crowbar", 1, "minecraft:red_dye", "bronze_ingot");
        recipe(test, "ABAB BABA", "wooden_storage_box", 1, "minecraft:oak_log", "minecraft:oak_planks");
        for (var metal : List.of("iron", "bronze", "steel"))
            recipe(test, "ABAB BABA", metal + "_storage_box", 1, metal + "_plate", metal + "_casing");
        recipe(test, "ABAB BABA", "iridium_storage_box", 1, "iridium", "steel_plate");
        recipe(test, "AAAABACCC", "fluid_distributor", 1, "fluid_ejector_upgrade", "machine", "fluid_cell");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void storageBoxDrops(GameTestHelper test) {
        var world = test.getLevel();
        var pos = pos(test);
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        int i = 0;
        for (var kind : List.of(Machine.WOODEN_STORAGE_BOX, Machine.IRON_STORAGE_BOX, Machine.BRONZE_STORAGE_BOX,
                Machine.STEEL_STORAGE_BOX, Machine.IRIDIUM_STORAGE_BOX)) {
            var box = machine(test, pos, kind);
            int size = new int[]{27, 45, 45, 63, 126}[i++];
            var handler = world.getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.DOWN);
            test.assertTrue(handler != null && handler.getSlots() == size, kind.id + " slot count");
            handler.insertItem(size - 1, new ItemStack(Items.DIAMOND, 17), false);
            var battery = IC2Port.BATTERIES.getFirst().get().full();
            box.setItem(0, battery);
            world.destroyBlock(pos, true);
            var drops = world.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(0.5));
            test.assertTrue(drops.size() == 1, kind.id + " should drop one packed box, got " + drops.size());
            var packed = drops.getFirst().getItem().copy();
            drops.getFirst().discard();
            test.assertTrue(packed.is(kind.block.get().asItem()) && packed.has(DataComponents.CONTAINER), "Packed content");
            world.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
            player.setItemInHand(InteractionHand.MAIN_HAND, packed);
            var hit = new BlockHitResult(pos.getCenter().add(0, -0.5, 0), Direction.UP, pos.below(), false);
            packed.getItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
            var restored = (MachineEntity) world.getBlockEntity(pos);
            test.assertTrue(restored != null && ItemStack.matches(restored.getItem(0), battery)
                    && restored.getItem(size - 1).getCount() == 17, kind.id + " restore components and last slot");
            world.destroyBlock(pos, false);
        }
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void pipeRate(GameTestHelper test) {
        var pos = pos(test);
        var target = machine(test, pos.east(), Machine.CANNER);
        int[] volumes = {400, 800, 2400, 4800, 800, 1600, 4800, 9600};
        for (int i = 0; i < volumes.length; i++) {
            var pipe = pipe(test, pos, i);
            test.assertTrue(pipe.port(Direction.WEST) == null, "Closed by default");
            pipe.connect(Direction.EAST, true);
            test.assertTrue(pipe.port(Direction.EAST).fill(water(10000), EXECUTE) == volumes[i], "Capacity " + i);
            pipe.tick();
            test.assertTrue(target.canner.input.getFluidAmount() == volumes[i] / 20
                    && pipe.tank.getFluidAmount() == volumes[i] * 19 / 20, "Machine limit " + i);
            target.canner.input.setFluid(FluidStack.EMPTY);
            pipe.tank.setFluid(FluidStack.EMPTY);
        }
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void pipeBalance(GameTestHelper test) {
        var pos = pos(test);
        var source = pipe(test, pos, 2);
        var east = pipe(test, pos.east(), 2);
        var west = pipe(test, pos.west(), 2);
        source.connect(Direction.EAST, true);
        source.connect(Direction.WEST, true);
        source.tank.fill(water(602), EXECUTE);
        source.tick();
        test.assertTrue(source.tank.getFluidAmount() == 200 && east.tank.getFluidAmount() == 201
                && west.tank.getFluidAmount() == 201, "Remainder goes to distinct random pipes");
        source.connect(Direction.EAST, false);
        test.assertTrue(!east.connected(Direction.WEST), "Mirror wrench toggle");
        source.tank.setFluid(water(999));
        west.tank.setFluid(new FluidStack(Fluids.LAVA, 20));
        source.tick();
        test.assertTrue(source.tank.getFluidAmount() == 999 && west.tank.getFluidAmount() == 20,
                "No fluid mixing or disconnected transfers");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void pumpCovers(GameTestHelper test) {
        var pos = pos(test);
        var source = machine(test, pos.west(), Machine.CANNER);
        var target = machine(test, pos.east(), Machine.CANNER);
        var pipe = pipe(test, pos, 2);
        source.canner.output.setFluid(water(1000));
        pipe.connect(Direction.WEST, true);
        pipe.connect(Direction.EAST, true);
        test.assertTrue(pipe.attach(Direction.WEST, 1) && !pipe.attach(Direction.WEST, 2), "One cover per side");
        pipe.tick();
        test.assertTrue(target.canner.input.getFluidAmount() == 32 && source.canner.output.getFluidAmount() == 968,
                "Pump runs before distribution");
        pipe.detach(Direction.WEST);
        pipe.attach(Direction.WEST, 2);
        var provider = test.getLevel().registryAccess();
        var saved = pipe.saveWithoutMetadata(provider);
        pipe.connect(Direction.WEST, false);
        pipe.loadWithComponents(saved, provider);
        pipe.tick();
        test.assertTrue(target.canner.input.getFluidAmount() == 152 && pipe.tank.getFluidAmount() == 8
                && source.canner.output.getFluidAmount() == 840, "128 in and 120 out");
        test.assertTrue(pipe.port(Direction.WEST).drain(8, EXECUTE).isEmpty(), "Covered side is input only");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void fluidDistributor(GameTestHelper test) {
        var pos = pos(test);
        var be = machine(test, pos, Machine.FLUID_DISTRIBUTOR);
        var west = machine(test, pos.west(), Machine.CANNER);
        var east = machine(test, pos.east(), Machine.CANNER);
        var north = machine(test, pos.north(), Machine.CANNER);
        var router = be.logistics;
        test.assertTrue(router.fluidPort(Direction.NORTH).fill(water(1001), EXECUTE) == 1000
                && router.fluidPort(Direction.WEST) == null, "Only front accepts in distribution mode");
        west.canner.input.setFluid(water(7900));
        router.tick();
        test.assertTrue(west.canner.input.getFluidAmount() == 8000 && east.canner.input.getFluidAmount() == 900,
                "Rebalance after a partial fill");
        west.canner.input.setFluid(FluidStack.EMPTY);
        router.tank.fill(water(5), EXECUTE);
        router.tick();
        test.assertTrue(west.canner.input.getFluidAmount() == 3 && east.canner.input.getFluidAmount() == 902,
                "Enum order assigns last mB to west");
        router.button(1);
        test.assertTrue(router.fluidPort(Direction.NORTH) == null && router.fluidPort(Direction.DOWN) != null,
                "Input faces reversed");
        router.fluidPort(Direction.WEST).fill(water(777), EXECUTE);
        var provider = test.getLevel().registryAccess();
        var saved = be.saveWithoutMetadata(provider);
        be.mode = 0;
        router.tank.setFluid(FluidStack.EMPTY);
        be.loadWithComponents(saved, provider);
        router.tick();
        test.assertTrue(north.canner.input.getFluidAmount() == 777 && router.tank.isEmpty(), "Persisted concentration mode");
        test.succeed();
    }
}
