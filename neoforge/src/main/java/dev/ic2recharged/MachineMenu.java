package dev.ic2recharged;

import net.minecraft.world.Container;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

final class MachineMenu extends AbstractContainerMenu {
    private final Container machineSlots;
    final ContainerData data;

    MachineMenu(int id, Inventory player) {
        this(id, player, new SimpleContainer(3), new SimpleContainerData(4));
    }

    MachineMenu(int id, Inventory player, Container inventory, ContainerData data) {
        super(Machine.MENU.get(), id);
        machineSlots = inventory;
        this.data = data;
        addDataSlots(data);
        for (int i = 0; i < 3; i++) {
            addSlot(new Slot(inventory, i, i == 2 ? 116 : 56, i == 2 ? 35 : 17 + 36 * i) {
                @Override public void onTake(Player player, ItemStack stack) {
                    if (getContainerSlot() == MachineEntity.OUTPUT && player instanceof ServerPlayer server
                            && inventory instanceof MachineEntity be) be.collectExperience(server);
                    super.onTake(player, stack);
                }
                @Override public boolean mayPlace(ItemStack stack) {
                    return MachineEntity.accepts(kind(), getContainerSlot(), stack);
                }
                @Override public boolean isActive() {
                    return getContainerSlot() != MachineEntity.OUTPUT || kind() != Machine.GENERATOR;
                }
            });
        }
        for (int i = 0; i < 36; i++)
            addSlot(new Slot(player, (i + 9) % 36, 8 + 18 * (i % 9), i < 27 ? 84 + 18 * (i / 9) : 142));
    }

    Machine kind() { return Machine.values()[data.get(0)]; }
    @Override public boolean stillValid(Player player) { return machineSlots.stillValid(player); }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        var slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        var stack = slot.getItem();
        var copy = stack.copy();
        if (index < 3) {
            if (!moveItemStackTo(stack, 3, 39, true)) return ItemStack.EMPTY;
        } else {
            int target = MachineEntity.accepts(kind(), 1, stack) ? 1 : 0;
            if (!moveItemStackTo(stack, target, target + 1, false)) return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, stack);
        return copy;
    }
}
