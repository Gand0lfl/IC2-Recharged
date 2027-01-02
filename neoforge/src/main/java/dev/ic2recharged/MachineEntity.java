package dev.ic2recharged;

import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

final class MachineEntity extends BaseContainerBlockEntity implements WorldlyContainer, IHeatSource {
    static final int INPUT = 0, POWER = 1, OUTPUT = 2;
    private static final int[] TOP = {INPUT, POWER, OUTPUT}, SIDE = {POWER, INPUT, OUTPUT},
            BOTTOM = {OUTPUT, INPUT, POWER}, CHARGE = {INPUT, POWER}, FUEL = {POWER, INPUT},
            PROCESS = {INPUT, OUTPUT}, RESULT = {OUTPUT, INPUT};
    private static final int[] COILS = {0, 2, 3, 4, 5, 6, 7, 8, 9, 10};
    private static final int[] INDUCTION = {0, 3, 2, 4}, BLAST = {0, 1, 2, 3, 4};
    private static final int[] NO_SLOTS = {};
    private static final int[] WASH = {INPUT, 9, OUTPUT, 7, 8, 10}, SPIN = {INPUT, OUTPUT, 7, 8};
    final Machine machine;
    final ProcessTank tank;
    final CannerTanks canner;
    final Logistics logistics;
    final Kinetics kinetics;
    Rotor rotor;
    int diameter;
    float angularSpeed, angle;
    long lastFrame;

    void spin(Rotor type, int size, float speed) {
        if (rotor == type && diameter == size && angularSpeed == speed) return;
        rotor = type;
        diameter = size;
        angularSpeed = speed;
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider provider) {
        var tag = new CompoundTag();
        if (reactor != null) {
            tag.putInt("heat", heat);
            tag.putFloat("output", reactor.output);
        }
        if (rotor != null) {
            tag.putString("rotor", rotor.name());
            tag.putInt("diameter", diameter);
            tag.putFloat("speed", angularSpeed);
        }
        return tag;
    }

