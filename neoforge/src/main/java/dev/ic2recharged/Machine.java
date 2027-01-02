package dev.ic2recharged;

import java.util.Locale;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.wrapper.SidedInvWrapper;
import net.neoforged.neoforge.registries.*;

enum Machine {
    IRON_FURNACE(160, 0), GENERATOR(0, 10), ELECTRIC_FURNACE(100, 3),
    MACERATOR(300, 2), EXTRACTOR(300, 2), COMPRESSOR(300, 2), METAL_FORMER(200, 10),
    ORE_WASHING_PLANT(500, 16), CENTRIFUGE(500, 48),
    INDUCTION_FURNACE(4000, 15), BLAST_FURNACE(6000, 0), ELECTRIC_HEAT_GENERATOR(1, 100),
    BLOCK_CUTTER(450, 4), SOLID_CANNER(200, 2), CANNER(200, 4),
    INDUSTRIAL_WORKBENCH(0, 0), BATCH_CRAFTER(40, 2, 20000), UU_ASSEMBLY_BENCH(40, 2, 20000),
    ITEM_BUFFER(0, 0), ITEM_BUFFER_2(0, 0), SORTING_MACHINE(1, 1, 15000),
    WEIGHTED_ITEM_DISTRIBUTOR(0, 0), WEIGHTED_FLUID_DISTRIBUTOR(0, 0),
    FLUID_BOTTLER(100, 2), SOLAR_DISTILLER(0, 0), ELECTROLYZER(200, 32, 32000), FERMENTER(0, 0),
    COKE_KILN(0, 0, 0), COKE_KILN_HATCH(0, 0, 0), COKE_KILN_GRATE(0, 0, 0),
    STEAM_REPRESSURIZER(0, 0, 0),
    SOLID_HEAT_GENERATOR(0, 20, 0), FLUID_HEAT_GENERATOR(0, 0, 0), RT_HEAT_GENERATOR(0, 0, 0),
    LIQUID_HEAT_EXCHANGER(0, 0, 0), STIRLING_GENERATOR(0, 0, 0), STIRLING_KINETIC_GENERATOR(0, 0, 0),
    STEAM_GENERATOR(0, 0, 0), STEAM_KINETIC_GENERATOR(0, 0, 0), CONDENSER(1, 1, 100000),
    REACTOR_ACCESS_HATCH(0,0), REACTOR_REDSTONE_PORT(0,0), REACTOR_FLUID_PORT(0,0),
    NUCLEAR_REACTOR(0, 0), REACTOR_CHAMBER(0, 0),
    WATER_GENERATOR(0, 2, 4), WIND_GENERATOR(0, 4, 32), RT_GENERATOR(0, 16, 20000),
    KINETIC_GENERATOR(0, 0, 0), MANUAL_KINETIC_GENERATOR(0, 0, 0), ELECTRIC_KINETIC_GENERATOR(1, 1, 10000),
    WIND_KINETIC_GENERATOR(0, 0, 0), WATER_KINETIC_GENERATOR(0, 0, 0),
    GEO_GENERATOR(0, 20, 2400), SOLAR_GENERATOR(0, 1, 2), SEMIFLUID_GENERATOR(0, 32, 32000),
    PUMP(20, 1), FLUID_REGULATOR(1, 10, 10000), TANK(0, 0),
    BRONZE_TANK(0, 0), IRON_TANK(0, 0), STEEL_TANK(0, 0), IRIDIUM_TANK(0, 0),
    FLUID_DISTRIBUTOR(0, 0), WOODEN_STORAGE_BOX(0, 0), IRON_STORAGE_BOX(0, 0),
    BRONZE_STORAGE_BOX(0, 0), STEEL_STORAGE_BOX(0, 0), IRIDIUM_STORAGE_BOX(0, 0),
    BATBOX(1, 40000, false, false), CESU(2, 300000, false, false),
    MFE(3, 4000000, false, false), MFSU(4, 40000000, false, false),
    LV_TRANSFORMER(1, 128, true, false), MV_TRANSFORMER(2, 512, true, false),
    HV_TRANSFORMER(3, 2048, true, false), EV_TRANSFORMER(4, 8192, true, false),
    CHARGEPAD_BATBOX(1, 40000, false, true), CHARGEPAD_CESU(2, 300000, false, true),
    CHARGEPAD_MFE(3, 4000000, false, true), CHARGEPAD_MFSU(4, 40000000, false, true);

