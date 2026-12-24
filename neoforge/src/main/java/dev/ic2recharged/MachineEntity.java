package dev.ic2recharged;

import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

final class MachineEntity extends BaseContainerBlockEntity implements WorldlyContainer {
    static final int INPUT = 0, POWER = 1, OUTPUT = 2;
    private static final int[] TOP = {INPUT, POWER, OUTPUT}, SIDE = {POWER, INPUT, OUTPUT},
            BOTTOM = {OUTPUT, INPUT, POWER}, CHARGE = {INPUT, POWER}, FUEL = {POWER, INPUT},
            PROCESS = {INPUT, OUTPUT}, RESULT = {OUTPUT, INPUT};
    final Machine machine;
    private NonNullList<ItemStack> items = NonNullList.withSize(3, ItemStack.EMPTY);
    double energy;
    private double experience;
    int progress, fuel, totalFuel;
    MachineRates rates;
    private int speed, storage, transformers;

    void refreshRates() {
        if (!machine.electric()) return;
        int nextSpeed = 0, nextStorage = 0, nextTransformers = 0;
        for (int i = 3; i < items.size(); i++) {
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

    MachineEntity(BlockPos pos, BlockState state) {
        super(Machine.ENTITY.get(), pos, state);
        machine = ((MachineBlock) state.getBlock()).machine;
        rates = MachineRates.calculate(machine, 0, 0, 0);
        if (machine.electric()) items = NonNullList.withSize(7, ItemStack.EMPTY);
    }

    private final ContainerData data = new ContainerData() {
        public int get(int i) {
            return switch (i) {
                case 0 -> machine.ordinal();
                case 1 -> (int) energy;
                case 2 -> progress;
                case 3 -> totalFuel == 0 ? 0 : (int) Math.ceil(100.0 * fuel / totalFuel);
                case 4 -> rates.ticks();
                case 5 -> rates.capacity();
                case 6 -> rates.capacity() >>> 16;
                case 7 -> (int) energy >>> 16;
                case 8 -> rates.tier();
                default -> 0;
            };
        }
        public void set(int i, int value) {}
        public int getCount() { return 9; }
    };

    @Override public int getContainerSize() { return items.size(); }
    @Override protected NonNullList<ItemStack> getItems() { return items; }
    @Override protected void setItems(NonNullList<ItemStack> value) { items = value; }
    @Override protected Component getDefaultName() { return getBlockState().getBlock().getName(); }
    @Override protected AbstractContainerMenu createMenu(int id, Inventory player) {
        return new MachineMenu(id, player, this, data);
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.saveAdditional(tag, provider);
        ContainerHelper.saveAllItems(tag, items, provider);
        tag.putDouble("EU", energy);
        tag.putDouble("Experience", experience);
        tag.putInt("Progress", progress);
        tag.putInt("Fuel", fuel);
        tag.putInt("TotalFuel", totalFuel);

    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.loadAdditional(tag, provider);
        items = NonNullList.withSize(machine.electric() ? 7 : 3, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, items, provider);
        refreshRates();
        energy = Math.max(0, tag.getDouble("EU"));
        experience = tag.getDouble("Experience");
        progress = tag.getInt("Progress");
        fuel = tag.getInt("Fuel");
        totalFuel = tag.getInt("TotalFuel");

    }

    void collectExperience(ServerPlayer player) {
        int whole = (int) experience;
        if (whole <= 0) return;
        experience -= whole;
        ExperienceOrb.award(player.serverLevel(), player.position(), whole);
        setChanged();
    }

    static boolean accepts(Level level, Machine machine, int slot, ItemStack stack, int tier) {
        if (stack.isEmpty()) return false;
        if (slot >= 3) return machine.electric() && MachineRates.upgrade(stack);
        if (slot == OUTPUT) return false;
        if (slot == POWER && machine.electric() && MachineRates.disposableEnergy(stack) > 0) return true;
        if (slot == INPUT && machine != Machine.GENERATOR) {
            if (level == null || MachineRates.upgrade(stack)) return false;
            // InvSlotProcessable tests the ingredient independently of the current count.
            var probe = new SingleRecipeInput(stack.copyWithCount(64));
            var manager = level.getRecipeManager();
            return machine.type == null ? manager.getRecipeFor(RecipeType.SMELTING, probe, level).isPresent()
                    : manager.getRecipeFor(machine.type.get(), probe, level).isPresent();
        }
        if (slot == POWER && !machine.electric())
            return !(machine == Machine.GENERATOR && stack.is(Items.LAVA_BUCKET))
                    && stack.getBurnTime(RecipeType.SMELTING) > 0;
        return stack.getItem() instanceof BatteryItem battery
                && battery.transfer(stack, 1, tier, machine == Machine.GENERATOR, true) > 0;
    }

    @Override public boolean canPlaceItem(int slot, ItemStack stack) { return accepts(level, machine, slot, stack, rates.tier()); }
    @Override public int[] getSlotsForFace(Direction side) {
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
        return slot >= 0 && slot < 3 && !(machine.electric() && slot == POWER)
                && !(machine == Machine.GENERATOR && slot == OUTPUT);
    }

    @Override public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction side) {
        int first = preferred(side);
        return accessible(slot) && canPlaceItem(slot, stack)
                && (first == slot || first < 0 || !canPlaceItem(first, stack));
    }

    private boolean canOutput(int slot) {
        if (!accessible(slot) || getItem(slot).isEmpty()) return false;
        return slot == OUTPUT || (slot == INPUT && machine == Machine.GENERATOR)
                || !canPlaceItem(slot, getItem(slot));
    }

    @Override public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
        int first = preferred(side);
        return canOutput(slot) && (first == slot || !canOutput(first));
    }