    @Override public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider provider) {
        if (reactor != null) {
            heat = tag.getInt("heat");
            reactor.output = tag.getFloat("output");
        }
        rotor = tag.contains("rotor") ? Rotor.valueOf(tag.getString("rotor")) : null;
        diameter = tag.getInt("diameter");
        angularSpeed = tag.getFloat("speed");
    }

    @Override public net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket getUpdatePacket() {
        return machine.mill() || machine.turbine() || reactor != null
                ? net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this) : null;
    }

    @Override public void onDataPacket(net.minecraft.network.Connection connection,
            net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket packet, HolderLookup.Provider provider) {
        handleUpdateTag(packet.getTag(), provider);
    }
    final BatchCrafter batch;
    boolean weakBlade;
    private static final int[] AUX = {INPUT, 7, OUTPUT};
    int heat, workHeat = 5000, transmitted, duration = 300;
    boolean heating;

    boolean redstoneInput() {
        int signal = level.getBestNeighborSignal(worldPosition);
        for (int i = machine.specialFurnace() ? 5 : 3; i < 7; i++)
            if (getItem(i).is(Machine.INVERTER.get())) signal = 15 - signal;
        return signal > 0;
    }
    private NonNullList<ItemStack> items;
    double energy;
    private double experience;
    int mode;
    boolean emitting;
    private boolean sending = true;
    private int padTicker = -1;
    int progress, fuel, totalFuel;
    MachineRates rates;
    private int speed, storage, transformers;

    @Override protected void collectImplicitComponents(net.minecraft.core.component.DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if (machine.portableTank() && !logistics.tank.isEmpty())
            builder.set(IC2Port.FLUID.get(), net.neoforged.neoforge.fluids.SimpleFluidContent.copyOf(logistics.tank.getFluid()));
    }

    @Override protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        var content = input.get(IC2Port.FLUID.get());
        if (machine.portableTank() && content != null)
            logistics.tank.setFluid(content.copy());
    }

    void refreshRates() {
        if (!machine.electric() || machine.kinetic() || machine == Machine.ELECTROLYZER || machine == Machine.FLUID_REGULATOR || machine.specialFurnace() || machine.heatPort()) return;
        int nextSpeed = 0, nextStorage = 0, nextTransformers = 0;
        for (int i = machine == Machine.CONDENSER ? 7 : 3; i < (machine == Machine.CONDENSER ? 8 : machine == Machine.SORTING_MACHINE ? 6 : 7); i++) {
            var stack = items.get(i);
            if (stack.is(Machine.SPEED.get())) nextSpeed += stack.getCount();
            if (stack.is(Machine.STORAGE.get())) nextStorage += stack.getCount();
            if (stack.is(Machine.TRANSFORMER.get())) nextTransformers += stack.getCount();
        }
        if (speed == nextSpeed && storage == nextStorage && transformers == nextTransformers) return;
        speed = nextSpeed;
        storage = nextStorage;
        transformers = nextTransformers;
        double fraction = (double) progress / rates.ticks();
        rates = MachineRates.calculate(machine, speed, storage, transformers);
        progress = (int) Math.floor(fraction * rates.ticks() + 0.1);
    }

    final Reactor reactor;

    Reactor core() {
        if (reactor != null || machine != Machine.REACTOR_CHAMBER || level == null) return reactor;
        for (var side : Direction.values())
            if (level.getBlockEntity(worldPosition.relative(side)) instanceof MachineEntity be && be.reactor != null)
                return be.reactor;
        return null;
    }

    MachineEntity(BlockPos pos, BlockState state) {
        super(Machine.ENTITY.get(), pos, state);
        machine = ((MachineBlock) state.getBlock()).machine;
        reactor = machine == Machine.NUCLEAR_REACTOR ? new Reactor(this) : null;
        rates = MachineRates.calculate(machine, 0, 0, 0);
        tank = machine == Machine.ORE_WASHING_PLANT || machine == Machine.BLAST_FURNACE ? new ProcessTank(this) : null;
        kinetics = machine.kinetic() ? new Kinetics(this) : null;
        logistics = machine.logistics() ? new Logistics(this) : null;
        batch = machine.batch() ? new BatchCrafter(machine) : null;
        canner = machine == Machine.CANNER ? new CannerTanks(this) : null;
        items = NonNullList.withSize(machine.slots(), ItemStack.EMPTY);
    }

    @Override public void onLoad() {
        super.onLoad();
        if (machine.mill() && level != null && !level.isClientSide) logistics.generation.scan();
        if (machine == Machine.SOLAR_GENERATOR && level != null && !level.isClientSide)
            logistics.generation.light = FluidProcessor.skyLight(this);
    }

    static final int DATA_COUNT = 20;
    private final ContainerData data = new ContainerData() {
        public int get(int i) {
            return switch (i) {
                case 0 -> machine.ordinal();
                case 1 -> (int) energy;
                case 2 -> progress;
                case 3 -> totalFuel == 0 ? 0 : (int) Math.ceil(100.0 * fuel / totalFuel);
                case 4 -> machine == Machine.BLAST_FURNACE ? duration : rates.ticks();
                case 5 -> rates.capacity();
                case 6 -> rates.capacity() >>> 16;
                case 7 -> (int) energy >>> 16;
                case 8 -> rates.tier();
                case 9 -> mode;
                case 10 -> tank == null ? heat : tank.getFluidAmount();
                case 11 -> tank == null ? workHeat : tank.getCapacity();
                case 12 -> heat;
                case 13 -> transmitted;
                case 15 -> weakBlade ? 1 : 0;
                case 16, 17, 18, 19 -> canner == null ? 0 : canner.data(i - 16);
                case 14 -> machine == Machine.ELECTRIC_HEAT_GENERATOR ? ThermalMachines.bandwidth(MachineEntity.this) : 0;
                default -> 0;
            };
        }
        public void set(int i, int value) {}
        public int getCount() { return DATA_COUNT; }
    };

    @Override public int getContainerSize() { return items.size(); }
    @Override protected NonNullList<ItemStack> getItems() { return items; }
    @Override protected void setItems(NonNullList<ItemStack> value) { items = value; }
    @Override protected Component getDefaultName() { return getBlockState().getBlock().getName(); }
    @Override protected AbstractContainerMenu createMenu(int id, Inventory player) {
        if (reactor != null || machine == Machine.REACTOR_FLUID_PORT) return new ReactorMenu(id, player, this);
        if (logistics != null) return new LogisticsMenu(id, player, machine, this);
        return new MachineMenu(id, player, this, data);
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.saveAdditional(tag, provider);
        ContainerHelper.saveAllItems(tag, items, provider);
        tag.putDouble("EU", energy);
        if (logistics != null) logistics.save(tag, provider);
        if (batch != null) batch.save(tag, provider);
        if (canner != null) canner.save(tag, provider);
        if (tank != null) tag.putInt(machine == Machine.BLAST_FURNACE ? "Air" : "Water", tank.getFluidAmount());
        if (reactor != null) {
            tag.putFloat("ReactorOutput", reactor.output);
            tag.put("coldTank", reactor.cooling.input.writeToNBT(provider, new CompoundTag()));
            tag.put("hotTank", reactor.cooling.output.writeToNBT(provider, new CompoundTag()));
        }
        if (reactor != null || machine == Machine.FERMENTER) tag.putInt("heat", heat);
        if (machine.heatPort()) tag.putInt(machine == Machine.BLAST_FURNACE ? "heat" : "HeatBuffer", heat);
        if (machine == Machine.CENTRIFUGE || machine == Machine.INDUCTION_FURNACE) tag.putShort("heat", (short) heat);
        if (machine.modes() > 1) tag.putInt(machine.storage() ? "redstoneMode" : "mode", mode);
        tag.putDouble("Experience", experience);
        tag.putInt("Progress", progress);
        tag.putInt("Fuel", fuel);
        tag.putInt("TotalFuel", totalFuel);

    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.loadAdditional(tag, provider);
        items = NonNullList.withSize(machine.slots(), ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, items, provider);
        if (reactor != null) {
            reactor.output = tag.getFloat("ReactorOutput");
            reactor.cooling.input.readFromNBT(provider, tag.getCompound("coldTank"));
            reactor.cooling.output.readFromNBT(provider, tag.getCompound("hotTank"));
        }
        refreshRates();
        if (tank != null) tank.restore(tag.getInt(machine == Machine.BLAST_FURNACE ? "Air" : "Water"));
        heat = tag.getInt(machine == Machine.ELECTRIC_HEAT_GENERATOR ? "HeatBuffer" : "heat");
        energy = Math.max(0, tag.getDouble("EU"));
        if (logistics != null) logistics.load(tag, provider);
        if (batch != null) batch.load(tag, provider);
        if (canner != null) canner.load(tag, provider);
        mode = Math.clamp(tag.getInt(machine.storage() ? "redstoneMode" : "mode"), 0, machine.modes() - 1);
        experience = tag.getDouble("Experience");
        progress = tag.getInt("Progress");
        fuel = tag.getInt("Fuel");
        totalFuel = tag.getInt("TotalFuel");

    }

    boolean inductionSound;
    @Override public boolean triggerEvent(int event, int value) {
        if (machine != Machine.INDUCTION_FURNACE) return super.triggerEvent(event, value);
        if (level.isClientSide) inductionSound = event == 0;
        return true;
    }

    void collectExperience(ServerPlayer player) {
        int whole = (int) experience;
        if (whole <= 0) return;
        experience -= whole;
        ExperienceOrb.award(player.serverLevel(), player.position(), whole);
        setChanged();
    }

    static boolean accepts(Level level, Machine machine, int slot, ItemStack stack, int tier, int mode) {
        if (stack.isEmpty()) return false;
        if (slot >= (machine.specialFurnace() ? 5 : 3) && slot < 7 && stack.getItem() instanceof TransferUpgrade upgrade)
            return upgrade.acceptsMachine(machine);
        if (machine.batch() && slot != POWER) {
            if (slot < 3 || slot >= 7) return false;
            return machine == Machine.UU_ASSEMBLY_BENCH ? stack.is(Machine.TRANSFORMER.get()) : MachineRates.upgrade(stack);
        }
        if (machine == Machine.ELECTRIC_HEAT_GENERATOR && slot != POWER) return stack.is(Materials.COIL.get());
        if (machine.specialFurnace()) {
            if (slot >= 5) return stack.is(Machine.INVERTER.get());
            if (machine == Machine.BLAST_FURNACE && slot == POWER) return ProcessTank.accepts(stack, true);
            if (machine == Machine.INDUCTION_FURNACE && slot == 3) slot = INPUT;
            else if (slot >= 2) return false;
        }
        if (slot == 7 && machine == Machine.BLOCK_CUTTER) return stack.getItem() instanceof CuttingBlade;
        if (machine.canning() && (slot == INPUT || slot == 7))
            return Canning.accepts(mode, slot, stack, ItemStack.EMPTY);
        if (slot >= 7) return slot == 9 && machine == Machine.ORE_WASHING_PLANT && ProcessTank.accepts(stack, false);
        if (slot >= 3 && stack.is(Machine.INVERTER.get())) return machine == Machine.CENTRIFUGE;
        if (slot >= 3) return machine.electric() && MachineRates.upgrade(stack);
        if (slot == OUTPUT) return false;
        if (slot == POWER && machine.electric() && MachineRates.disposableEnergy(stack) > 0) return true;
        if (machine.gridDevice()) {
            if (machine.transformer) return false;
            if (slot == POWER && MachineRates.disposableEnergy(stack) > 0) return true;
            return stack.getItem() instanceof ElectricItem battery
                    && battery.transfer(stack, 1, machine.gridTier, slot == INPUT, true) > 0;
        }
        if (slot == INPUT && machine != Machine.GENERATOR) {
            if (level == null || MachineRates.upgrade(stack)) return false;
            // InvSlotProcessable tests the ingredient independently of the current count.
            var probe = new SingleRecipeInput(stack.copyWithCount(64));
            var manager = level.getRecipeManager();
            return machine.type == null ? manager.getRecipeFor(RecipeType.SMELTING, probe, level).isPresent()
                    : manager.getRecipeFor(machine.recipes(mode), probe, level).isPresent();
        }
        if (slot == POWER && !machine.electric())
            return !(machine == Machine.GENERATOR && stack.is(Items.LAVA_BUCKET))
                    && stack.getBurnTime(RecipeType.SMELTING) > 0;
        return stack.getItem() instanceof ElectricItem battery
                && battery.transfer(stack, 1, tier, machine == Machine.GENERATOR, true) > 0;
    }

    @Override public boolean canPlaceItem(int slot, ItemStack stack) {
        if (machine == Machine.REACTOR_FLUID_PORT) return stack.getItem() instanceof TransferUpgrade upgrade && upgrade.acceptsMachine(machine);
        if (reactor != null) {
            if (slot >= 54) return ReactorCooling.accepts(slot, stack);
            return slot % 9 < reactor.width() && ReactorMenu.accepts(stack, reactor.cooling.active);
        }
        if ((machine == Machine.PUMP || machine == Machine.FLUID_BOTTLER || machine == Machine.CONDENSER) && slot == POWER && stack.getItem() instanceof ElectricItem battery) {
            refreshRates();
            return battery.transfer(stack, 1, rates.tier(), false, true) > 0;
        }
        if (machine == Machine.FLUID_BOTTLER && slot == INPUT && !logistics.tank.isEmpty())
            return net.neoforged.neoforge.fluids.FluidUtil.getFluidContained(stack.copyWithCount(1))
                    .filter(fluid -> fluid.is(logistics.tank.getFluid().getFluid())).isPresent();
        if (logistics != null) return Logistics.accepts(machine, slot, stack);
        if (batch != null && BatchCrafter.ingredient(slot)) return batch.accepts(level, slot, stack);
        if (machine == Machine.INDUSTRIAL_WORKBENCH) return Workbench.accepts(this, level, slot, stack);
        if (machine.canning() && (slot == INPUT || slot == 7))
            return Canning.accepts(mode, slot, stack, getItem(slot == INPUT ? 7 : INPUT));
        return accepts(level, machine, slot, stack, rates.tier(), mode);
    }
    @Override public int[] getSlotsForFace(Direction side) {
        if (machine == Machine.REACTOR_CHAMBER || machine.reactorWall()) return new int[0];
        if (reactor != null) {
            int width = reactor.width();
            return java.util.stream.IntStream.range(0, reactor.cooling.active ? 58 : 54).filter(i -> i >= 54 || i % 9 < width).toArray();
        }
        if (logistics != null) return logistics.ports;
        if (machine.gridDevice()) return machine.transformer ? NO_SLOTS : side == Direction.UP ? CHARGE : FUEL;
        if (batch != null) return BatchCrafter.PORTS;
        if (machine == Machine.INDUSTRIAL_WORKBENCH) return Workbench.INSERT;
        if (machine == Machine.ELECTRIC_HEAT_GENERATOR) return COILS;
        if (machine.specialFurnace()) return machine == Machine.BLAST_FURNACE ? BLAST : INDUCTION;
        if (machine.auxiliaryInput()) return AUX;
        if (machine.multiOutput()) return tank == null ? SPIN : WASH;
        if (machine.electric()) return side == Direction.DOWN ? RESULT : PROCESS;
        if (machine == Machine.GENERATOR) return side == Direction.UP ? CHARGE : FUEL;
        return side == Direction.UP ? TOP : side == Direction.DOWN ? BOTTOM : SIDE;
    }

    private int preferred(Direction side) {
        if (side == Direction.UP) return INPUT;
        if (side == Direction.DOWN) return machine == Machine.GENERATOR ? -1 : OUTPUT;
        return machine.electric() ? -1 : POWER;
    }

    private boolean accessible(int slot) {
        if (machine == Machine.ELECTRIC_HEAT_GENERATOR) return slot >= 0 && slot < 11 && slot != POWER;
        if (machine.specialFurnace()) return slot >= 0 && slot < 5 && (slot != POWER || machine == Machine.BLAST_FURNACE);
        if (slot >= 7) return slot < items.size();
        return slot >= 0 && slot < 3 && !(machine.electric() && slot == POWER)
                && !(machine.twoSlots() && slot == OUTPUT) && !machine.transformer;
    }

    @Override public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction side) {
        if (reactor != null) return canPlaceItem(slot, stack);
        if (logistics != null) return logistics.insert(slot, stack, side);
        if (batch != null) return BatchCrafter.ingredient(slot) && canPlaceItem(slot, stack);
        if (machine == Machine.INDUSTRIAL_WORKBENCH) return slot >= 9 && slot < 31 && canPlaceItem(slot, stack);
        int first = preferred(side);
        return accessible(slot) && canPlaceItem(slot, stack)
                && (machine.heatPort() || machine.specialFurnace() || first == slot || first < 0 || !canPlaceItem(first, stack));
    }

    private boolean canOutput(int slot) {
        if (machine == Machine.ELECTRIC_HEAT_GENERATOR || !accessible(slot) || getItem(slot).isEmpty()) return false;
        return slot == OUTPUT || (slot == INPUT && machine.twoSlots())
                || !canPlaceItem(slot, getItem(slot));
    }

    @Override public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
        if (reactor != null) return slot >= 54 ? slot >= 56 : slot % 9 < reactor.width();
        if (logistics != null) return logistics.extract(slot, side);
        if (batch != null) return slot == OUTPUT || slot >= 15 && slot < 24
                && (!side.getAxis().isHorizontal() || getItem(OUTPUT).isEmpty());
        if (machine == Machine.INDUSTRIAL_WORKBENCH) return false;
        int first = preferred(side);
        return canOutput(slot) && (machine.specialFurnace() || slot >= 7 || first == slot || !canOutput(first));
    }

    static void tick(Level level, BlockPos pos, BlockState state, MachineEntity be) {
        be.refreshRates();
        double oldEU = be.energy;
        int oldProgress = be.progress, oldFuel = be.fuel;
        boolean active;
        if (be.reactor != null) active = be.reactor.tick();
        else if (be.machine.gridDevice()) active = be.tickGridDevice();
        else active = be.machine == Machine.GENERATOR ? be.generate(level) : be.process(level);
        // A boiler can rupture during process(). Never put its lit state back into the world.
        if (be.isRemoved()) return;
        if (be.reactor == null) TransferUpgrade.tick(be);
        if (active != state.getValue(MachineBlock.LIT))
            level.setBlock(pos, state.setValue(MachineBlock.LIT, active), 3);
        if (oldEU != be.energy || oldProgress != be.progress || oldFuel != be.fuel || active)
            be.setChanged();
    }

    private void ignite(int divisor) {
        var stack = getItem(POWER);
        if (!accepts(level, machine, POWER, stack, rates.tier(), mode)) return;
        int ticks = stack.getBurnTime(RecipeType.SMELTING) / (stack.is(Items.LAVA_BUCKET) ? 10 : divisor);
        if (ticks <= 0) return;
        var remainder = stack.getCraftingRemainingItem();
        if (!remainder.isEmpty() && stack.getCount() > 1) return;
        totalFuel = fuel = ticks;
        stack.shrink(1);
        if (stack.isEmpty()) setItem(POWER, remainder);
    }

    private boolean generate(Level world) {
        var cell = getItem(INPUT);
        if (cell.getItem() instanceof ElectricItem battery)
            energy -= battery.transfer(cell, energy, 1, true, false);
        boolean active = false;
        if (energy + machine.rate <= machine.capacity) {
            if (fuel <= 0) ignite(4);
            if (fuel > 0) {
                fuel--;
                energy += machine.rate;
                active = true;
            }
        }
        return active;
    }

    boolean stepUp() {
        return machine.transformer && level.hasNeighborSignal(worldPosition);
    }

    boolean emits(Direction direction) {
        if (machine.converter()) return direction != HeatPortBlock.port(getBlockState());
        if (machine.generator()) return true;
        if (!machine.gridDevice() || !machine.ports(getBlockState(), direction)) return false;
        boolean front = direction == getBlockState().getValue(MachineBlock.FACING);
        return machine.transformer ? front == stepUp() : front;
    }

    boolean acceptsEnergy(Direction direction) {
        if (machine == Machine.ELECTRIC_KINETIC_GENERATOR) return direction != HeatPortBlock.port(getBlockState());
        return machine.electric() || machine.gridDevice() && machine.ports(getBlockState(), direction) && !emits(direction);
    }

    int inputVoltage() {
        return Machine.voltage(machine.electric() ? rates.tier() : machine.gridTier + (machine.transformer && !stepUp() ? 1 : 0));
    }

    @Override public int getConnectionBandwidth(Direction side) {
        if (!machine.heatSource() || HeatPortBlock.port(getBlockState()) != side) return 0;
        return machine == Machine.ELECTRIC_HEAT_GENERATOR ? ThermalMachines.bandwidth(this) : logistics.cycle.limit();
    }

    @Override public int drawHeat(Direction side, int request, boolean simulate) {
        if (!machine.heatSource() || HeatPortBlock.port(getBlockState()) != side || request <= 0) return 0;
        int amount = Math.min(request, heat);
        if (!simulate) {
            transmitted = amount;
            heat -= amount;
            if (amount > 0) setChanged();
        }
        return amount;
    }

    double offer() {
        if (machine.nuclear()) {
            Reactor source = core();
            return source == null || source.cooling.active ? 0 : source.remaining;
        }
        return machine.converter() ? kinetics.offer() : energy;
    }

    void drawEU(double amount) {
        if (machine.nuclear()) {
            Reactor source = core();
            if (source != null) source.remaining = Math.max(0, source.remaining - amount);
            return;
        }
        if (machine.converter()) kinetics.convert(amount);
        else energy -= amount;
    }

    int outputVoltage() {
        if (machine.nuclear()) return Machine.voltage(5);
        if (machine.converter()) {
            int tier = 2;
            while (tier < 13 && Machine.voltage(tier) < kinetics.maximum) tier++;
            return Machine.voltage(tier);
        }
        return Machine.voltage(machine.generator() ? 1 : machine.gridTier + (stepUp() ? 1 : 0));
    }

    double demandedEnergy() {
        refreshRates();
        return Math.max(0, rates.capacity() - energy);
    }

    double injectEnergy(double amount) {
        energy += amount;
        setChanged();
        return 0;
    }

    void cycleMode(Player player) {
        mode = (mode + 1) % machine.modes();
        setChanged();
        if (machine.storage()) player.displayClientMessage(Component.translatable(machine.modeKey(mode)), false);
    }

    boolean sendingEnabled() { return sending; }

    // TileEntityElectricBlock.shouldEmitEnergy and shouldEmitRedstone.
    private void updateRedstone(int output) {
        boolean powered = level.hasNeighborSignal(worldPosition);
        sending = switch (mode) {
            case 5 -> !powered;
            case 6 -> !powered || energy > machine.capacity - output * 20;
            default -> true;
        };
        boolean signal = machine.pad ? getBlockState().getValue(MachineBlock.LIT) == (mode == 0) : switch (mode) {
            case 1 -> energy >= machine.capacity - output * 20;
            case 2 -> energy > output && energy < machine.capacity - output;
            case 3 -> energy < machine.capacity - output;
            case 4 -> energy < output;
            default -> false;
        };
        if (emitting != signal) {
            emitting = signal;
            level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
        }
    }

    private boolean tickGridDevice() {
        int voltage = Machine.voltage(machine.gridTier + (stepUp() ? 1 : 0));
        boolean chargingPlayer = false;
        if (!machine.transformer) {
            var cell = getItem(INPUT);
            if (cell.getItem() instanceof ElectricItem battery)
                energy -= battery.transfer(cell, energy, machine.gridTier, true, false);
            var supply = getItem(POWER);
            double space = machine.capacity - energy;
            if (space > 0 && supply.getItem() instanceof ElectricItem battery) {
                energy += battery.transfer(supply, space, machine.gridTier, false, false);
            } else if (space > 0) {
                int value = MachineRates.disposableEnergy(supply);
                if (value > 0) {
                    energy += value;
                    supply.shrink(1);
                }
            }
        }
        if (machine.storage()) updateRedstone(voltage);
        if (machine.pad) {
            if (padTicker < 0) padTicker = level.random.nextInt(2);
            if (padTicker++ % 2 != 0) return getBlockState().getValue(MachineBlock.LIT);
            var area = new AABB(worldPosition).contract(0, -0.9375, 0).expandTowards(0, 0.001, 0);
            for (var player : level.getEntitiesOfClass(ServerPlayer.class, area)) {
                if (player.isSpectator() || energy < 1) continue;
                chargingPlayer = true;
                var inventory = player.getInventory();
                for (var group : java.util.List.of(inventory.armor, inventory.items)) {
                    for (var item : group) {
                        if (item.getItem() instanceof ElectricItem battery)
                            energy -= battery.chargeFromPad(item, Math.min(energy, voltage * 2), machine.gridTier);
                    }
                }
                inventory.setChanged();
                break;
            }
        }
        return machine.pad ? chargingPlayer : machine.transformer && stepUp();
    }

    private boolean process(Level world) {
        if (machine.electric()) {
            var cell = getItem(POWER);
            double space = rates.capacity() - energy;
            if (space > 0 && cell.getItem() instanceof ElectricItem battery) {
                energy += battery.transfer(cell, space, machine == Machine.SORTING_MACHINE ? 2 : rates.tier(), false, false);
            } else if (space > 0 && MachineRates.disposableEnergy(cell) > 0
                    && (machine != Machine.SORTING_MACHINE || !cell.is(Items.REDSTONE))) {
                // InvSlotDischarge consumes a whole item, even if it overfills the buffer.
                energy += MachineRates.disposableEnergy(cell);
                cell.shrink(1);
            }
        }
        if (logistics != null) {
            if (logistics.kiln != null) return logistics.kiln.tick();
            if (logistics.cycle != null) return logistics.cycle.tick();
            if (kinetics != null) return kinetics.tick();
            if (logistics.generation != null) return logistics.generation.tick();
            if (logistics.processor != null) return logistics.processor.tick();
            if (machine.fluidMachine()) return logistics.runMachine();
            logistics.tick();
            return machine == Machine.FLUID_DISTRIBUTOR && mode == 1;
        }
        if (machine.specialFurnace() || machine.heatPort()) return ThermalMachines.tick(this);
        if (batch != null) return batch.tick(this);
        if (machine.canning()) return Canning.tick(this);
        if (machine.multiOutput()) return OreProcessing.tick(this);
        var input = new SingleRecipeInput(getItem(INPUT));
        RecipeHolder<? extends Recipe<SingleRecipeInput>> holder = null;
        if (!input.item().isEmpty()) {
            var manager = world.getRecipeManager();
            holder = machine.type == null
                    ? manager.getRecipeFor(RecipeType.SMELTING, input, world).orElse(null)
                    : manager.getRecipeFor(machine.recipes(mode), input, world).orElse(null);
        }
        var output = getItem(OUTPUT);
        var result = holder == null ? ItemStack.EMPTY : holder.value().assemble(input, world.registryAccess());
        boolean ready = !result.isEmpty() && (output.isEmpty() || (ItemStack.isSameItemSameComponents(result, output)
                && result.getCount() + output.getCount() <= output.getMaxStackSize()));
        if (machine == Machine.BLOCK_CUTTER) {
            weakBlade = !(getItem(7).getItem() instanceof CuttingBlade blade)
                    || ready && ((MachineRecipe) holder.value()).requirement > blade.hardness;
            ready &= !weakBlade;
        }
        if (!ready) progress = 0;
        if (machine == Machine.IRON_FURNACE) {
            if (ready && fuel <= 0) ignite(1);
            if (fuel <= 0) { progress = 0; return false; }
            fuel--;
            if (!ready) return true;
        } else {
            if (!ready || energy < rates.demand()) return false;
            energy -= rates.demand();
        }
        if (++progress >= rates.ticks()) {
            if (holder.value() instanceof AbstractCookingRecipe cooking) experience += cooking.getExperience();
            int amount = holder.value() instanceof MachineRecipe recipe ? recipe.count : 1;
            boolean water = getItem(INPUT).is(Items.WATER_BUCKET);
            for (int i = 0; i < rates.operations() && getItem(INPUT).getCount() >= amount; i++) {
                if (i > 0 && (water || getItem(OUTPUT).getCount() + result.getCount() > result.getMaxStackSize())) break;
                getItem(INPUT).shrink(amount);
                if (water) setItem(INPUT, new ItemStack(Items.BUCKET));
                if (getItem(OUTPUT).isEmpty()) setItem(OUTPUT, result.copy());
                else getItem(OUTPUT).grow(result.getCount());
            }
            progress = 0;
        }
        return true;
    }
}
