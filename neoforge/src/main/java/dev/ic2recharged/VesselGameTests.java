package dev.ic2recharged;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static dev.ic2recharged.IndustrialFluids.Liquid.*;
import static dev.ic2recharged.Machine.*;
import static dev.ic2recharged.TransportGameTests.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

@GameTestHolder(IC2Port.MOD_ID)
@PrefixGameTestTemplate(false)
public class VesselGameTests {
    private static ItemStack part(String id) { return new ItemStack(Canning.item(id)); }
    private static BlockPos center(GameTestHelper test) { return test.absolutePos(new BlockPos(4, 4, 4)); }

    private static Reactor build(GameTestHelper test, BlockPos center) {
        var world = test.getLevel();
        var core = machine(test, center, NUCLEAR_REACTOR);
        for (var side : Direction.values()) machine(test, center.relative(side), REACTOR_CHAMBER);
        int blocks = 0;
        for (int x = -2; x <= 2; x++) for (int y = -2; y <= 2; y++) for (int z = -2; z <= 2; z++) {
            if (Math.abs(x) < 2 && Math.abs(y) < 2 && Math.abs(z) < 2) continue;
            world.setBlockAndUpdate(center.offset(x,y,z), Materials.ROCKS.get("reactor_vessel").get().defaultBlockState());
            blocks++;
        }
        test.assertTrue(blocks == 98, "Six complete faces including corners");
        machine(test, center.north(2), REACTOR_ACCESS_HATCH);
        machine(test, center.south(2), REACTOR_FLUID_PORT);
        machine(test, center.above(2), REACTOR_REDSTONE_PORT);
        core.reactor.clock = 0;
        core.reactor.tick();
        return core.reactor;
    }

    private static void cycle(Reactor reactor) {
        reactor.clock = 0;
        reactor.tick();
    }

