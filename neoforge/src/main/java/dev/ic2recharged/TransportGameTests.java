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
