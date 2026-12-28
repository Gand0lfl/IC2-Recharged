package dev.ic2recharged;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;

final class BatchCrafter {
    static final int[] PORTS = {0, 7, 8, 9, 10, 11, 12, 13, 14, 2, 15, 16, 17, 18, 19, 20, 21, 22, 23};
    static final int GHOST_START = 24, PREVIEW = 33;
    static boolean ingredient(int slot) { return slot == 0 || slot >= 7 && slot <= 14; }
    static int input(int cell) { return cell == 0 ? 0 : cell + 6; }

    // Only the first nine entries are persisted. None belong to the droppable inventory.
    final SimpleContainer grid = new SimpleContainer(10);
    private final boolean assembly;
    private RecipeHolder<CraftingRecipe> recipe;
    private RecipeHolder<AssemblyRecipe> uu;
    private boolean dirty = true, rebalance = true, canCraft;
    private final NonNullList<ItemStack> previous = NonNullList.withSize(9, ItemStack.EMPTY);

    BatchCrafter(Machine machine) {
        assembly = machine == Machine.UU_ASSEMBLY_BENCH;
        grid.addListener(c -> dirty = rebalance = true);
    }

    void save(CompoundTag tag, HolderLookup.Provider registry) {
        var items = NonNullList.withSize(9, ItemStack.EMPTY);
        for (int i = 0; i < 9; i++) items.set(i, grid.getItem(i));
        tag.put("grid", ContainerHelper.saveAllItems(new CompoundTag(), items, registry));
    }

    void load(CompoundTag tag, HolderLookup.Provider registry) {
        var items = NonNullList.withSize(9, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag.getCompound("grid"), items, registry);
        for (int i = 0; i < 9; i++) grid.setItem(i, items.get(i));
        recipe = null;
        uu = null;
        dirty = true;
    }

    private List<ItemStack> template() {
        var stacks = new ArrayList<ItemStack>(9);
        for (int i = 0; i < 9; i++) stacks.add(grid.getItem(i));
        return stacks;
    }

    private void resolve(Level world) {
        var manager = world.getRecipeManager();
        if (!dirty) {
            RecipeHolder<?> current = assembly ? uu : recipe;
            if (current == null || manager.byKey(current.id()).orElse(null) == current) return;
        }
        var pattern = template();
        ItemStack result;
        if (assembly) {
            var input = new AssemblyRecipe.Grid(pattern);
            uu = manager.getRecipeFor(Machine.ASSEMBLY.get(), input, world).orElse(null);
            result = uu == null ? ItemStack.EMPTY : uu.value().assemble(input, world.registryAccess());
        } else {
            var input = CraftingInput.of(3, 3, pattern);
            if (recipe == null || manager.byKey(recipe.id()).orElse(null) != recipe || !recipe.value().matches(input, world))
                recipe = manager.getRecipeFor(RecipeType.CRAFTING, input, world).orElse(null);
            result = recipe == null ? ItemStack.EMPTY : recipe.value().assemble(input, world.registryAccess());
        }
        grid.setItem(9, result);
        dirty = false;
    }

    // IC2 probes the selected recipe with one substituted ingredient, including tag alternatives.
    boolean accepts(Level world, int slot, ItemStack stack) {
        if (world == null || stack.isEmpty() || !ingredient(slot)) return false;
        int cell = slot == 0 ? 0 : slot - 6;
        if (grid.getItem(cell).isEmpty()) return false;
        resolve(world);
        if (assembly) return uu != null && stack.is(Canning.item("matter"));
        if (recipe == null) return false;
        var probe = template();
        probe.set(cell, stack);
        return recipe.value().matches(CraftingInput.of(3, 3, probe), world);
    }

