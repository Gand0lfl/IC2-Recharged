package dev.ic2recharged;

import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

final class LogisticsMenu extends AbstractContainerMenu {
    final Machine kind;
    final int height;
    private final MachineEntity owner;
    private final Container inventory;
    private final SimpleContainer samples;
    private final int playerStart;
    private final ContainerData data;

    LogisticsMenu(int id, Inventory player, Machine kind, MachineEntity be) {
        super(kind.logisticsMenu.get(), id);
        this.kind = kind;
        owner = be;
        inventory = be == null ? new SimpleContainer(kind.slots()) : be;
        samples = be == null ? new SimpleContainer(42) : be.logistics.filters;
        data = be == null ? new SimpleContainerData(8) : new ContainerData() {
            public int getCount() { return 8; }
            public void set(int index, int value) {}
            public int get(int index) {
                var state = be.logistics;
                if (be.kinetics != null) return switch (index) {
                    case 0 -> kind.turbine() ? be.kinetics.status() : 0;
                    case 1 -> (int) be.energy;
                    case 2 -> (int) Math.round(be.kinetics.maximum * 10);
                    case 3 -> (int) Math.round(be.kinetics.last * 10);
                    case 4 -> kind == Machine.ELECTRIC_KINETIC_GENERATOR ? be.kinetics.bandwidth() : be.kinetics.output();
                    default -> 0;
                };
                if (state.generation != null) return switch (index) {
                    case 0 -> state.generation.light > 0 ? 1 : 0;
                    case 1 -> (int) be.energy;
                    case 2 -> be.fuel;
                    case 3 -> (int) Math.round(state.generation.overheat * 13);
                    case 4 -> be.angularSpeed > 0 ? 1 : 0;
                    case 6 -> state.tank == null ? 0 : state.tank.getFluidAmount();
                    case 7 -> state.tank == null ? 0 : BuiltInRegistries.FLUID.getId(state.tank.getFluid().getFluid());
                    default -> 0;
                };
                if (kind.fluidProcess()) return switch (index) {
                    case 0 -> state.processor.output == null ? 0 : state.processor.output.getFluidAmount();
                    case 1 -> (int) Math.min(13, Math.round(13 * be.energy / be.rates.capacity()));
                    case 2 -> kind == Machine.FERMENTER ? be.heat : be.rates.tier();
                    case 3 -> be.progress;
                    case 4 -> be.rates.ticks();
                    case 5 -> state.processor.sunny || state.processor.hasRecipe ? 1 : 0;
                    case 6 -> state.tank.getFluidAmount();
                    default -> BuiltInRegistries.FLUID.getId(state.tank.getFluid().getFluid());
                };
                if (kind.reservoir() || kind.fluidMachine()) return switch (index) {
                    case 0 -> be.mode;
                    case 1 -> (int) Math.min(13, Math.round(13 * be.energy / be.rates.capacity()));
                    case 2 -> kind == Machine.PUMP ? be.rates.tier() : state.output;
                    case 3 -> be.progress;
                    case 4 -> be.rates.ticks();
                    case 5 -> state.tank.getFluidAmount() >>> 16;
                    case 6 -> state.tank.getFluidAmount() & 65535;
                    default -> BuiltInRegistries.FLUID.getId(state.tank.getFluid().getFluid());
                };
                if (kind == Machine.SORTING_MACHINE) return switch (index) {
                    case 0 -> state.route.ordinal();
                    case 1 -> (int) be.energy;
                    case 2 -> state.neighbors();
                    default -> 0;
                };
                if (kind == Machine.FLUID_DISTRIBUTOR && index < 6) return index == 0 ? be.mode : 0;
                if (!kind.weighted() && !kind.liquidRouter()) return 0;
                if (index == 0) return state.facing().ordinal();
                if (index <= 5) return index <= state.priority.size() ? state.priority.get(index - 1).ordinal() : -1;
                if (state.tank == null) return 0;
                return index == 6 ? state.tank.getFluidAmount() : BuiltInRegistries.FLUID.getId(state.tank.getFluid().getFluid());
            }
        };
        addDataSlots(data);
        height = switch (kind) {
            case WOODEN_STORAGE_BOX -> 166;
            case IRON_STORAGE_BOX, BRONZE_STORAGE_BOX -> 202;
            case STEEL_STORAGE_BOX, IRIDIUM_STORAGE_BOX -> 238;
            case FLUID_DISTRIBUTOR, FLUID_REGULATOR, SOLAR_DISTILLER, FERMENTER, FLUID_BOTTLER -> 184;
            case KINETIC_GENERATOR, ELECTRIC_KINETIC_GENERATOR, WIND_KINETIC_GENERATOR, WATER_KINETIC_GENERATOR,
                    WATER_GENERATOR, WIND_GENERATOR, RT_GENERATOR, ELECTROLYZER, GEO_GENERATOR, SEMIFLUID_GENERATOR, SOLAR_GENERATOR -> 166;
            case TANK, BRONZE_TANK, IRON_TANK, STEEL_TANK, IRIDIUM_TANK, PUMP -> 166;
            case ITEM_BUFFER -> 232;
            case ITEM_BUFFER_2 -> 166;
            case SORTING_MACHINE -> 243;
            default -> 211;
        };
        if (kind.box()) {
            int cols = kind == Machine.IRIDIUM_STORAGE_BOX ? 18 : 9;
            for (int i = 0; i < kind.slots(); i++) slot(i, 8 + i % cols * 18, 17 + i / cols * 18);
        } else switch (kind) {
            case GEO_GENERATOR, SEMIFLUID_GENERATOR -> {
                slot(0, 27, 17);
                slot(1, 115, 49);
                slot(2, 27, 53);
            }
            case SOLAR_GENERATOR, WIND_GENERATOR, WIND_KINETIC_GENERATOR, WATER_KINETIC_GENERATOR -> slot(0, 80, 26);
            case WATER_GENERATOR -> {
                slot(0, 81, 18);
                slot(1, 81, 54);
            }
            case RT_GENERATOR -> {
                for (int i = 0; i < 6; i++) slot(i, 31 + i % 3 * 18, 26 + i / 3 * 18);
            }
            case ELECTRIC_KINETIC_GENERATOR -> {
                for (int i = 0; i < 10; i++) slot(i == 0 ? 0 : i + 1, 44 + i % 5 * 18, 27 + i / 5 * 18);
                slot(1, 8, 62);
            }
            case FLUID_BOTTLER -> {
                slot(0, 44, 35);
                slot(1, 8, 53);
                slot(2, 117, 53);
                for (int i = 0; i < 4; i++) slot(3 + i, 152, 26 + i * 18);
                slot(7, 44, 72);
            }
            case SOLAR_DISTILLER -> {
                slot(0, 17, 27);
                slot(1, 17, 45);
                slot(2, 136, 64);
                slot(3, 136, 82);
                // ContainerSolarDestiller only exposes two of the three upgrade slots.
                slot(4, 152, 8);
                slot(5, 152, 26);
            }
            case FERMENTER -> {
                slot(0, 14, 46);
                slot(1, 14, 64);
                slot(2, 148, 43);
                slot(3, 148, 61);
                slot(4, 86, 83);
                slot(5, 125, 83);
                slot(6, 143, 83);
            }
            case ELECTROLYZER -> {
                slot(0, 152, 8);
                slot(1, 8, 62);
                for (int i = 2; i < 5; i++) slot(i, 152, 8 + (i - 1) * 18);
            }
            case FLUID_REGULATOR -> {
                slot(0, 58, 53);
                slot(1, 8, 57);
                slot(2, 58, 71);
            }
            case PUMP -> {
                slot(0, 99, 17);
                slot(1, 8, 44);
                slot(2, 132, 34);
                for (int i = 0; i < 4; i++) slot(3 + i, 152, 8 + i * 18);
            }
            case TANK -> {
                for (int i = 0; i < 4; i++) slot(i, 152, 8 + i * 18);
            }
            case FLUID_DISTRIBUTOR -> {
                slot(0, 9, 54);
                slot(1, 9, 72);
            }
            case ITEM_BUFFER -> {
                for (int i = 0; i < 48; i++) slot((i + 24) % 48, 8 + i / 24 * 90 + i % 4 * 18, 18 + i % 24 / 4 * 18);
                slot(48, 35, 128);
                slot(49, 125, 128);
            }
            case ITEM_BUFFER_2 -> {
                for (int i = 0; i < 9; i++) slot(i, 62 + i % 3 * 18, 17 + i / 3 * 18);
                for (int i = 0; i < 4; i++) slot(9 + i, 152, 8 + i * 18);
            }
            case SORTING_MACHINE -> {
                slot(1, 188, 219);
                for (int i = 0; i < 3; i++) slot(3 + i, 188, 161 + i * 18);
                for (int i = 0; i < 11; i++) slot(i == 0 ? 0 : i == 1 ? 2 : i + 4, 8 + i * 18, 141);
                for (int i = 0; i < 42; i++) addSlot(new Slot(samples, i, 80 + i % 7 * 18, 19 + i / 7 * 20) {
                    @Override public boolean mayPickup(Player player) { return false; }
                    @Override public boolean mayPlace(ItemStack stack) { return false; }
                    @Override public ItemStack remove(int count) { return ItemStack.EMPTY; }
                });
            }
            case WEIGHTED_ITEM_DISTRIBUTOR -> {
                for (int i = 0; i < 9; i++) slot(i, 8 + i * 18, 108);
            }
            case WEIGHTED_FLUID_DISTRIBUTOR -> {
                slot(0, 8, 108);
                slot(1, 152, 108);
            }
        }
        playerStart = slots.size();
        for (int i = 0; i < 36; i++) addSlot(new Slot(player, (i + 9) % 36, (kind == Machine.IRIDIUM_STORAGE_BOX ? 89 : 8) + 18 * (i % 9),
                height + (i < 27 ? -82 + 18 * (i / 9) : -24)));
    }

