package dev.ic2recharged;

import net.minecraft.core.NonNullList;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

final class FilterMenu extends AbstractContainerMenu {
    private final SimpleContainer samples = new SimpleContainer(9);
    private final DataSlot flags = DataSlot.standalone();
    private final DataSlot locked = DataSlot.standalone();
    private final ItemStack module;

    FilterMenu(int id, Inventory inventory) {
        this(id, inventory, null);
    }

    FilterMenu(int id, Inventory inventory, InteractionHand hand) {
        super(Machine.FILTER_MENU.get(), id);
        module = hand == null ? ItemStack.EMPTY : inventory.player.getItemInHand(hand);
        locked.set(hand == InteractionHand.OFF_HAND ? 40 : inventory.selected);
        addDataSlot(locked);
        addDataSlot(flags);
        flags.set(module.getOrDefault(IC2Port.FILTER_FLAGS.get(), 0));
        var stacks = NonNullList.withSize(9, ItemStack.EMPTY);
        module.getOrDefault(IC2Port.FILTER.get(), ItemContainerContents.EMPTY).copyInto(stacks);
        for (int i = 0; i < 9; i++) {
            samples.setItem(i, stacks.get(i));
            addSlot(new Slot(samples, i, 98 + 18 * (i % 3), 21 + 18 * (i / 3)) {
                @Override public boolean mayPlace(ItemStack stack) { return false; }
                @Override public boolean mayPickup(Player player) { return false; }
                @Override public ItemStack remove(int count) { return ItemStack.EMPTY; }
            });
        }
        for (int i = 0; i < 36; i++) {
            int index = (i + 9) % 36;
            addSlot(new Slot(inventory, index, 8 + 18 * (i % 9), i < 27 ? 84 + 18 * (i / 9) : 142) {
                @Override public boolean mayPlace(ItemStack stack) { return index != locked.get(); }
                @Override public boolean mayPickup(Player player) { return index != locked.get(); }
            });
        }
    }

    boolean enabled(int id) { return (flags.get() & (1 << id)) != 0; }

    @Override public boolean stillValid(Player player) {
        return player.level().isClientSide || !module.isEmpty() && player.getInventory().getItem(locked.get()) == module;
    }

    @Override public boolean clickMenuButton(Player player, int id) {
        if (id < 0 || id > 1 || !stillValid(player)) return false;
        flags.set(flags.get() ^ (1 << id));
        if (!player.level().isClientSide) {
            if (flags.get() == 0) module.remove(IC2Port.FILTER_FLAGS.get());
            else module.set(IC2Port.FILTER_FLAGS.get(), flags.get());
            player.getInventory().setChanged();
        }
        return true;
    }

    @Override public void clicked(int index, int button, ClickType type, Player player) {
        if (!stillValid(player) || type == ClickType.SWAP && button == locked.get()) return;
        if (index >= 0 && index < 9) {
            if (type != ClickType.PICKUP || button < 0 || button > 1) return;
            samples.setItem(index, getCarried().copyWithCount(1));
            if (!player.level().isClientSide) {
                if (samples.isEmpty()) module.remove(IC2Port.FILTER.get());
                else module.set(IC2Port.FILTER.get(), ItemContainerContents.fromItems(samples.getItems()));
                player.getInventory().setChanged();
            }
            return;
        }
        if (index >= 9 && index < slots.size() && getSlot(index).getContainerSlot() == locked.get()) return;
        super.clicked(index, button, type, player);
    }

    @Override public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return slot.index >= 9 && slot.getContainerSlot() != locked.get();
    }

    @Override public ItemStack quickMoveStack(Player player, int index) { return ItemStack.EMPTY; }

    // Only direct comparison is exposed by the Experimental GUI without the INDEV property.
    static boolean matches(ItemStack module, ItemStack candidate) {
        var filters = module.getOrDefault(IC2Port.FILTER.get(), ItemContainerContents.EMPTY);
        int flags = module.getOrDefault(IC2Port.FILTER_FLAGS.get(), 0);
        if ((flags & 2) != 0 && !(candidate.getItem() instanceof ElectricItem)) return false;
        for (var sample : filters.nonEmptyItems()) {
            // IC2 used one fluid cell item with its contents stored separately from metadata.
            if (!sample.is(candidate.getItem()) && !(isCell(sample) && isCell(candidate))) {
                if (flags != 0 || !FilterFamilies.same(sample, candidate)) continue;
            }
            if ((flags & 1) != 0 && metadata(candidate) != metadata(sample)) continue;
            if ((flags & 2) != 0 && Math.abs(candidate.getOrDefault(IC2Port.EU.get(), 0.0)
                    - sample.getOrDefault(IC2Port.EU.get(), 0.0)) >= 1.0E-5) continue;
            return true;
        }
        return false;
    }

    private static boolean isCell(ItemStack stack) {
        return stack.is(Materials.CELL.get()) || stack.is(Materials.FILLED_CELL.get());
    }

    private static int metadata(ItemStack stack) {
        return stack.getItem() instanceof ElectricItem battery ? battery.legacyDamage(stack) : stack.getDamageValue();
    }
}
