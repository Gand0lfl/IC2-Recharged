package dev.ic2recharged;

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
        this(id, player, kind, new SimpleContainer(kind.electric() ? 7 : 3), new SimpleContainerData(9));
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
        int x = kind == Machine.GENERATOR ? 57 : 56;
        if (!kind.transformer) {
            machineSlot(0, x, 17);
            machineSlot(1, x, 53);
            if (!kind.twoSlots()) machineSlot(2, 116, 35);
        }
        if (kind.electric()) {
            for (int i = 0; i < 4; i++) machineSlot(3 + i, 152, 8 + 18 * i);
        }
        playerStart = slots.size();
        for (int i = 0; i < 36; i++)
            addSlot(new Slot(player, (i + 9) % 36, 8 + 18 * (i % 9), i < 27 ? 84 + 18 * (i / 9) : 142));
    }

    private void machineSlot(int index, int x, int y) {
        addSlot(new Slot(machineSlots, index, x, y) {
            @Override public boolean mayPlace(ItemStack stack) {
                return MachineEntity.accepts(owner.level(), machine, index, stack, Math.max(1, data.get(8)));
            }
        });
    }

    Machine kind() { return machine; }
    int energy() { return (data.get(1) & 65535) | (data.get(7) << 16); }
    int capacity() { return (data.get(5) & 65535) | (data.get(6) << 16); }
    boolean furnace() { return machine == Machine.IRON_FURNACE || machine == Machine.ELECTRIC_FURNACE; }
    @Override public boolean stillValid(Player player) { return machineSlots.stillValid(player); }

    @Override public boolean clickMenuButton(Player player, int action) {
        if (action != 0 || !furnace() || !stillValid(player)) return false;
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
        } else if (machine.electric() && MachineRates.upgrade(stack)) {
            if (!moveItemStackTo(stack, 3, 7, false)) return ItemStack.EMPTY;
        } else {
            if (machine.transformer) return ItemStack.EMPTY;
            int target = slots.get(1).mayPlace(stack) ? 1 : 0;
            if (!slots.get(target).mayPlace(stack) || !moveItemStackTo(stack, target, target + 1, false))
                return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, stack);
        return copy;
    }
}
