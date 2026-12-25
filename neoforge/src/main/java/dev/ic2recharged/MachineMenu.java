package dev.ic2recharged;

import com.mojang.datafixers.util.Pair;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

final class MachineMenu extends AbstractContainerMenu {
    private final Container machineSlots;
    private final Machine machine;
    private final Player owner;
    private final int playerStart;
    final ContainerData data;

    MachineMenu(int id, Inventory player, Machine kind) {
        this(id, player, kind, new SimpleContainer(kind.slots()), new SimpleContainerData(MachineEntity.DATA_COUNT));
    }

    MachineMenu(int id, Inventory player, MachineEntity inventory, ContainerData data) {
        this(id, player, inventory.machine, inventory, data);
    }

    private MachineMenu(int id, Inventory player, Machine kind, Container inventory, ContainerData data) {
        super(kind.menu.get(), id);
        machineSlots = inventory;
        machine = kind;
        owner = player.player;
        this.data = data;
        addDataSlots(data);
        int x = kind == Machine.METAL_FORMER ? 17 : kind == Machine.GENERATOR ? 57 : 56;
        if (kind == Machine.BLOCK_CUTTER) {
            machineSlot(0, 27, 17);
            machineSlot(1, 27, 53);
            machineSlot(2, 116, 39);
        } else if (kind == Machine.SOLID_CANNER) {
            machineSlot(0, 37, 36);
            machineSlot(1, 8, 62);
            machineSlot(2, 116, 36);
        } else if (kind == Machine.CANNER) {
            machineSlot(0, 80, 44);
            machineSlot(1, 8, 80);
            machineSlot(2, 119, 17);
        } else if (kind == Machine.INDUCTION_FURNACE) {
            machineSlot(0, 43, 17);
            machineSlot(1, 51, 53);
            machineSlot(2, 113, 35);
            machineSlot(3, 59, 17);
            machineSlot(4, 129, 35);
            machineSlot(5, 152, 26);
            machineSlot(6, 152, 44);
        } else if (kind == Machine.BLAST_FURNACE) {
            machineSlot(0, 56, 25);
            machineSlot(1, 8, 53);
            machineSlot(2, 112, 25);
            machineSlot(3, 112, 43);
            machineSlot(4, 26, 53);
            machineSlot(5, 152, 8);
            machineSlot(6, 152, 26);
        } else if (kind == Machine.ELECTRIC_HEAT_GENERATOR) {
            for (int i = 0; i < 11; i++) {
                int coil = i == 0 ? 0 : i - 1;
                if (i == 1) machineSlot(i, 8, 62);
                else machineSlot(i, 44 + coil % 5 * 18, 27 + coil / 5 * 18);
            }
        } else if (kind.multiOutput()) {
            boolean wash = kind == Machine.ORE_WASHING_PLANT;
            machineSlot(0, wash ? 104 : 11, wash ? 17 : 18);
            machineSlot(1, 11, 54);
            machineSlot(2, wash ? 86 : 124, wash ? 62 : 18);
        } else if (!kind.transformer) {
            machineSlot(0, x, 17);
            machineSlot(1, x, 53);
            if (!kind.twoSlots()) machineSlot(2, 116, 35);
        }
        if (kind.electric() && !kind.specialFurnace() && !kind.heatPort()) {
            for (int i = 0; i < 4; i++) machineSlot(3 + i, 152, (kind == Machine.CANNER ? 26 : 8) + 18 * i);
        }
        if (kind == Machine.BLOCK_CUTTER) machineSlot(7, 70, 34);
        if (kind == Machine.CANNER) machineSlot(7, 41, 17);
        if (kind == Machine.SOLID_CANNER) machineSlot(7, 67, 36);
        if (kind == Machine.ORE_WASHING_PLANT) {
            machineSlot(7, 104, 62);
            machineSlot(8, 122, 62);
            machineSlot(9, 38, 17);
            machineSlot(10, 38, 62);
        } else if (kind == Machine.CENTRIFUGE) {
            machineSlot(7, 124, 36);
            machineSlot(8, 124, 54);
        }
        if (kind.storage() && !kind.pad) {
            for (int i = 0; i < 4; i++) {
                // Delegate equipment restrictions, binding curse and empty icons to the vanilla armor slot.
                var armor = owner.inventoryMenu.getSlot(8 - i);
                addSlot(new Slot(player, 36 + i, 8 + 18 * i, 84) {
                    @Override public int getMaxStackSize() { return 1; }
                    @Override public boolean mayPlace(ItemStack stack) { return armor.mayPlace(stack); }
                    @Override public boolean mayPickup(Player player) { return armor.mayPickup(player); }
                    @Override public void setByPlayer(ItemStack stack, ItemStack old) { armor.setByPlayer(stack, old); }
                    @Override public Pair<ResourceLocation, ResourceLocation> getNoItemIcon() { return armor.getNoItemIcon(); }
                });
            }
        }
        playerStart = slots.size();
        for (int i = 0; i < 36; i++)
            addSlot(new Slot(player, (i + 9) % 36, 8 + 18 * (i % 9), kind.screenHeight() + (i < 27 ? -82 + 18 * (i / 9) : -24)));
    }

