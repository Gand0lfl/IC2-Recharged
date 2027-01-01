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
    public static void geothermalCable(GameTestHelper test) {
        var gen = machine(test, Machine.GEO_GENERATOR, 2, 4, Direction.NORTH);
        var sink = machine(test, Machine.MACERATOR, 4, 4, Direction.NORTH);
        wire(test, "copper_cable_1", 3, 4, 0);
        gen.logistics.tank.setFluid(new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.LAVA, 4));
        test.runAfterDelay(8, () -> {
            eu(test, sink, 40);
            eu(test, gen, 0);
            test.succeed();
        });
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
        test.runAfterDelay(6, () -> {
            test.assertTrue(left.energy + right.energy == 32 && left.energy * right.energy == 0,
                    "The first demanding branch consumes the packet");
            eu(test, gen, 0);
            test.succeed();
        });
    }

    @GameTest(template = "grove")
    public static void breakAndColor(GameTestHelper test) {
        var gen = machine(test, Machine.GENERATOR, 2, 4, Direction.NORTH);
        var consumer = machine(test, Machine.MACERATOR, 5, 4, Direction.NORTH);
        wire(test, "copper_cable_1", 3, 4, 4);
        var middle = wire(test, "copper_cable_1", 4, 4, 6);
        gen.energy = 32;
        test.runAfterDelay(6, () -> {
            eu(test, consumer, 0);
            wire(test, "copper_cable_1", 4, 4, 4);
        });
        test.runAfterDelay(12, () -> {
            eu(test, consumer, 32);
            test.getLevel().removeBlock(middle, false);
            gen.energy = 32;
        });
        test.runAfterDelay(18, () -> {
            eu(test, consumer, 32);
            eu(test, gen, 32);
            test.succeed();
        });
    }

    @GameTest(template = "grove")
    public static void mfsuFurnace(GameTestHelper test) {
        var source = machine(test, Machine.MFSU, 3, 4, Direction.EAST);
        var furnace = machine(test, Machine.ELECTRIC_FURNACE, 4, 4, Direction.NORTH);
        source.energy = 2047;
        test.runAfterDelay(6, () -> {
            eu(test, furnace, 0);
            source.energy = 2048;
        });
        test.runAfterDelay(10, () -> {
            test.assertTrue(test.getLevel().isEmptyBlock(furnace.getBlockPos()), "Overloaded furnace survived");
            eu(test, source, 1448);
            test.succeed();
        });
    }

    @GameTest(template = "grove")
    public static void smallDemandAndUpgrades(GameTestHelper test) {
        var source = machine(test, Machine.MFSU, 2, 4, Direction.EAST);
        var furnace = machine(test, Machine.ELECTRIC_FURNACE, 3, 4, Direction.NORTH);
        source.energy = 4096;
        furnace.energy = 568;
        test.runAfterDelay(6, () -> {
            eu(test, furnace, 600);
            test.assertTrue(!furnace.isRemoved(), "32 EU should be safe");
            furnace.setItem(3, new ItemStack(Machine.TRANSFORMER.get(), 3));
            furnace.energy = 0;
        });
        test.runAfterDelay(10, () -> {
            eu(test, furnace, 600);
            eu(test, source, 3464);
            test.assertTrue(!furnace.isRemoved(), "Upgraded furnace exploded");
            test.succeed();
        });
    }

    @GameTest(template = "grove")
    public static void conductorMeltsFirst(GameTestHelper test) {
        var source = machine(test, Machine.MFSU, 2, 4, Direction.EAST);
        var cable = wire(test, "copper_cable_1", 3, 4, 0);
        var furnace = machine(test, Machine.ELECTRIC_FURNACE, 4, 4, Direction.NORTH);
        source.energy = 2048;
        test.runAfterDelay(6, () -> {
            eu(test, furnace, 600);
            test.assertTrue(!furnace.isRemoved() && test.getLevel().isEmptyBlock(cable), "Expected melted copper only");
            test.succeed();
        });
    }

    @GameTest(template = "grove")
    public static void transformerAndLoss(GameTestHelper test) {
        var transformer = machine(test, Machine.LV_TRANSFORMER, 1, 4, Direction.WEST);
        for (int x = 2; x < 7; x++) wire(test, "tin_cable_1", x, 4, 0);
        var mill = machine(test, Machine.MACERATOR, 7, 4, Direction.NORTH);
        transformer.energy = 256;
        test.runAfterDelay(7, () -> {
            eu(test, transformer, 0);
            eu(test, mill, 248);
            test.succeed();
        });
    }

    @GameTest(template = "grove")
    public static void glassCarriesOverload(GameTestHelper test) {
        var source = machine(test, Machine.MFSU, 2, 4, Direction.EAST);
        var wire = wire(test, "glass_cable", 3, 4, 0);
        var furnace = machine(test, Machine.ELECTRIC_FURNACE, 4, 4, Direction.NORTH);
        source.energy = 2048;
        test.runAfterDelay(6, () -> {
            test.assertTrue(test.getLevel().isEmptyBlock(furnace.getBlockPos()), "Glass did not conduct the overload");
            test.assertTrue(test.getLevel().getBlockState(wire).getBlock() instanceof CableBlock, "Glass melted");
            eu(test, source, 1448);
            test.succeed();
        });
    }

    @GameTest(template = "grove")
    public static void shockPerPath(GameTestHelper test) {
        var source = machine(test, Machine.CESU, 2, 4, Direction.EAST);
        var wire = wire(test, "copper_cable_0", 3, 4, 0);
        wire(test, "copper_cable_0", 4, 4, 0);
        var sink = machine(test, Machine.MFSU, 5, 4, Direction.EAST);
        var world = test.getLevel();
        var golem = net.minecraft.world.entity.EntityType.IRON_GOLEM.create(world);
        golem.setNoGravity(true);
        golem.setNoAi(true);
        golem.setPos(wire.getCenter().add(0.5, 0.6, 0));
        world.addFreshEntity(golem);
        source.energy = 128;
        test.runAfterDelay(6, () -> {
            eu(test, sink, 128);
            test.assertTrue(golem.getHealth() == 98, "Two bare wires on one path must cause a single 2 HP shock");
            golem.discard();
            test.succeed();
        });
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
        test.runAfterDelay(6, () -> {
            eu(test, transformer, 32);
            eu(test, store, 0);
            transformer.energy = 128;
        });
        test.runAfterDelay(10, () -> {
            eu(test, transformer, 0);
            var tag = store.saveWithoutMetadata(world.registryAccess());
            store.energy = 0;
            store.loadWithComponents(tag, world.registryAccess());
            eu(test, store, 128);
            test.succeed();
        });
    }

    @GameTest(template = "grove")
    public static void storageAndRedstone(GameTestHelper test) {
        var box = machine(test, Machine.BATBOX, 2, 4, Direction.EAST);
        var consumer = machine(test, Machine.MFSU, 6, 4, Direction.EAST);
        var detector = wire(test, "detector_cable", 3, 4, 0);
        var splitter = wire(test, "splitter_cable", 5, 4, 0);
        wire(test, "copper_cable_1", 4, 4, 0);
        var world = test.getLevel();
        world.setBlockAndUpdate(splitter.above(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        box.energy = 1600;
        test.runAfterDelay(6, () -> {
            eu(test, consumer, 0);
            world.removeBlock(splitter.above(), false);
        });
        test.runAfterDelay(42, () -> {
            test.assertTrue(world.getBlockState(detector).getValue(CableBlock.POWERED), "No detector signal");
            test.assertTrue(consumer.energy > 0, "Disconnected splitter");
            test.succeed();
        });
    }
}