    @GameTest(template = "grove")
    public static void vesselPorts(GameTestHelper test) {
        var pos = center(test);
        var world = test.getLevel();
        var r = build(test, pos);
        var fluid = world.getCapability(Capabilities.FluidHandler.BLOCK, pos.south(2), Direction.SOUTH);
        var items = world.getCapability(Capabilities.ItemHandler.BLOCK, pos.north(2), Direction.NORTH);
        test.assertTrue(r.cooling.active && fluid != null && items != null, "Ports on a complete vessel");
        var coolant = new FluidStack(COOLANT.source.get(), 10001);
        test.assertTrue(fluid.fill(coolant, SIMULATE) == 10000 && r.cooling.input.isEmpty(), "Simulated cold fill");
        test.assertTrue(fluid.fill(coolant, EXECUTE) == 10000 && fluid.drain(1000, EXECUTE).isEmpty(), "No drain from inlet");
        var hotCell = part("heat_storage");
        ReactorPart.wear(hotCell, 1);
        test.assertTrue(!items.insertItem(0, hotCell, false).isEmpty(), "Reject preheated storage");
        items.insertItem(0, part("uranium_fuel_rod"), false);
        items.insertItem(1, part("heat_vent"), false);
        world.setBlockAndUpdate(pos.above(3), Blocks.REDSTONE_BLOCK.defaultBlockState());
        cycle(r);
        test.assertTrue(r.cooling.hu == 160 && r.cooling.input.getFluidAmount() == 9992
                && r.cooling.output.getFluidAmount() == 8 && r.owner.heat == 0, "4 heat to 160 HU");
        var grid = new EuGrid(world);
        grid.add(pos);
        grid.add(pos.east());
        grid.transfer();
        test.assertTrue(r.owner.offer() == 0 && ((MachineEntity)world.getBlockEntity(pos.east())).offer() == 0, "No simultaneous EU");
        world.removeBlock(pos.offset(-2,2,-2), false);
        cycle(r);
        test.assertTrue(!r.cooling.active && r.output == 0 && fluid.drain(8, EXECUTE).isEmpty()
                && world.getCapability(Capabilities.FluidHandler.BLOCK, pos.south(2), Direction.SOUTH) == null,
                "Missing corner disconnects redstone and fluid ports");
        test.assertTrue(r.owner.canPlaceItem(0, hotCell), "Electrical mode accepts hot storage");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void vesselConflict(GameTestHelper test) {
        var pos = center(test);
        var left = build(test, pos.west(2));
        var right = build(test, pos.east(2));
        cycle(left);
        test.assertTrue(!left.cooling.active && !right.cooling.active, "Conflicting shells");
        test.getLevel().removeBlock(pos.east(2).above(), false);
        cycle(left);
        cycle(right);
        test.assertTrue(left.cooling.active && !right.cooling.active, "Only fully expanded cores conflict");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void vesselConversion(GameTestHelper test) {
        var r = build(test, center(test));
        var c = r.cooling;
        test.assertTrue(c.fill(new FluidStack(HOT_COOLANT.source.get(), 10), EXECUTE) == 0, "Reject hot coolant");
        c.fill(new FluidStack(Fluids.WATER, 1000), EXECUTE);
        c.convert(4);
        test.assertTrue(c.input.getFluidAmount() == 840 && c.drain(160, EXECUTE).is(HOT_WATER.source.get()), "Water at 1 HU/mB");
        c.input.setFluid(new FluidStack(COOLANT.source.get(), 3));
        c.convert(4);
        test.assertTrue(c.hu == 60 && r.owner.heat == 2, "100 unused HU return two heat");
        c.output.setFluid(new FluidStack(HOT_COOLANT.source.get(), 9999));
        c.fill(new FluidStack(COOLANT.source.get(), 10), EXECUTE);
        c.convert(4);
        test.assertTrue(c.hu == 20 && r.owner.heat == 5 && c.input.getFluidAmount() == 9, "One mB free");
        c.convert(4);
        test.assertTrue(c.hu == 0 && r.owner.heat == 9 && c.input.getFluidAmount() == 9, "Full outlet");
        var registry = test.getLevel().registryAccess();
        var saved = r.owner.saveWithoutMetadata(registry);
        c.output.setFluid(FluidStack.EMPTY);
        r.owner.loadWithComponents(saved, registry);
        test.assertTrue(c.output.getFluidAmount() == 10000 && c.input.getFluidAmount() == 9, "Keep both tanks");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void vesselMOX(GameTestHelper test) {
        var r = build(test, center(test));
        r.owner.setItem(0, part("mox_fuel_rod"));
        r.owner.heat = 5000;
        r.cycle(9, true);
        test.assertTrue(r.owner.heat == 5004, "MOX does not double at exactly 50 percent");
        r.cycle(9, true);
        test.assertTrue(r.owner.heat == 5012, "Hot MOX doubles its heat");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void vesselCirculation(GameTestHelper test) {
        var pos = center(test);
        var r = build(test, pos);
        var c = r.cooling;
        var port = (MachineEntity) test.getLevel().getBlockEntity(pos.south(2));
        var exchanger = machine(test, pos.south(3), LIQUID_HEAT_EXCHANGER);
        for (int i = 7; i < 17; i++) exchanger.setItem(i, part("heat_conductor"));
        c.fill(new FluidStack(COOLANT.source.get(), 8), EXECUTE);
        c.convert(4);
        port.setItem(0, new ItemStack(FLUID_EJECTOR.get()));
        TransferUpgrade.tickSlots(port, 0, 1);
        test.assertTrue(c.output.isEmpty() && exchanger.logistics.processor.input.getFluidAmount() == 8, "Eject through port");
        exchanger.logistics.cycle.tick();
        port.setItem(0, new ItemStack(FLUID_PULLING.get()));
        TransferUpgrade.tickSlots(port, 0, 1);
        test.assertTrue(c.input.getFluidAmount() == 5 && exchanger.heat == 100
                && exchanger.logistics.processor.input.getFluidAmount() == 3, "Cooled fluid returns via pulling upgrade");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void vesselLongLoop(GameTestHelper test) {
        var pos = center(test);
        var r = build(test, pos);
        var world = test.getLevel();
        var fluid = world.getCapability(Capabilities.FluidHandler.BLOCK, pos.south(2), Direction.SOUTH);
        var exchanger = machine(test, pos.south(3), LIQUID_HEAT_EXCHANGER);
        var port = HeatPortBlock.port(exchanger.getBlockState());
        var tanks = exchanger.logistics.processor;
        for (int i = 7; i < 17; i++) exchanger.setItem(i, part("heat_conductor"));
        r.owner.setItem(0, part("uranium_fuel_rod"));
        r.owner.setItem(1, part("heat_vent"));
        world.setBlockAndUpdate(pos.above(3), Blocks.REDSTONE_BLOCK.defaultBlockState());
        fluid.fill(new FluidStack(COOLANT.source.get(), 8), EXECUTE);
        int delivered = 0;
        for (int i = 0; i < 1000; i++) {
            cycle(r);
            TransferUpgrade.transferFluid(fluid, tanks, 50);
            for (int j = 0; j < 2; j++) {
                exchanger.logistics.cycle.tick();
                delivered += exchanger.drawHeat(port, 100, false);
                TransferUpgrade.transferFluid(tanks, fluid, 50);
            }
            test.assertTrue(r.cooling.input.getFluidAmount() == 8 && r.cooling.output.isEmpty()
                    && tanks.input.isEmpty() && tanks.output.isEmpty(), "Coolant balance on cycle " + i);
        }
        test.assertTrue(delivered == 160000 && r.owner.heat == 0 && ReactorPart.wear(r.owner.getItem(0)) == 1000,
                "Heat delivered over 1000 cycles");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void vesselCells(GameTestHelper test) {
        var r = build(test, center(test));
        var stack = part("filled_cell");
        stack.set(IC2Port.FLUID.get(), SimpleFluidContent.copyOf(new FluidStack(COOLANT.source.get(), 1000)));
        r.owner.setItem(54, stack);
        r.owner.setItem(55, part("fluid_cell"));
        r.owner.setItem(56, part("rubber"));
        r.cooling.convert(0);
        test.assertTrue(r.cooling.input.isEmpty() && !r.owner.getItem(54).isEmpty(), "Blocked container return");
        r.owner.setItem(56, ItemStack.EMPTY);
        r.cooling.convert(500);
        test.assertTrue(r.owner.getItem(56).is(Materials.CELL.get()) && r.cooling.output.getFluidAmount() == 1000,
                "Container processing precedes conversion");
        r.cooling.convert(0);
        test.assertTrue(FluidUtil.getFluidContained(r.owner.getItem(57)).orElseThrow().is(HOT_COOLANT.source.get())
                && r.cooling.output.isEmpty(), "Fill cell from outlet");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void radiationAndSuit(GameTestHelper test) {
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        var world = test.getLevel();
        var stack = part("nuclear_uranium_238");
        stack.getItem().inventoryTick(stack, world, player, 0, false);
        var effect = player.getEffect(Radiation.EFFECT);
        test.assertTrue(effect != null && effect.getDuration() == 200 && effect.getAmplifier() == 90 && effect.getCures().isEmpty(),
                "U-238 effect and no milk cure");
        player.removeEffect(Radiation.EFFECT);
        var rod = part("mox_fuel_rod");
        rod.getItem().inventoryTick(rod, world, player, 0, false);
        test.assertTrue(player.getEffect(Radiation.EFFECT).getAmplifier() == 100, "MOX rod dose");
        player.setItemInHand(InteractionHand.MAIN_HAND, part("iodine_tablet").copyWithCount(3));
        player.getMainHandItem().use(world, player, InteractionHand.MAIN_HAND);
        effect = player.getEffect(Radiation.EFFECT);
        test.assertTrue(effect.getDuration() == 140 && effect.getAmplifier() == 0, "IC2 tablet re-applies remaining whole seconds");
        for (String id : List.of("hazmat_helmet", "hazmat_chestplate", "hazmat_leggings", "rubber_boots")) {
            var armor = part(id);
            player.setItemSlot(((Hazmat)armor.getItem()).getEquipmentSlot(), armor);
        }
        float health = player.getHealth();
        Radiation.EFFECT.get().applyEffectTick(player, 100);
        test.assertTrue(player.getHealth() == health && Hazmat.complete(player), "Existing radiation absorbed");
        player.removeEffect(Radiation.EFFECT);
        Radiation.expose(player, 300, 100);
        test.assertTrue(!player.hasEffect(Radiation.EFFECT), "Complete suit prevents exposure");
        player.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
        Radiation.expose(player, 300, 100);
        Radiation.EFFECT.get().applyEffectTick(player, 100);
        test.assertTrue(player.hasEffect(Radiation.EFFECT) && player.getHealth() == health - 1.5f, "Missing boots");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void hazmatAir(GameTestHelper test) {
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        player.setItemSlot(EquipmentSlot.HEAD, part("hazmat_helmet"));
        player.setAirSupply(100);
        player.getInventory().setItem(0, new ItemStack(Materials.AIR_CELL.get(), 2));
        Hazmat.refill(player);
        test.assertTrue(player.getAirSupply() == 250 && player.getInventory().getItem(0).getCount() == 1
                && player.getInventory().getItem(1).is(Materials.CELL.get()), "Drain one container per inventory slot");
        player.setAirSupply(100);
        player.getInventory().setItem(1, new ItemStack(Materials.AIR_CELL.get()));
        Hazmat.refill(player);
        test.assertTrue(player.getAirSupply() == 299 && player.getInventory().getItem(0).is(Materials.CELL.get())
                && FluidUtil.getFluidContained(player.getInventory().getItem(1)).orElseThrow().getAmount() == 667,
                "Two slots supply 1333 mB, rounded down to 199 air");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void hazmatProtection(GameTestHelper test) {
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        for (String id : List.of("hazmat_helmet", "hazmat_chestplate", "hazmat_leggings", "rubber_boots")) {
            var armor = part(id);
            test.assertTrue(armor.getMaxDamage() == 64, "Hazmat durability");
            player.setItemSlot(((Hazmat)armor.getItem()).getEquipmentSlot(), armor);
        }
        float health = player.getHealth();
        player.hurt(EnergyNetSettings.electricity(test.getLevel()), 6);
        player.hurt(player.damageSources().lava(), 4);
        test.assertTrue(player.getHealth() == health && player.hasEffect(net.minecraft.world.effect.MobEffects.FIRE_RESISTANCE),
                "Full suit absorbs electric and lava damage");
        player.causeFallDamage(9, 1, player.damageSources().fall());
        test.assertTrue(player.getHealth() == health && player.getItemBySlot(EquipmentSlot.FEET).getDamageValue() == 3,
                "Rubber boots cushion a nine-block fall");
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void suitWear(GameTestHelper test) {
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        var jacket = part("hazmat_chestplate");
        player.setItemSlot(EquipmentSlot.CHEST, jacket);
        float before = player.getHealth();
        player.hurt(player.damageSources().mobAttack(player), 10);
        test.assertTrue(Math.abs(before - player.getHealth() - 9.5f) < .001 && jacket.getDamageValue() == 2,
                "Expected 9.5 damage and 2 wear, got " + (before - player.getHealth()) + " and " + jacket.getDamageValue());
        test.succeed();
    }

    @GameTest(template = "grove")
    public static void vesselCrafting(GameTestHelper test) {
        var water = part("filled_cell");
        water.set(IC2Port.FLUID.get(), SimpleFluidContent.copyOf(new FluidStack(Fluids.WATER, 1000)));
        var input = net.minecraft.world.item.crafting.CraftingInput.of(2, 1, List.of(water, part("tin_dust")));
        var world = test.getLevel();
        var hydration = world.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING,
                input, world).orElseThrow().value();
        test.assertTrue(hydration.assemble(input, world.registryAccess()).is(Canning.item("tin_hydrated_dust"))
                && hydration.getRemainingItems(input).get(0).is(Materials.CELL.get()), "Tin hydration returns the cell");
        recipe(test, "AB ", "iodine_tablet", 1, "iodine", "tin_plate");
        recipe(test, "AAAABAAAA", "reactor_fluid_port", 1, "reactor_vessel", "fluid_cell");
        recipe(test, "AAAABAAAA", "reactor_redstone_port", 1, "reactor_vessel", "minecraft:redstone");
        recipe(test, "AAAABAAAA", "reactor_access_hatch", 1, "reactor_vessel", "minecraft:oak_trapdoor");
        recipe(test, " A BCBBDB", "hazmat_helmet", 1, "minecraft:orange_dye", "rubber", "minecraft:glass", "minecraft:iron_bars");
        recipe(test, "A AA AABA", "rubber_boots", 1, "rubber", "minecraft:white_wool");
        test.succeed();
    }
}