    private void machineSlot(int index, int x, int y) {
        addSlot(new Slot(machineSlots, index, x, y) {
            @Override public int getMaxStackSize() {
                return machine == Machine.ELECTRIC_HEAT_GENERATOR && index != 1 ? 1 : super.getMaxStackSize();
            }
            @Override public boolean mayPlace(ItemStack stack) {
                if (machine.canning() && (index == 0 || index == 7))
                    return Canning.accepts(mode(), index, stack, machineSlots.getItem(index == 0 ? 7 : 0));
                return MachineEntity.accepts(owner.level(), machine, index, stack, Math.max(1, data.get(8)), mode());
            }
        });
    }

    int mode() { return data.get(9); }
    Machine kind() { return machine; }
    int energy() { return (data.get(1) & 65535) | (data.get(7) << 16); }
    int capacity() { return (data.get(5) & 65535) | (data.get(6) << 16); }
    boolean furnace() { return machine == Machine.IRON_FURNACE || machine == Machine.ELECTRIC_FURNACE; }
    @Override public boolean stillValid(Player player) { return machineSlots.stillValid(player); }

    @Override public boolean clickMenuButton(Player player, int action) {
        if (!stillValid(player)) return false;
        if (machine == Machine.CANNER && machineSlots instanceof MachineEntity be) {
            if (action == 5) return be.canner.swap();
            if (action < 0 || action >= 4) return false;
            be.mode = action;
            be.setChanged();
            return true;
        }
        if (action != 0) return false;
        if (machine.modes() > 1 && machineSlots instanceof MachineEntity be) {
            be.cycleMode(player);
            return true;
        }
        if (!furnace()) return false;
        if (player instanceof ServerPlayer server && machineSlots instanceof MachineEntity be)
            be.collectExperience(server);
        return true;
    }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        var slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        var stack = slot.getItem();
        var copy = stack.copy();
        if (index < playerStart) {
            if (!moveItemStackTo(stack, playerStart, slots.size(), true)) return ItemStack.EMPTY;
        } else if (machine.auxiliaryInput() || machine.specialFurnace() || machine.heatPort() || stack.is(Machine.INVERTER.get())) {
            for (int i = 0; i < playerStart && !stack.isEmpty(); i++)
                if (slots.get(i).mayPlace(stack)) moveItemStackTo(stack, i, i + 1, false);
            if (stack.getCount() == copy.getCount()) return ItemStack.EMPTY;
        } else if (machine.electric() && MachineRates.upgrade(stack)) {
            if (!moveItemStackTo(stack, 3, 7, false)) return ItemStack.EMPTY;
        } else {
            if (machine.transformer) return ItemStack.EMPTY;
            if (machine.storage() && !machine.pad && !slots.get(0).mayPlace(stack) && !slots.get(1).mayPlace(stack)) {
                if (!moveItemStackTo(stack, 2, playerStart, false)) return ItemStack.EMPTY;
                slot.setByPlayer(stack.isEmpty() ? ItemStack.EMPTY : stack);
                slot.onTake(player, stack);
                return copy;
            }
            int target = machine == Machine.ORE_WASHING_PLANT && slots.get(9).mayPlace(stack) ? 9
                    : slots.get(1).mayPlace(stack) ? 1 : 0;
            if (!slots.get(target).mayPlace(stack) || !moveItemStackTo(stack, target, target + 1, false))
                return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, stack);
        return copy;
    }
}