    int value(int index) {
        if (index == 6 && (kind.reservoir() || kind.fluidMachine()))
            return (data.get(6) & 65535) | (data.get(5) << 16);
        return data.get(index);
    }

    private void slot(int inventoryIndex, int x, int y) {
        addSlot(new Slot(inventory, inventoryIndex, x, y) {
            @Override public int getMaxStackSize() { return kind.singleSlot(inventoryIndex) ? 1 : super.getMaxStackSize(); }
            @Override public boolean mayPlace(ItemStack stack) {
                if (owner != null) return owner.canPlaceItem(inventoryIndex, stack);
                if (kind == Machine.FLUID_BOTTLER && inventoryIndex == 0 && value(6) > 0)
                    return net.neoforged.neoforge.fluids.FluidUtil.getFluidContained(stack.copyWithCount(1))
                            .filter(fluid -> fluid.is(BuiltInRegistries.FLUID.byId(value(7) & 65535))).isPresent();
                if ((kind == Machine.PUMP || kind == Machine.FLUID_BOTTLER) && inventoryIndex == MachineEntity.POWER && stack.getItem() instanceof BatteryItem battery)
                    return battery.transfer(stack, 1, value(2), false, true) > 0;
                return Logistics.accepts(kind, inventoryIndex, stack);
            }
        });
    }

