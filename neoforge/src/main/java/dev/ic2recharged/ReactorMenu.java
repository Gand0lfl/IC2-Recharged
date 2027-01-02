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
    private final SimpleContainerData data = new SimpleContainerData(12);
    final boolean port;

    ReactorMenu(int id, Inventory player) { this(id, player, new SimpleContainer(58)); }

    ReactorMenu(int id, Inventory player, Container grid) {
        super((grid.getContainerSize() == 1 ? Machine.PORT_MENU : Machine.REACTOR_MENU).get(), id);
        port = grid.getContainerSize() == 1;
        this.grid = grid;
        sync();
        addDataSlots(data);
        if (port) {
            addSlot(new Slot(grid, 0, 80, 43) {
                @Override public boolean mayPlace(ItemStack stack) {
                    return stack.getItem() instanceof TransferUpgrade upgrade && upgrade.acceptsMachine(Machine.REACTOR_FLUID_PORT);
                }
            });
        } else addCoreSlots();
        for (int i = 0; i < 36; i++)
            addSlot(new Slot(player, (i + 9) % 36, (port ? 8 : 26) + i % 9 * 18,
                    (port ? 84 : 161) + (i < 27 ? i / 9 * 18 : 58)));
    }

    static boolean accepts(ItemStack stack, boolean fluid) {
        return stack.getItem() instanceof ReactorPart p
                && (!fluid || p.type != ReactorPart.Type.STORAGE || ReactorPart.wear(stack) == 0);
    }

    private void addCoreSlots() {
        for (int i = 0; i < 54; i++) {
            addSlot(new Slot(grid, i, 26 + 18 * (i % 9), 25 + 18 * (i / 9)) {
                @Override public boolean isActive() { return getContainerSlot() % 9 < columns(); }
                @Override public boolean mayPlace(ItemStack stack) {
                    return isActive() && accepts(stack, fluid());
                }
                @Override public boolean mayPickup(Player player) { return isActive(); }
                @Override public int getMaxStackSize() { return 1; }
            });
        }
        for (int i = 54; i < 58; i++) {
            addSlot(new Slot(grid, i, i % 2 == 0 ? 8 : 188, i < 56 ? 25 : 115) {
                @Override public boolean isActive() { return fluid(); }
                @Override public boolean mayPickup(Player player) { return isActive(); }
                @Override public boolean mayPlace(ItemStack stack) {
                    return isActive() && ReactorCooling.accepts(getContainerSlot(), stack);
                }
            });
        }
    }

    private void sync() {
        if (!port && grid instanceof MachineEntity be) {
            data.set(0, be.reactor.width());
            data.set(1, be.heat & 65535);
            data.set(2, be.heat >>> 16);
            data.set(3, be.reactor.maxHeat & 65535);
            data.set(4, be.reactor.maxHeat >>> 16);
            var cooling = be.reactor.cooling;
            int value = cooling.active ? cooling.hu : Math.round(be.reactor.output * 5);
            data.set(5, value & 65535);
            data.set(6, value >>> 16);
            data.set(7, cooling.active ? 1 : 0);
            for (int i = 0; i < 2; i++) {
                var fluid = cooling.getFluidInTank(i);
                data.set(8+i, fluid.getAmount());
                data.set(10+i, net.minecraft.core.registries.BuiltInRegistries.FLUID.getId(fluid.getFluid()));
            }
        }
    }

    int columns() { return data.get(0); }
    int output() { return (data.get(5) & 65535) + (data.get(6) << 16); }
    boolean fluid() { return data.get(7) != 0; }
    net.neoforged.neoforge.fluids.FluidStack tank(int i) {
        return new net.neoforged.neoforge.fluids.FluidStack(
                net.minecraft.core.registries.BuiltInRegistries.FLUID.byId(data.get(10+i) & 65535), data.get(8+i));
    }
    private int heat() { return (data.get(1) & 65535) + (data.get(2) << 16); }
    private int capacity() { return (data.get(3) & 65535) + (data.get(4) << 16); }
    double fraction() { return heat() / (double) Math.max(1, capacity()); }
    int stripes() { return Math.min(160, heat() * 160 / Math.max(1, capacity() / 100 * 85)); }

    @Override public void broadcastChanges() { sync(); super.broadcastChanges(); }
    @Override public boolean stillValid(Player player) { return grid.stillValid(player); }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        var slot = slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        var stack = slot.getItem();
        var copy = stack.copy();
        int end = grid.getContainerSize();
        if (index < end ? !moveItemStackTo(stack, end, end + 36, true)
                : !moveItemStackTo(stack, 0, end, false)) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, stack);
        return copy;
    }
}
