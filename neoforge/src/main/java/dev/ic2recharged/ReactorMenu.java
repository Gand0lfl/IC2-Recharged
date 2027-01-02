package dev.ic2recharged;

import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

final class ReactorMenu extends AbstractContainerMenu {
    private final Container grid;
    private final SimpleContainerData data = new SimpleContainerData(6);

    ReactorMenu(int id, Inventory player) { this(id, player, new SimpleContainer(54)); }

    ReactorMenu(int id, Inventory player, Container grid) {
        super(Machine.REACTOR_MENU.get(), id);
        this.grid = grid;
        sync();
        addDataSlots(data);
        for (int i = 0; i < 54; i++) {
            addSlot(new Slot(grid, i, 26 + 18 * (i % 9), 25 + 18 * (i / 9)) {
                @Override public boolean isActive() { return getContainerSlot() % 9 < columns(); }
                @Override public boolean mayPlace(ItemStack stack) {
                    return isActive() && stack.getItem() instanceof ReactorPart;
                }
                @Override public boolean mayPickup(Player player) { return isActive(); }
                @Override public int getMaxStackSize() { return 1; }
            });
        }
        for (int i = 0; i < 36; i++)
            addSlot(new Slot(player, (i + 9) % 36, 26 + i % 9 * 18, i < 27 ? 161 + i / 9 * 18 : 219));
    }

    private void sync() {
        if (grid instanceof MachineEntity be) {
            data.set(0, be.reactor.width());
            data.set(1, be.heat & 65535);
            data.set(2, be.heat >>> 16);
            data.set(3, be.reactor.maxHeat & 65535);
            data.set(4, be.reactor.maxHeat >>> 16);
            data.set(5, Math.round(be.reactor.output * 5));
        }
    }

    int columns() { return data.get(0); }
    int output() { return data.get(5); }
    double fraction() {
        return ((data.get(1) & 65535) + (data.get(2) << 16))
                / (double) Math.max(1, (data.get(3) & 65535) + (data.get(4) << 16));
    }

    @Override public void broadcastChanges() { sync(); super.broadcastChanges(); }
    @Override public boolean stillValid(Player player) { return grid.stillValid(player); }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        var slot = slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        var stack = slot.getItem();
        var copy = stack.copy();
        if (index < 54 ? !moveItemStackTo(stack, 54, 90, true)
                : !moveItemStackTo(stack, 0, 54, false)) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, stack);
        return copy;
    }
}