    @Override public boolean stillValid(Player player) { return inventory.stillValid(player); }

    @Override public boolean clickMenuButton(Player player, int id) {
        return owner != null && stillValid(player) && owner.logistics.button(id);
    }

    private boolean ghost(int index) { return kind == Machine.SORTING_MACHINE && index >= 15 && index < playerStart; }

    @Override public void clicked(int index, int button, ClickType type, Player player) {
        if (!ghost(index)) {
            super.clicked(index, button, type, player);
            return;
        }
        if (type != ClickType.PICKUP || button < 0 || button > 1) return;
        var old = samples.getItem(index - 15);
        var held = getCarried();
        if (held.isEmpty()) samples.setItem(index - 15, old.copyWithCount(button == 0 ? 0 : old.getCount() / 2));
        else {
            int n = button == 0 ? held.getCount() : 1;
            if (Logistics.matches(old, held)) n += old.getCount();
            else if (!old.isEmpty()) n = held.getCount();
            samples.setItem(index - 15, held.copyWithCount(Math.min(n, held.getMaxStackSize())));
        }
        inventory.setChanged();
    }

    @Override public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) { return !ghost(slot.index); }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (ghost(index)) return ItemStack.EMPTY;
        var slot = slots.get(index);
        var stack = slot.getItem();
        if (stack.isEmpty()) return ItemStack.EMPTY;
        var copy = stack.copy();
        if (index < playerStart) {
            if (!moveItemStackTo(stack, playerStart, slots.size(), true)) return ItemStack.EMPTY;
        } else {
            int end = Math.min(kind.slots(), playerStart);
            int upgrades = kind == Machine.ITEM_BUFFER ? 48 : kind == Machine.ITEM_BUFFER_2 ? 9 : end;
            if (upgrades < end && slots.get(upgrades).mayPlace(stack)) {
                if (!moveItemStackTo(stack, upgrades, end, false)) return ItemStack.EMPTY;
            } else if (!moveItemStackTo(stack, 0, upgrades, false)) return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, stack);
        return copy;
    }
}