    // StackUtil.balanceStacks groups identical stacks, visiting occupied groups before shift-click input.
    void balance(Level world, Container inv, ItemStack extra) {
        boolean[] used = new boolean[9];
        for (int i = 0; i <= 9; i++) {
            if (i < 9 && used[i]) continue;
            var base = i == 9 ? extra : inv.getItem(input(i));
            if (base.isEmpty()) continue;
            int[] targets = new int[9];
            int count = 0, total = 0;
            for (int j = 0; j < 9; j++) {
                if (used[j]) continue;
                var stack = inv.getItem(input(j));
                if (!stack.isEmpty() && !ItemStack.isSameItemSameComponents(stack, base)) continue;
                if (!accepts(world, input(j), base)) continue;
                used[j] = true;
                targets[count++] = input(j);
                total += stack.getCount();
            }
            if (count == 0) continue;
            var sample = base.copyWithCount(1);
            if (ItemStack.isSameItemSameComponents(extra, base)) {
                int moved = Math.min(extra.getCount(), count * base.getMaxStackSize() - total);
                extra.shrink(moved);
                total += moved;
            }
            for (int j = 0; j < count; j++) {
                int size = Math.ceilDiv(total, count - j);
                if (inv.getItem(targets[j]).getCount() != size) inv.setItem(targets[j], sample.copyWithCount(size));
                total -= size;
            }
        }
    }

    private static boolean fits(ItemStack slot, ItemStack stack) {
        return slot.isEmpty() || ItemStack.isSameItemSameComponents(slot, stack)
                && slot.getCount() + stack.getCount() <= slot.getMaxStackSize();
    }

    private void returnItem(MachineEntity be, int slot, ItemStack stack) {
        if (stack.isEmpty()) return;
        var old = be.getItem(slot);
        if (old.isEmpty() && accepts(be.getLevel(), slot, stack)) {
            be.setItem(slot, stack);
            return;
        }
        if (!old.isEmpty() && fits(old, stack)) {
            old.grow(stack.getCount());
            return;
        }
        for (int pass = 0; pass < 2; pass++) for (int i = 15; i < 24; i++) {
            var dest = be.getItem(i);
            if (dest.isEmpty() != (pass == 1) || !fits(dest, stack)) continue;
            if (dest.isEmpty()) be.setItem(i, stack);
            else dest.grow(stack.getCount());
            return;
        }
        var pos = be.getBlockPos();
        Containers.dropItemStack(be.getLevel(), pos.getX(), pos.getY(), pos.getZ(), stack);
    }

    private void craft(MachineEntity be, ItemStack product) {
        if (be.getItem(2).isEmpty()) be.setItem(2, product.copy());
        else be.getItem(2).grow(product.getCount());
        var real = NonNullList.withSize(9, ItemStack.EMPTY);
        for (int i = 0; i < 9; i++) if (!grid.getItem(i).isEmpty()) real.set(i, be.getItem(input(i)));
        var positioned = CraftingInput.ofPositioned(3, 3, real);
        var input = positioned.input();
        var remains = assembly || input.isEmpty() ? List.<ItemStack>of() : recipe.value().getRemainingItems(input);
        for (int i = 0; i < 9; i++) if (!real.get(i).isEmpty()) real.get(i).shrink(1);
        for (int i = 0; i < remains.size(); i++) {
            int cell = (positioned.top() + i / input.width()) * 3 + positioned.left() + i % input.width();
            returnItem(be, input(cell), remains.get(i));
        }
    }

    boolean tick(MachineEntity be) {
        var level = be.getLevel();
        resolve(level);
        boolean changed = rebalance;
        var product = grid.getItem(9);
        if (product.isEmpty()) {
            be.progress = 0;
            return false;
        }
        for (int i = 0; i < 9; i++) changed |= !ItemStack.matches(previous.get(i), be.getItem(input(i)));
        if (changed) {
            balance(level, be, ItemStack.EMPTY);
            rebalance = false;
            canCraft = true;
            for (int i = 0; i < 9; i++) {
                var stack = be.getItem(input(i));
                previous.set(i, stack.copy());
                if (!grid.getItem(i).isEmpty() && !accepts(level, input(i), stack)) canCraft = false;
            }
        }
        if (!canCraft || be.energy < be.rates.demand() || !fits(be.getItem(2), product)) return false;
        be.energy -= be.rates.demand();
        if (++be.progress >= be.rates.ticks()) {
            // Experimental checks ingredients once per tick, then only tests output space.
            for (int i = 0; i < be.rates.operations() && fits(be.getItem(2), product); i++) {
                craft(be, product);
            }
            be.progress = 0;
        }
        return true;
    }
}
