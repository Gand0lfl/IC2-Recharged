package dev.ic2recharged;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.*;

final class Materials {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(IC2Port.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(IC2Port.MOD_ID);
    private static final DeferredRegister<Feature<?>> FEATURES = DeferredRegister.create(Registries.FEATURE, IC2Port.MOD_ID);
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, IC2Port.MOD_ID);
    static final DeferredItem<Item> NEW_WRENCH = ITEMS.registerSimpleItem("wrench_new", new Item.Properties().durability(120));
    static final DeferredHolder<SoundEvent, SoundEvent> WRENCH_SOUND = SOUNDS.register("tools.wrench",
            id -> SoundEvent.createVariableRangeEvent(id));
    static final DeferredHolder<SoundEvent, SoundEvent> CROWBAR_SOUND = SOUNDS.register("tools.crowbar",
            id -> SoundEvent.createVariableRangeEvent(id));
    static final DeferredHolder<SoundEvent, SoundEvent> EAT = SOUNDS.register("tools.eat",
            id -> SoundEvent.createVariableRangeEvent(id));
    static final DeferredHolder<SoundEvent, SoundEvent> TAP_SOUND = SOUNDS.register("tools.treetap",
            id -> SoundEvent.createVariableRangeEvent(id));
    static final Map<String, DeferredBlock<Block>> ROCKS = new LinkedHashMap<>();
    static final DeferredBlock<Block> REFRACTORY = BLOCKS.registerSimpleBlock("refractory_bricks",
            Properties.ofFullCopy(Blocks.BRICKS).strength(2, 10).requiresCorrectToolForDrops());
    static final DeferredBlock<RubberTree.Log> LOG = BLOCKS.register("rubber_wood", RubberTree.Log::new);
    static final DeferredBlock<LeavesBlock> LEAVES = BLOCKS.register("rubber_leaves",
            () -> new LeavesBlock(Properties.ofFullCopy(Blocks.OAK_LEAVES)));
    static final DeferredBlock<RubberTree.Sapling> SAPLING = BLOCKS.register("rubber_sapling", RubberTree.Sapling::new);
    static final DeferredItem<Item> COIL = ITEMS.registerSimpleItem("coil");
    static final DeferredItem<Item> FERTILIZER = ITEMS.registerSimpleItem("fertilizer");
    static final DeferredItem<Item> MINING_PIPE = ITEMS.registerSimpleItem("mining_pipe");
    static final DeferredItem<Item> CELL = ITEMS.register("fluid_cell", FluidCell::new);
    static final DeferredItem<Item> FILLED_CELL = ITEMS.register("filled_cell", () -> new FluidCell() {
        @Override public net.minecraft.network.chat.Component getName(ItemStack stack) {
            var content = stack.getOrDefault(IC2Port.FLUID.get(), net.neoforged.neoforge.fluids.SimpleFluidContent.EMPTY);
            return super.getName(stack).copy().append(" (").append(content.copy().getHoverName())
                    .append(", " + content.getAmount() + " mB)");
        }
    });
    static final DeferredItem<Item> AIR_CELL = ITEMS.register("air_cell", FluidCell::new);
    static final DeferredItem<Item> RESIN = ITEMS.registerSimpleItem("resin");

    static void block(String name, float hardness, float resistance, boolean metal) {
        var block = BLOCKS.registerSimpleBlock(name, Properties.ofFullCopy(metal ? Blocks.IRON_BLOCK : Blocks.STONE)
                .strength(hardness, resistance).requiresCorrectToolForDrops());
        ROCKS.put(name, block);
        ITEMS.registerSimpleBlockItem(block);
    }

    static void register(IEventBus bus) {
        MaterialList.blocks();
        ITEMS.registerSimpleItem("wrench", new Item.Properties().durability(120));
        ITEMS.register("tool_box", () -> new Item(new Item.Properties().stacksTo(1)));
        var fence = BLOCKS.register("iron_fence", () -> new FenceBlock(Properties.ofFullCopy(Blocks.IRON_BARS).strength(5, 10)) {
            @Override public boolean connectsTo(BlockState state, boolean solid, Direction side) {
                return state.getBlock() instanceof FenceBlock;
            }
        });
        ITEMS.registerSimpleBlockItem(fence);
        ITEMS.registerSimpleBlockItem(REFRACTORY);
        ITEMS.registerSimpleBlockItem(LOG);
        ITEMS.registerSimpleBlockItem(LEAVES);
        ITEMS.registerSimpleBlockItem(SAPLING);
        for (String id : MaterialList.ITEMS) {
            if (id.endsWith("_block_cutting_blade")) ITEMS.register(id, () -> new CuttingBlade(id));
            else ITEMS.registerSimpleItem(id);
        }
        ITEMS.register("filled_tin_can", TinCan::new);
        ITEMS.registerSimpleItem("uranium_fuel_rod", new Item.Properties().stacksTo(1));
        ITEMS.registerSimpleItem("mox_fuel_rod", new Item.Properties().stacksTo(1));
        for (String id : new String[]{"coffee_beans", "coffee_powder", "weed", "grin_powder",
                "bobs_yer_uncle_ranks_berry"})
            ITEMS.registerSimpleItem(id);
        ITEMS.register("coke", () -> new Item(new Item.Properties()) {
            @Override public int getBurnTime(ItemStack stack, RecipeType<?> type) { return 3200; }
        });
        ITEMS.register("treetap", RubberTree.Tap::new);
        ITEMS.register("forge_hammer", () -> new FormingTool(80));
        ITEMS.register("cutter", () -> new FormingTool(60));
        FEATURES.register("ores", () -> new IndustrialFeature(false));
        FEATURES.register("rubber_trees", () -> new IndustrialFeature(true));
        BLOCKS.register(bus);
        for (Rotor rotor : Rotor.values())
            ITEMS.registerSimpleItem("rotor_" + rotor.id(), new Item.Properties().durability(rotor.life));
        ITEMS.registerSimpleItem("reactor_chamber");
        ITEMS.registerSimpleItem("heat_vent", new Item.Properties().stacksTo(1));
        ITEMS.register(bus);
        FEATURES.register(bus);
        SOUNDS.register(bus);
    }

    static void populate(CreativeModeTab.Output out) {
        ITEMS.getEntries().forEach(item -> { if (item != FILLED_CELL) out.accept(item.get()); });
        var fluids = net.minecraft.core.registries.BuiltInRegistries.FLUID;
        fluids.stream().filter(f -> !f.defaultFluidState().isEmpty() && f.defaultFluidState().isSource()
                && f != IndustrialFluids.AIR.get()).sorted(java.util.Comparator.comparing(f -> fluids.getKey(f).toString()))
                .forEach(f -> {
                    var stack = new ItemStack(FILLED_CELL.get());
                    stack.set(IC2Port.FLUID.get(), net.neoforged.neoforge.fluids.SimpleFluidContent.copyOf(
                            new net.neoforged.neoforge.fluids.FluidStack(f, 1000)));
                    out.accept(stack);
                });
    }

    private static final class FormingTool extends Item {
        FormingTool(int uses) { super(new Item.Properties().durability(uses)); }
        @Override public boolean hasCraftingRemainingItem(ItemStack stack) { return true; }
        @Override public ItemStack getCraftingRemainingItem(ItemStack stack) {
            var next = stack.copyWithCount(1);
            next.setDamageValue(stack.getDamageValue() + 1);
            return next.getDamageValue() >= next.getMaxDamage() ? ItemStack.EMPTY : next;
        }
    }
}
