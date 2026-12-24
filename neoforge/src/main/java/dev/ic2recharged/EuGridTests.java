package dev.ic2recharged;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(IC2Port.MOD_ID)
@PrefixGameTestTemplate(false)
public class EuGridTests {
    private static BlockPos pos(GameTestHelper test, int x, int z) {
        return test.absolutePos(new BlockPos(x, 2, z));
    }

    private static MachineEntity machine(GameTestHelper test, Machine kind, int x, int z, Direction face) {
        var at = pos(test, x, z);
        test.getLevel().setBlockAndUpdate(at, kind.block.get().defaultBlockState().setValue(MachineBlock.FACING, face));
        return (MachineEntity) test.getLevel().getBlockEntity(at);
    }

    private static BlockPos wire(GameTestHelper test, String id, int x, int z, int color) {
        var at = pos(test, x, z);
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath(IC2Port.MOD_ID, id));
        var state = block.defaultBlockState();
        if (state.hasProperty(CableBlock.COLOR)) state = state.setValue(CableBlock.COLOR, color);
        test.getLevel().setBlockAndUpdate(at, state);
        return at;
    }

    private static void eu(GameTestHelper test, MachineEntity be, double expected) {
        test.assertTrue(Math.abs(be.energy - expected) < 1e-6,
                "Expected " + expected + " EU in " + be.machine.id + ", found " + be.energy);
    }

    @GameTest(template = "grove")
    public static void ringAndBranches(GameTestHelper test) {
        var gen = machine(test, Machine.GENERATOR, 2, 4, Direction.NORTH);
        var left = machine(test, Machine.MACERATOR, 5, 3, Direction.NORTH);
        var right = machine(test, Machine.EXTRACTOR, 5, 5, Direction.NORTH);
        wire(test, "copper_cable_0", 3, 4, 0);
        wire(test, "copper_cable_0", 3, 3, 0);
        wire(test, "copper_cable_0", 4, 3, 0);
        wire(test, "copper_cable_0", 4, 4, 0);
        wire(test, "copper_cable_0", 4, 5, 0);
        gen.energy = 32;
        EuGrid.send(gen, 32);
        eu(test, left, 15.4);
        eu(test, right, 15.4);
        eu(test, gen, 0);
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void breakAndColor(GameTestHelper test) {
        var gen = machine(test, Machine.GENERATOR, 2, 4, Direction.NORTH);
        var consumer = machine(test, Machine.MACERATOR, 5, 4, Direction.NORTH);
        wire(test, "copper_cable_1", 3, 4, 4);
        var middle = wire(test, "copper_cable_1", 4, 4, 6);
        gen.energy = 32;
        EuGrid.send(gen, 32);
        eu(test, gen, 32);
        eu(test, consumer, 0);
        wire(test, "copper_cable_1", 4, 4, 4);
        EuGrid.send(gen, 32);
        eu(test, consumer, 31.6);
        test.getLevel().setBlockAndUpdate(middle, Blocks.AIR.defaultBlockState());
        gen.energy = 32;
        EuGrid.send(gen, 32);
        eu(test, consumer, 31.6);
        eu(test, gen, 32);
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void transformerAndOverload(GameTestHelper test) {
        var cesu = machine(test, Machine.CESU, 2, 4, Direction.EAST);
        var transformer = machine(test, Machine.LV_TRANSFORMER, 4, 4, Direction.WEST);
        var mill = machine(test, Machine.MACERATOR, 6, 4, Direction.NORTH);
        wire(test, "tin_cable_0", 3, 4, 0);
        wire(test, "tin_cable_0", 5, 4, 0);
        cesu.energy = 128;
        EuGrid.send(cesu, 128);
        eu(test, cesu, 128);
        eu(test, transformer, 0);
        wire(test, "copper_cable_0", 3, 4, 0);
        EuGrid.send(cesu, 128);
        eu(test, transformer, 127.8);
        EuGrid.send(transformer, 32);
        eu(test, mill, 31.8);
        eu(test, transformer, 95.8);
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void chargingPad(GameTestHelper test) {
        var pad = machine(test, Machine.CHARGEPAD_BATBOX, 4, 4, Direction.EAST);
        var center = pad.getBlockPos().getCenter();
        var player = test.makeMockServerPlayerInLevel();
        player.setPos(center.x, pad.getBlockPos().getY() + 1, center.z);
        player.getInventory().setItem(0, new ItemStack(IC2Port.BATTERIES.getFirst().get()));
        pad.energy = 32;
        test.runAfterDelay(6, () -> {
            double charge = player.getInventory().getItem(0).getOrDefault(IC2Port.EU.get(), 0.0);
            player.discard();
            test.assertTrue(Math.abs(charge - 32) < 1e-6, "Player battery received " + charge + " EU");
            eu(test, pad, 0);
            test.succeed();
        });
    }

    @GameTest(template = "grove")
    public static void stepUpAndSave(GameTestHelper test) {
        var transformer = machine(test, Machine.LV_TRANSFORMER, 4, 4, Direction.EAST);
        var store = machine(test, Machine.CESU, 6, 4, Direction.EAST);
        wire(test, "copper_cable_0", 5, 4, 0);
        var gen = machine(test, Machine.GENERATOR, 3, 4, Direction.NORTH);
        var world = test.getLevel();
        world.setBlockAndUpdate(transformer.getBlockPos().above(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        gen.energy = 32;
        EuGrid.send(gen, 32);
        eu(test, transformer, 32);
        transformer.energy = 127;
        MachineEntity.tick(world, transformer.getBlockPos(), transformer.getBlockState(), transformer);
        eu(test, store, 0);
        gen.energy = 32;
        EuGrid.send(gen, 32);
        MachineEntity.tick(world, transformer.getBlockPos(), transformer.getBlockState(), transformer);
        eu(test, store, 127.8);
        eu(test, transformer, 0);
        var tag = store.saveWithoutMetadata(world.registryAccess());
        store.energy = 0;
        store.loadWithComponents(tag, world.registryAccess());
        eu(test, store, 127.8);
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void storageAndRedstone(GameTestHelper test) {
        var gen = machine(test, Machine.GENERATOR, 2, 4, Direction.NORTH);
        var box = machine(test, Machine.BATBOX, 4, 4, Direction.EAST);
        var consumer = machine(test, Machine.MACERATOR, 6, 4, Direction.NORTH);
        var detector = wire(test, "detector_cable", 3, 4, 0);
        var splitter = wire(test, "splitter_cable", 5, 4, 0);
        gen.energy = 32;
        EuGrid.send(gen, 32);
        eu(test, box, 31.5);
        var world = test.getLevel();
        test.assertTrue(world.getBlockState(detector).getValue(CableBlock.POWERED), "No detector pulse");
        world.setBlockAndUpdate(splitter.above(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        EuGrid.send(box, 32);
        eu(test, consumer, 0);
        world.setBlockAndUpdate(splitter.above(), Blocks.AIR.defaultBlockState());
        EuGrid.send(box, 32);
        eu(test, consumer, 31);
        eu(test, box, 0);
        test.succeed();
    }
}
