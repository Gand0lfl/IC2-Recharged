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
