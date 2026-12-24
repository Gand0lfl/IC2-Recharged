package dev.ic2recharged;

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
        run(299, gen, mill, furnace);
        test.assertTrue(mill.getItem(2).isEmpty(), "Macerator finished early");
        run(1, gen, mill, furnace);
        test.assertTrue(mill.getItem(2).is(item("crushed_copper").getItem()) && mill.getItem(2).getCount() == 2, "Copper yield");
        furnace.setItem(0, mill.removeItem(2, 2));
        run(200, gen, mill, furnace);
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
}