    final String id = name().toLowerCase(Locale.ROOT);
    final int ticks, rate, capacity, gridTier;
    final boolean transformer, pad;
    DeferredBlock<MachineBlock> block;
    DeferredHolder<RecipeType<?>, RecipeType<MachineRecipe>> type;
    DeferredHolder<RecipeSerializer<?>, MachineRecipe.Serializer> serializer;

    Machine(int ticks, int rate) {
        this(ticks, rate, ticks == 0 ? 4000 : ticks * rate);
    }

    Machine(int ticks, int rate, int buffer) {
        gridTier = 0;
        transformer = pad = false;
        this.ticks = ticks;
        this.rate = rate;
        capacity = buffer;
    }

    Machine(int tier, int capacity, boolean transformer, boolean pad) {
        this.gridTier = tier;
        this.capacity = transformer ? voltage(tier) * 8 : capacity;
        this.transformer = transformer;
        this.pad = pad;
        ticks = rate = 0;
    }

    DeferredHolder<MenuType<?>, MenuType<LogisticsMenu>> logisticsMenu;
    boolean weighted() { return this == WEIGHTED_ITEM_DISTRIBUTOR || this == WEIGHTED_FLUID_DISTRIBUTOR; }
    boolean box() { return id.endsWith("_storage_box"); }
    boolean liquidRouter() { return this == FLUID_DISTRIBUTOR || this == WEIGHTED_FLUID_DISTRIBUTOR; }
    boolean portableTank() { return id.endsWith("_tank"); }
    boolean liquidGenerator() { return this == GEO_GENERATOR || this == SEMIFLUID_GENERATOR; }
    boolean turbine() { return this == WIND_KINETIC_GENERATOR || this == WATER_KINETIC_GENERATOR; }
    boolean mill() { return this == WIND_GENERATOR || this == WATER_GENERATOR; }
    boolean heatSource() {
        return this == ELECTRIC_HEAT_GENERATOR || this == SOLID_HEAT_GENERATOR || this == FLUID_HEAT_GENERATOR
                || this == RT_HEAT_GENERATOR || this == LIQUID_HEAT_EXCHANGER;
    }
    boolean kiln() { return this == COKE_KILN || kilnPort(); }
    boolean kilnPort() { return this == COKE_KILN_HATCH || this == COKE_KILN_GRATE; }
    boolean thermal() {
        return heatSource() && this != ELECTRIC_HEAT_GENERATOR || this == STIRLING_GENERATOR
                || this == STIRLING_KINETIC_GENERATOR || this == STEAM_GENERATOR || this == STEAM_KINETIC_GENERATOR
                || this == STEAM_REPRESSURIZER || this == CONDENSER;
    }
    boolean converter() { return this == KINETIC_GENERATOR || this == STIRLING_GENERATOR; }
    boolean shaft() { return converter() || this == STIRLING_KINETIC_GENERATOR || this == STEAM_KINETIC_GENERATOR || this == MANUAL_KINETIC_GENERATOR || this == ELECTRIC_KINETIC_GENERATOR; }
    boolean kinetic() { return shaft() || turbine(); }
    boolean singleSlot(int slot) {
        if (nuclear()) return slot < 54;
        if (thermal()) return this == RT_HEAT_GENERATOR || this == LIQUID_HEAT_EXCHANGER && slot >= 7
                || this == CONDENSER && slot >= 3 && slot <= 6 || this == STEAM_KINETIC_GENERATOR && slot == 0;
        return this == RT_GENERATOR && slot < 6 || this == ELECTRIC_KINETIC_GENERATOR && slot != MachineEntity.POWER; }
    boolean reactorWall() {
        return this == REACTOR_ACCESS_HATCH || this == REACTOR_REDSTONE_PORT || this == REACTOR_FLUID_PORT;
    }
    boolean nuclear() { return this == NUCLEAR_REACTOR || this == REACTOR_CHAMBER; }
    boolean generator() { return nuclear() || mill() || this == RT_GENERATOR || converter() || this == GENERATOR || this == SOLAR_GENERATOR || liquidGenerator(); }
    boolean fluidProcess() { return this == FLUID_BOTTLER || this == ELECTROLYZER || this == SOLAR_DISTILLER || this == FERMENTER; }
    boolean fluidMachine() { return this == PUMP || this == FLUID_REGULATOR; }
    boolean tankDisplay() { return reservoir() || this == COKE_KILN_GRATE; }
    boolean reservoir() { return portableTank() || this == TANK; }
    int volume() {
        return switch (this) {
            case PUMP, FLUID_BOTTLER, ELECTROLYZER, GEO_GENERATOR -> 8000;
            case COKE_KILN_GRATE -> 64000;
            case STEAM_REPRESSURIZER, STEAM_GENERATOR, FLUID_HEAT_GENERATOR -> 10000;
            case LIQUID_HEAT_EXCHANGER, STIRLING_KINETIC_GENERATOR -> 2000;
            case STEAM_KINETIC_GENERATOR -> 21000;
            case CONDENSER -> 100000;
            case SOLAR_DISTILLER, FERMENTER, SEMIFLUID_GENERATOR -> 10000;
            case FLUID_REGULATOR -> 10000;
            case TANK -> 24000;
            case BRONZE_TANK, IRON_TANK -> 32000;
            case STEEL_TANK -> 128000;
            case IRIDIUM_TANK -> 1024000;
            default -> liquidRouter() ? 1000 : 0;
        };
    }
    boolean logistics() { return kiln() || thermal() || mill() || kinetic() || this == RT_GENERATOR || liquidGenerator() || this == SOLAR_GENERATOR || fluidProcess() || reservoir() || fluidMachine() || box() || this == FLUID_DISTRIBUTOR || weighted() || this == ITEM_BUFFER || this == ITEM_BUFFER_2 || this == SORTING_MACHINE; }
    boolean batch() { return this == BATCH_CRAFTER || this == UU_ASSEMBLY_BENCH; }
    boolean multiOutput() { return this == ORE_WASHING_PLANT || this == CENTRIFUGE; }
    boolean canning() { return this == CANNER || this == SOLID_CANNER; }
    boolean auxiliaryInput() { return canning() || this == BLOCK_CUTTER; }
    boolean heatPort() { return this == BLAST_FURNACE || this == ELECTRIC_HEAT_GENERATOR; }
    boolean specialFurnace() { return this == BLAST_FURNACE || this == INDUCTION_FURNACE; }
    int slots() {
        return switch (this) {
            case ORE_WASHING_PLANT, ELECTRIC_HEAT_GENERATOR -> 11;
            case CENTRIFUGE -> 9;
            case NUCLEAR_REACTOR -> 58;
            case REACTOR_FLUID_PORT -> 1;
            case REACTOR_REDSTONE_PORT, REACTOR_ACCESS_HATCH -> 0;
            case REACTOR_CHAMBER -> 0;
            case ITEM_BUFFER -> 50;
            case ITEM_BUFFER_2 -> 13;
            case SORTING_MACHINE -> 15;
            case WEIGHTED_ITEM_DISTRIBUTOR -> 9;
            case WEIGHTED_FLUID_DISTRIBUTOR, FLUID_DISTRIBUTOR -> 2;
            case WIND_KINETIC_GENERATOR, WATER_KINETIC_GENERATOR, WIND_GENERATOR, SOLAR_GENERATOR -> 1;
            case WATER_GENERATOR, SOLID_HEAT_GENERATOR, FLUID_HEAT_GENERATOR, STEAM_KINETIC_GENERATOR -> 2;
            case COKE_KILN, COKE_KILN_HATCH -> 1;
            case COKE_KILN_GRATE, STEAM_REPRESSURIZER, STIRLING_GENERATOR, STEAM_GENERATOR -> 0;
            case RT_HEAT_GENERATOR -> 6;
            case STIRLING_KINETIC_GENERATOR -> 7;
            case LIQUID_HEAT_EXCHANGER -> 17;
            case CONDENSER -> 8;
            case RT_GENERATOR -> 7;
            case ELECTRIC_KINETIC_GENERATOR -> 11;
            case MANUAL_KINETIC_GENERATOR, KINETIC_GENERATOR -> 0;
            case FLUID_BOTTLER -> 8;
            case ELECTROLYZER -> 5;
            case SOLAR_DISTILLER, FERMENTER -> 7;
            case TANK -> 4;
            case BRONZE_TANK, IRON_TANK, STEEL_TANK, IRIDIUM_TANK -> 0;
            case FLUID_REGULATOR -> 3;
            case WOODEN_STORAGE_BOX -> 27;
            case BRONZE_STORAGE_BOX, IRON_STORAGE_BOX -> 45;
            case STEEL_STORAGE_BOX -> 63;
            case IRIDIUM_STORAGE_BOX -> 126;
            case INDUSTRIAL_WORKBENCH -> 31;
            case BATCH_CRAFTER, UU_ASSEMBLY_BENCH -> 24;
            case BLAST_FURNACE -> 7;
            case BLOCK_CUTTER, CANNER, SOLID_CANNER -> 8;
            default -> electric() ? 7 : 3;
        };
    }
    boolean storage() { return gridDevice() && !transformer; }
    int modes() { return this == FLUID_DISTRIBUTOR || this == FLUID_REGULATOR ? 2 : this == CANNER ? 4 : this == METAL_FORMER ? 3 : pad ? 2 : storage() ? 7 : 1; }
    String modeKey(int mode) {
        if (this == CANNER) return "gui.ic2recharged.canner." + mode;
        return "gui.ic2recharged." + (this == METAL_FORMER ? "forming" : pad ? "pad" : "storage") + "." + mode;
    }
    int screenHeight() { return batch() ? 206 : this == INDUSTRIAL_WORKBENCH ? 228 : this == CANNER ? 184 : pad ? 161 : storage() ? 196 : 166; }

