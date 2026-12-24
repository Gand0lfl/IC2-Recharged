package dev.ic2recharged;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.*;

final class Materials {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(IC2Port.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(IC2Port.MOD_ID);
    private static final DeferredRegister<Feature<?>> FEATURES = DeferredRegister.create(Registries.FEATURE, IC2Port.MOD_ID);
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, IC2Port.MOD_ID);
    static final DeferredHolder<SoundEvent, SoundEvent> TAP_SOUND = SOUNDS.register("tools.treetap",
            id -> SoundEvent.createVariableRangeEvent(id));
    static final Map<String, DeferredBlock<Block>> ROCKS = new LinkedHashMap<>();
    static final DeferredBlock<RubberTree.Log> LOG = BLOCKS.register("rubber_wood", RubberTree.Log::new);
    static final DeferredBlock<LeavesBlock> LEAVES = BLOCKS.register("rubber_leaves",
            () -> new LeavesBlock(Properties.ofFullCopy(Blocks.OAK_LEAVES)));
    static final DeferredBlock<RubberTree.Sapling> SAPLING = BLOCKS.register("rubber_sapling", RubberTree.Sapling::new);
    static final DeferredItem<Item> RESIN = ITEMS.registerSimpleItem("resin");

    static void block(String name, float hardness, float resistance, boolean metal) {
        var block = BLOCKS.registerSimpleBlock(name, Properties.ofFullCopy(metal ? Blocks.IRON_BLOCK : Blocks.STONE)
                .strength(hardness, resistance).requiresCorrectToolForDrops());
        ROCKS.put(name, block);
        ITEMS.registerSimpleBlockItem(block);
    }

    static void register(IEventBus bus) {
        MaterialList.blocks();
        ITEMS.registerSimpleBlockItem(LOG);
        ITEMS.registerSimpleBlockItem(LEAVES);
        ITEMS.registerSimpleBlockItem(SAPLING);
        for (String id : MaterialList.ITEMS) ITEMS.registerSimpleItem(id);
        ITEMS.register("coke", () -> new Item(new Item.Properties()) {
            @Override public int getBurnTime(ItemStack stack, RecipeType<?> type) { return 3200; }
        });
        ITEMS.register("treetap", RubberTree.Tap::new);
        ITEMS.register("forge_hammer", () -> new FormingTool(80));
        ITEMS.register("cutter", () -> new FormingTool(60));
        FEATURES.register("ores", () -> new IndustrialFeature(false));
        FEATURES.register("rubber_trees", () -> new IndustrialFeature(true));
        BLOCKS.register(bus);
        ITEMS.register(bus);
        FEATURES.register(bus);
        SOUNDS.register(bus);
        bus.addListener(Materials::populate);
    }

    private static void populate(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.INGREDIENTS)
            ITEMS.getEntries().forEach(item -> event.accept(item.get()));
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