    static void tick(Level level, BlockPos pos, BlockState state, MachineEntity be) {
        be.refreshRates();
        double oldEU = be.energy;
        int oldProgress = be.progress, oldFuel = be.fuel;
        boolean active = be.machine == Machine.GENERATOR ? be.generate(level) : be.process(level);
        if (active != state.getValue(MachineBlock.LIT))
            level.setBlock(pos, state.setValue(MachineBlock.LIT, active), 3);
        if (oldEU != be.energy || oldProgress != be.progress || oldFuel != be.fuel || active)
            be.setChanged();
    }

    private void ignite(int divisor) {
        var stack = getItem(POWER);
        if (!accepts(level, machine, POWER, stack, rates.tier())) return;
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
        if (cell.getItem() instanceof BatteryItem battery)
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
        // Direct neighbours only until the cable network is implemented.
        double budget = Math.min(32, energy);
        for (Direction side : Direction.values()) {
            if (budget <= 0) break;
            var target = worldPosition.relative(side);
            if (world.hasChunkAt(target) && world.getBlockEntity(target) instanceof MachineEntity other
                    && other.machine.electric()) {
                double moved = Math.min(budget, other.rates.capacity() - other.energy);
                if (moved <= 0) continue;
                other.energy += moved;
                energy -= moved;
                budget -= moved;
                other.setChanged();
            }
        }
        return active;
    }

    private boolean process(Level world) {
        if (machine.electric()) {
            var cell = getItem(POWER);
            double space = rates.capacity() - energy;
            if (space > 0 && cell.getItem() instanceof BatteryItem battery) {
                energy += battery.transfer(cell, space, rates.tier(), false, false);
            } else if (space > 0 && MachineRates.disposableEnergy(cell) > 0) {
                // InvSlotDischarge consumes a whole item, even if it overfills the buffer.
                energy += MachineRates.disposableEnergy(cell);
                cell.shrink(1);
            }
        }
        var input = new SingleRecipeInput(getItem(INPUT));
        RecipeHolder<? extends Recipe<SingleRecipeInput>> holder = null;
        if (!input.item().isEmpty()) {
            var manager = world.getRecipeManager();
            holder = machine.type == null
                    ? manager.getRecipeFor(RecipeType.SMELTING, input, world).orElse(null)
                    : manager.getRecipeFor(machine.type.get(), input, world).orElse(null);
        }
        var output = getItem(OUTPUT);
        var result = holder == null ? ItemStack.EMPTY : holder.value().assemble(input, world.registryAccess());
        boolean ready = !result.isEmpty() && (output.isEmpty() || (ItemStack.isSameItemSameComponents(result, output)
                && result.getCount() + output.getCount() <= output.getMaxStackSize()));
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
