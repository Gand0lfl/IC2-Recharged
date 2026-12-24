package dev.ic2recharged;

import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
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
    private static final int[] TOP = {INPUT}, SIDE = {POWER}, BOTTOM = {OUTPUT, POWER}, CHARGE = {INPUT, POWER};
    final Machine machine;
    private NonNullList<ItemStack> items = NonNullList.withSize(3, ItemStack.EMPTY);
    double energy;
    private double experience;
    int progress, fuel, totalFuel;
    private ResourceLocation current;

    MachineEntity(BlockPos pos, BlockState state) {
        super(Machine.ENTITY.get(), pos, state);
        machine = ((MachineBlock) state.getBlock()).machine;
    }

    private final ContainerData data = new ContainerData() {
        public int get(int i) {
            return switch (i) {
                case 0 -> machine.ordinal();
                case 1 -> (int) energy;
                case 2 -> progress;
                case 3 -> totalFuel == 0 ? 0 : (int) Math.ceil(100.0 * fuel / totalFuel);
                default -> 0;
            };
        }
        public void set(int i, int value) {}
        public int getCount() { return 4; }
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
        if (current != null) tag.putString("Recipe", current.toString());
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.loadAdditional(tag, provider);
        items = NonNullList.withSize(3, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, items, provider);
        energy = Math.clamp(tag.getDouble("EU"), 0, machine.capacity);
        experience = tag.getDouble("Experience");
        progress = tag.getInt("Progress");
        fuel = tag.getInt("Fuel");
        totalFuel = tag.getInt("TotalFuel");
        current = tag.contains("Recipe") ? ResourceLocation.tryParse(tag.getString("Recipe")) : null;
    }

    void collectExperience(ServerPlayer player) {
        int whole = (int) experience;
        if (whole <= 0) return;
        experience -= whole;
        ExperienceOrb.award(player.serverLevel(), player.position(), whole);
        setChanged();
    }

    static boolean accepts(Machine machine, int slot, ItemStack stack) {
        if (slot == OUTPUT) return false;
        if (slot == INPUT && machine != Machine.GENERATOR) return true;
        if (slot == POWER && !machine.electric())
            return !(machine == Machine.GENERATOR && stack.is(Items.LAVA_BUCKET))
                    && stack.getBurnTime(RecipeType.SMELTING) > 0;
        return stack.getItem() instanceof BatteryItem;
    }

    @Override public boolean canPlaceItem(int slot, ItemStack stack) { return accepts(machine, slot, stack); }
    @Override public int[] getSlotsForFace(Direction side) {
        if (side == Direction.DOWN) return machine == Machine.GENERATOR ? CHARGE : BOTTOM;
        return side == Direction.UP ? TOP : SIDE;
    }
    @Override public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction side) {
        return side != Direction.DOWN && canPlaceItem(slot, stack);
    }
    @Override public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
        if (side != Direction.DOWN) return false;
        if (slot == OUTPUT) return true;
        if (stack.getItem() instanceof BatteryItem battery)
            return battery.transfer(stack, 1, 1, machine == Machine.GENERATOR, true) == 0;
        return slot == POWER && stack.getBurnTime(RecipeType.SMELTING) <= 0;
    }

    static void tick(Level level, BlockPos pos, BlockState state, MachineEntity be) {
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
        if (!accepts(machine, POWER, stack)) return;
        int ticks = stack.getBurnTime(RecipeType.SMELTING) / divisor;
        if (ticks <= 0) return;
        var remainder = stack.getCraftingRemainingItem();
        if (!remainder.isEmpty() && stack.getCount() > 1) return;
        totalFuel = fuel = ticks;
        stack.shrink(1);
        if (stack.isEmpty()) setItem(POWER, remainder);
    }

    private boolean generate(Level world) {
        boolean active = false;
        if (energy + machine.rate <= machine.capacity) {
            if (fuel <= 0) ignite(4);
            if (fuel > 0) {
                fuel--;
                energy += machine.rate;
                active = true;
            }
        }
        var cell = getItem(INPUT);
        if (cell.getItem() instanceof BatteryItem battery)
            energy -= battery.transfer(cell, energy, 1, true, false);
        // Direct neighbours only until the cable network is implemented.
        double budget = Math.min(32, energy);
        for (Direction side : Direction.values()) {
            if (budget <= 0) break;
            var target = worldPosition.relative(side);
            if (world.hasChunkAt(target) && world.getBlockEntity(target) instanceof MachineEntity other
                    && other.machine.electric()) {
                double moved = Math.min(budget, other.machine.capacity - other.energy);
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
            if (cell.getItem() instanceof BatteryItem battery)
                energy += battery.transfer(cell, machine.capacity - energy, 1, false, false);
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
        if (!ready || !holder.id().equals(current)) {
            progress = 0;
            current = ready ? holder.id() : null;
        }
        if (machine == Machine.IRON_FURNACE) {
            if (ready && fuel <= 0) ignite(1);
            if (fuel <= 0) { progress = 0; return false; }
            fuel--;
            if (!ready) return true;
        } else {
            if (!ready || energy < machine.rate) return false;
            energy -= machine.rate;
        }
        if (++progress >= machine.ticks) {
            if (holder.value() instanceof AbstractCookingRecipe cooking) experience += cooking.getExperience();
            int amount = holder.value() instanceof MachineRecipe recipe ? recipe.count : 1;
            boolean water = getItem(INPUT).is(Items.WATER_BUCKET);
            getItem(INPUT).shrink(amount);
            if (water) setItem(INPUT, new ItemStack(Items.BUCKET));
            if (output.isEmpty()) setItem(OUTPUT, result);
            else output.grow(result.getCount());
            progress = 0;
            current = null;
        }
        return true;
    }
}
