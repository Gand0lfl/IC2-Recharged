package dev.ic2recharged;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

// Variants sharing one Item in 1.12 now have distinct registry IDs.
final class FilterFamilies {
    private static final Map<ResourceLocation, String> FAMILIES = new HashMap<>();

    private static void group(String namespace, String... ids) {
        for (String id : ids) FAMILIES.put(ResourceLocation.fromNamespaceAndPath(namespace, id), ids[0]);
    }

    static {
        group(IC2Port.MOD_ID, "bronze_casing", "copper_casing", "gold_casing", "iron_casing", "lead_casing",
                "steel_casing", "tin_casing");
        group(IC2Port.MOD_ID, "bronze_plate", "copper_plate", "gold_plate", "iron_plate", "lapis_plate", "lead_plate",
                "obsidian_plate", "steel_plate", "tin_plate", "dense_bronze_plate", "dense_copper_plate",
                "dense_gold_plate", "dense_iron_plate", "dense_lapis_plate", "dense_lead_plate",
                "dense_obsidian_plate", "dense_steel_plate", "dense_tin_plate");
        group(IC2Port.MOD_ID, "bronze_dust", "clay_dust", "coal_dust", "coal_fuel_dust", "copper_dust",
                "diamond_dust", "energium_dust", "gold_dust", "iron_dust", "lapis_dust", "lead_dust", "lithium_dust",
                "obsidian_dust", "silicon_dioxide_dust", "silver_dust", "stone_dust", "sulfur_dust", "tin_dust",
                "small_bronze_dust", "small_copper_dust", "small_gold_dust", "small_iron_dust", "small_lapis_dust",
                "small_lead_dust", "small_lithium_dust", "small_obsidian_dust", "small_silver_dust",
                "small_sulfur_dust", "small_tin_dust", "tin_hydrated_dust", "netherrack_dust", "ender_pearl_dust",
                "ender_eye_dust", "milk_dust", "emerald_dust", "small_emerald_dust", "small_diamond_dust");
        group(IC2Port.MOD_ID, "crushed_copper", "crushed_gold", "crushed_iron", "crushed_lead", "crushed_silver",
                "crushed_tin", "crushed_uranium");
        group(IC2Port.MOD_ID, "purified_copper", "purified_gold", "purified_iron", "purified_lead", "purified_silver",
                "purified_tin", "purified_uranium");
        group(IC2Port.MOD_ID, "nuclear_uranium", "nuclear_uranium_235", "nuclear_uranium_238", "nuclear_plutonium",
                "nuclear_mox", "nuclear_small_uranium_235", "nuclear_small_uranium_238", "nuclear_small_plutonium",
                "nuclear_uranium_pellet", "nuclear_mox_pellet", "nuclear_rtg_pellet", "nuclear_depleted_uranium",
                "nuclear_depleted_dual_uranium", "nuclear_depleted_quad_uranium", "nuclear_depleted_mox",
                "nuclear_depleted_dual_mox", "nuclear_depleted_quad_mox");
        group(IC2Port.MOD_ID, "mixed_metal_ingot", "bronze_ingot", "lead_ingot", "silver_ingot", "steel_ingot",
                "tin_ingot");
        group(IC2Port.MOD_ID, "ashes", "iridium_ore", "iridium_shard", "matter", "slag", "iodine", "water_sheet",
                "lava_sheet", "resin");
        group(IC2Port.MOD_ID, "rubber", "circuit", "advanced_circuit", "alloy", "iridium", "electric_motor",
                "heat_conductor", "copper_boiler", "fuel_rod", "tin_can", "small_power_unit", "power_unit",
                "carbon_fibre", "carbon_mesh", "carbon_plate", "coal_ball", "coal_block", "coal_chunk",
                "industrial_diamond", "plant_ball", "bio_chaff", "scrap", "scrap_box", "cf_powder",
                "raw_crystal_memory", "iron_shaft", "steel_shaft", "wood_rotor_blade", "iron_rotor_blade",
                "steel_rotor_blade", "carbon_rotor_blade", "steam_turbine_blade", "steam_turbine",
                "jetpack_attachment_plate", "coin", "bronze_rotor_blade", "bronze_shaft", "coil");
        group(IC2Port.MOD_ID, "iron_block_cutting_blade", "steel_block_cutting_blade", "diamond_block_cutting_blade");
        group(IC2Port.MOD_ID, "ejector_upgrade", "pulling_upgrade", "advanced_ejector_upgrade",
                "advanced_pulling_upgrade", "fluid_ejector_upgrade", "fluid_pulling_upgrade", "overclocker_upgrade",
                "energy_storage_upgrade", "transformer_upgrade", "redstone_inverter_upgrade");
        group("minecraft", "oak_planks", "spruce_planks", "birch_planks", "jungle_planks", "acacia_planks", "dark_oak_planks");
        group("minecraft", "oak_log", "spruce_log", "birch_log", "jungle_log");
        group("minecraft", "acacia_log", "dark_oak_log");
        group("minecraft", "coal", "charcoal");
        group("minecraft", "ink_sac", "red_dye", "green_dye", "cocoa_beans", "lapis_lazuli", "purple_dye",
                "cyan_dye", "light_gray_dye", "gray_dye", "pink_dye", "lime_dye", "yellow_dye", "light_blue_dye",
                "magenta_dye", "orange_dye", "bone_meal");
        group("minecraft", "oak_sapling", "spruce_sapling", "birch_sapling", "jungle_sapling", "acacia_sapling", "dark_oak_sapling");
        group("minecraft", "oak_leaves", "spruce_leaves", "birch_leaves", "jungle_leaves");
        group("minecraft", "acacia_leaves", "dark_oak_leaves");
        group("minecraft", "stone_bricks", "mossy_stone_bricks", "cracked_stone_bricks", "chiseled_stone_bricks");
        group("minecraft", "sandstone", "chiseled_sandstone", "cut_sandstone");
        group("minecraft", "red_sandstone", "chiseled_red_sandstone", "cut_red_sandstone");
        group("minecraft", "prismarine", "prismarine_bricks", "dark_prismarine");
        group("minecraft", "quartz_block", "chiseled_quartz_block", "quartz_pillar");
        group("minecraft", "sand", "red_sand");
        group("minecraft", "stone", "granite", "polished_granite", "diorite", "polished_diorite", "andesite", "polished_andesite");
        group("minecraft", "dirt", "coarse_dirt", "podzol");
        group("minecraft", "golden_apple", "enchanted_golden_apple");
        group("minecraft", "cod", "salmon", "tropical_fish", "pufferfish");
        group("minecraft", "cooked_cod", "cooked_salmon");
        for (var suffix : new String[]{"wool", "stained_glass", "stained_glass_pane", "terracotta", "carpet",
                "concrete", "concrete_powder", "banner", "bed"}) {
            for (var color : net.minecraft.world.item.DyeColor.values())
                FAMILIES.put(ResourceLocation.withDefaultNamespace(color.getName() + "_" + suffix), suffix);
        }
    }

    static boolean same(ItemStack a, ItemStack b) {
        var family = FAMILIES.get(BuiltInRegistries.ITEM.getKey(a.getItem()));
        return family != null && family.equals(FAMILIES.get(BuiltInRegistries.ITEM.getKey(b.getItem())));
    }
}