    boolean gridDevice() { return gridTier > 0; }
    boolean twoSlots() { return this == GENERATOR || gridDevice(); }
    boolean ports(BlockState state, Direction side) {
        if (shaft() && side == HeatPortBlock.port(state)) return false;
        return !reactorWall() && (!logistics() || electric() || generator()) && this != INDUSTRIAL_WORKBENCH && this != IRON_FURNACE && this != BLAST_FURNACE && !(pad && side == Direction.UP);
    }

    static int voltage(int tier) { return 8 << (2 * Math.clamp(tier, 0, 13)); }

    boolean electric() { return ticks > 0 && rate > 0; }

    private static final String MOD = IC2Port.MOD_ID;
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MOD);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MOD);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MOD);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, MOD);
    private static final DeferredRegister<RecipeType<?>> TYPES = DeferredRegister.create(Registries.RECIPE_TYPE, MOD);
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, MOD);
    static final DeferredHolder<RecipeSerializer<?>, HydrationRecipe.Serializer> HYDRATION =
            SERIALIZERS.register("crafting_hydration", HydrationRecipe.Serializer::new);
    static final DeferredHolder<RecipeSerializer<?>, GearRecipe.Serializer> GEAR_RECIPE =
            SERIALIZERS.register("crafting_gear", GearRecipe.Serializer::new);
    static final DeferredHolder<RecipeSerializer<?>, ReactorRecipe.Serializer> REACTOR_RECIPE =
            SERIALIZERS.register("crafting_reactor", ReactorRecipe.Serializer::new);
    static final DeferredHolder<RecipeSerializer<?>, SimpleCraftingRecipeSerializer<CondensatorRecipe>> RECHARGE =
            SERIALIZERS.register("crafting_condensator", () -> new SimpleCraftingRecipeSerializer<>(CondensatorRecipe::new));
    static final DeferredHolder<RecipeSerializer<?>, RefractoryRecipe.Serializer> REFRACTORY_RECIPE =
            SERIALIZERS.register("crafting_refractory", RefractoryRecipe.Serializer::new);
    static final DeferredHolder<RecipeSerializer<?>, ConsumingRecipe.Serializer> CONSUMING =
            SERIALIZERS.register("crafting_consuming", ConsumingRecipe.Serializer::new);
    static final DeferredHolder<RecipeType<?>, RecipeType<AssemblyRecipe>> ASSEMBLY =
            TYPES.register("uu_assembly_bench", key -> RecipeType.simple(key));
    static final DeferredHolder<RecipeSerializer<?>, AssemblyRecipe.Serializer> ASSEMBLY_SERIALIZER =
            SERIALIZERS.register("uu_assembly_bench", AssemblyRecipe.Serializer::new);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MOD);
    static final DeferredHolder<MenuType<?>, MenuType<ReactorMenu>> REACTOR_MENU =
            MENUS.register("nuclear_reactor", () -> new MenuType<>(ReactorMenu::new, FeatureFlags.DEFAULT_FLAGS));
    static final DeferredHolder<MenuType<?>, MenuType<ReactorMenu>> PORT_MENU =
            MENUS.register("reactor_fluid_port", () -> new MenuType<>((id, player) ->
                    new ReactorMenu(id, player, new net.minecraft.world.SimpleContainer(1)), FeatureFlags.DEFAULT_FLAGS));
    DeferredHolder<MenuType<?>, MenuType<MachineMenu>> menu;
    static final DeferredItem<Item> INVERTER = ITEMS.registerSimpleItem("redstone_inverter_upgrade");
    static final DeferredHolder<MenuType<?>, MenuType<FilterMenu>> FILTER_MENU = MENUS.register("advanced_upgrade",
            () -> new MenuType<>(FilterMenu::new, FeatureFlags.DEFAULT_FLAGS));
    static final DeferredItem<TransferUpgrade> ADVANCED_EJECTOR = ITEMS.register("advanced_ejector_upgrade", () -> new TransferUpgrade(false, true, false));
    static final DeferredItem<TransferUpgrade> ADVANCED_PULLING = ITEMS.register("advanced_pulling_upgrade", () -> new TransferUpgrade(true, true, false));
    static final DeferredItem<TransferUpgrade> FLUID_EJECTOR = ITEMS.register("fluid_ejector_upgrade", () -> new TransferUpgrade(false, false, true));
    static final DeferredItem<TransferUpgrade> FLUID_PULLING = ITEMS.register("fluid_pulling_upgrade", () -> new TransferUpgrade(true, false, true));
    static final DeferredItem<TransferUpgrade> EJECTOR = ITEMS.register("ejector_upgrade", () -> new TransferUpgrade(false));
    static final DeferredItem<TransferUpgrade> PULLING = ITEMS.register("pulling_upgrade", () -> new TransferUpgrade(true));
    static final DeferredItem<Item> SPEED = ITEMS.registerSimpleItem("overclocker_upgrade");
    static final DeferredItem<Item> STORAGE = ITEMS.registerSimpleItem("energy_storage_upgrade");
    static final DeferredItem<Item> TRANSFORMER = ITEMS.registerSimpleItem("transformer_upgrade");
    static final DeferredItem<Item> SINGLE = ITEMS.registerSimpleItem("single_use_battery");
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MachineEntity>> ENTITY =
            ENTITIES.register("machine", () -> BlockEntityType.Builder.of(MachineEntity::new,
                    BLOCKS.getEntries().stream().map(h -> h.get()).toArray(Block[]::new)).build(null));

    private static final java.util.List<DeferredHolder<RecipeType<?>, RecipeType<MachineRecipe>>> FORMING = new java.util.ArrayList<>();

    RecipeType<MachineRecipe> recipes(int mode) {
        return this == METAL_FORMER ? FORMING.get(mode).get() : type.get();
    }

    static void register(IEventBus bus) {
        for (var machine : values()) {
            if (machine.logistics()) machine.logisticsMenu = MENUS.register(machine.id, () -> new MenuType<>(
                    (id, player) -> new LogisticsMenu(id, player, machine, null), FeatureFlags.DEFAULT_FLAGS));
            else if (!machine.nuclear() && !machine.reactorWall()) machine.menu = MENUS.register(machine.id, () -> new MenuType<>(
                    (id, player) -> new MachineMenu(id, player, machine), FeatureFlags.DEFAULT_FLAGS));
            machine.block = BLOCKS.register(machine.id, () -> machine.kilnPort() || machine.heatSource() || machine.shaft() || machine.heatPort() || machine.weighted() || machine == FERMENTER || machine.fluidMachine() || machine == FLUID_DISTRIBUTOR ? new HeatPortBlock(machine) : new MachineBlock(machine));
            if (machine.box()) ITEMS.register(machine.id, () -> new StorageBoxItem(machine));
            else if (machine.portableTank()) ITEMS.register(machine.id, () -> new TankItem(machine));
            else if (machine == COKE_KILN) ITEMS.register(machine.id, () -> new net.minecraft.world.item.BlockItem(
                    machine.block.get(), new Item.Properties()) {
                @Override public void appendHoverText(ItemStack stack, TooltipContext context,
                        java.util.List<net.minecraft.network.chat.Component> lines, net.minecraft.world.item.TooltipFlag flag) {
                    for (int i = 0; i < 3; i++)
                        lines.add(net.minecraft.network.chat.Component.translatable("ic2recharged.kiln.layer" + i));
                }
            });
            else ITEMS.registerSimpleBlockItem(machine.block);
            if (machine == METAL_FORMER) {
                for (String operation : new String[]{"extruding", "rolling", "cutting"}) {
                    String name = machine.id + "_" + operation;
                    int mode = FORMING.size();
                    FORMING.add(TYPES.register(name, key -> RecipeType.simple(key)));
                    SERIALIZERS.register(name, () -> new MachineRecipe.Serializer(machine, mode));
                }
                machine.type = FORMING.getFirst();
            } else if (machine == BLAST_FURNACE || machine.electric() && !machine.logistics() && !machine.batch() && !machine.canning() && machine != ELECTRIC_FURNACE
                    && machine != INDUCTION_FURNACE && machine != ELECTRIC_HEAT_GENERATOR) {
                machine.type = TYPES.register(machine.id, key -> RecipeType.simple(key));
                machine.serializer = SERIALIZERS.register(machine.id, () -> new MachineRecipe.Serializer(machine));
            }
        }
        TABS.register("industrial", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.ic2recharged"))
                .icon(() -> new ItemStack(GENERATOR.block.get()))
                .displayItems((params, out) -> {
                    for (var machine : values()) out.accept(machine.block.get());
                    for (var entry : IC2Port.BATTERIES) {
                        out.accept(entry.get());
                        out.accept(entry.get().full());
                    }
                    out.accept(INVERTER.get());
                    Equipment.populate(out);
                    out.accept(SINGLE.get());
                    out.accept(SPEED.get());
                    out.accept(EJECTOR.get());
                    out.accept(PULLING.get());
                    out.accept(ADVANCED_EJECTOR.get());
                    out.accept(ADVANCED_PULLING.get());
                    out.accept(FLUID_EJECTOR.get());
                    out.accept(FLUID_PULLING.get());
                    out.accept(STORAGE.get());
                    out.accept(TRANSFORMER.get());
                    CableBlock.populate(out);
                    FluidPipe.populate(out);
                    Materials.populate(out);
                }).build());
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
        TYPES.register(bus);
        SERIALIZERS.register(bus);
        TABS.register(bus);
        bus.addListener(Machine::handlers);
    }

    private static void handlers(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(IHeatSource.CAPABILITY, ENTITY.get(),
                (be, context) -> be.machine.heatSource() ? be : null);
        event.registerBlockEntity(IKineticSource.CAPABILITY, ENTITY.get(),
                (be, context) -> be.machine.converter() ? null : be.kinetics);
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, ENTITY.get(), (be, side) ->
                be.machine.nuclear() || be.machine == REACTOR_FLUID_PORT ? ReactorCooling.handler(be)
                : be.logistics != null ? be.logistics.fluidPort(side) : be.canner == null ? be.tank : be.canner);
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ENTITY.get(),
                (be, side) -> {
                    if (be.machine == REACTOR_ACCESS_HATCH) {
                        var reactor = ReactorCooling.lookup(be);
                        return reactor == null ? null : inventory(reactor.owner, side);
                    }
                    if (be.machine.reactorWall()) return null;
                    if (be.machine == REACTOR_CHAMBER) {
                        var reactor = be.core();
                        return reactor == null ? null : inventory(reactor.owner, side);
                    }
                    return inventory(be, side);
                });
    }

    private static SidedInvWrapper inventory(MachineEntity be, Direction side) {
        return new SidedInvWrapper(be, side == null ? Direction.DOWN : side) {
            @Override public int getSlotLimit(int slot) {
                if (be.machine == ELECTRIC_HEAT_GENERATOR || be.machine == ELECTRIC_KINETIC_GENERATOR) return 1;
                int[] ports = be.getSlotsForFace(side == null ? Direction.DOWN : side);
                return slot >= 0 && slot < ports.length && be.machine.singleSlot(ports[slot]) ? 1 : super.getSlotLimit(slot);
            }
        };
    }
}
