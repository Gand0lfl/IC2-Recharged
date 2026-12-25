package dev.ic2recharged;

import java.util.*;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.StackedContents;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;

final class Workbench {
    static final int[] INSERT = IntStream.range(9, 31).toArray();
    private final Container inv;
    private final Player player;
    private final Grid[] grids = {new Grid(0, 3, 3), new Grid(27, 2, 1), new Grid(29, 2, 1)};

    static void installTools(Container inv, ItemStack block) {
        if (block.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).contains("PLACED")) return;
        inv.setItem(27, new ItemStack(Canning.item("forge_hammer")));
        inv.setItem(29, new ItemStack(Canning.item("cutter")));
    }

    static MachineEntity neighbour(MachineEntity be, int i) {
        var pos = be.getBlockPos().relative(Direction.from3DDataValue((i + 1) % 6));
        return be.getLevel().getBlockEntity(pos) instanceof MachineEntity machine ? machine : null;
    }

    static boolean accepts(Container inv, Level level, int index, ItemStack stack) {
        if (index < 27) return true;
        if (index == 27 || index == 29) return stack.is(Canning.item(index == 27 ? "forge_hammer" : "cutter"));
        var pair = CraftingInput.of(2, 1, List.of(inv.getItem(index - 1), stack));
        return level != null && level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, pair, level).isPresent();
    }

    Workbench(Container inv, Player player, Consumer<Slot> add) {
        this.inv = inv;
        this.player = player;
        for (int i = 0; i < 31; i++) {
            int index = i;
            int x = i < 9 ? 30 + 18 * (i % 3) : i < 27 ? 8 + 18 * (i % 9)
                    : 7 + 84 * ((i - 27) / 2) + 18 * ((i - 27) % 2);
            int y = i < 9 ? 43 + 18 * (i / 3) : i < 27 ? 106 + 18 * ((i - 9) / 9) : 17;
            add.accept(new Slot(inv, i, x, y) {
                @Override public boolean mayPlace(ItemStack stack) { return accepts(inv, player.level(), index, stack); }
                @Override public void setChanged() {
                    super.setChanged();
                    if (index < 9 || index >= 27) refresh();
                }
            });
        }
        for (var grid : grids) {
            add.accept(new ResultSlot(player, grid, grid.result, 0,
                    grid.start == 0 ? 124 : grid.start == 27 ? 69 : 153, grid.start == 0 ? 61 : 17) {
                @Override public boolean mayPickup(Player p) {
                    var current = grid.product();
                    return !current.isEmpty() && ItemStack.matches(current, getItem());
                }
                @Override public void onTake(Player p, ItemStack stack) {
                    if (grid.start == 0) {
                        for (int i = 9; i < 27; i++) if (!inv.getItem(i).isEmpty()) balance(inv.getItem(i));
                    }
                    super.onTake(p, stack);
                    inv.setChanged();
                    refresh();
                }
            });
        }
        refresh();
    }

    void refresh() {
        for (var grid : grids) grid.result.setItem(0, grid.product());
    }

    // Only occupied matching cells participate. Earlier indices receive the remainder.
    private void balance(ItemStack source) {
        boolean[] used = new boolean[9];
        for (int i = 0; i < 9; i++) {
            var base = inv.getItem(i);
            if (used[i] || base.isEmpty()) continue;
            List<Integer> positions = new ArrayList<>();
            int total = 0;
            for (int j = i; j < 9; j++) {
                if (!ItemStack.isSameItemSameComponents(base, inv.getItem(j))) continue;
                used[j] = true;
                total += inv.getItem(j).getCount();
                positions.add(j);
            }
            if (ItemStack.isSameItemSameComponents(base, source)) {
                int moved = Math.min(source.getCount(), positions.size() * base.getMaxStackSize() - total);
                source.shrink(moved);
                total += moved;
            }
            int left = positions.size();
            for (int pos : positions) {
                int size = Math.ceilDiv(total, left--);
                inv.setItem(pos, base.copyWithCount(size));
                total -= size;
            }
        }
        inv.setChanged();
    }

    void clear() {
        for (int i = 0; i < 9; i++) {
            var stack = inv.getItem(i);
            if (stack.isEmpty()) continue;
            for (int pass = 0; pass < 2; pass++)
                for (int j = 9; j < 27 && !stack.isEmpty(); j++)
                    if (inv.getItem(j).isEmpty() == (pass == 1)) transfer(inv, j, stack);
            if (!stack.isEmpty()) player.getInventory().add(stack);
            if (stack.isEmpty()) inv.setItem(i, ItemStack.EMPTY);
        }
        inv.setChanged();
        refresh();
    }

    private static void transfer(Container target, int index, ItemStack from) {
        var slot = target.getItem(index);
        if (!slot.isEmpty() && !ItemStack.isSameItemSameComponents(from, slot)) return;
        int count = Math.min(from.getCount(), from.getMaxStackSize() - slot.getCount());
        if (count > 0) target.setItem(index, from.copyWithCount(slot.getCount() + count));
        from.shrink(count);
    }

    ItemStack shift(MachineMenu menu, int index, int playerStart) {
        var slot = menu.getSlot(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        var original = slot.getItem().copy();
        boolean output = slot instanceof ResultSlot;
        var stack = output ? original.copy() : slot.getItem();
        if (index >= playerStart) balance(stack);
        List<Slot> targets = new ArrayList<>();
        if (index >= playerStart) {
            for (int i = 9; i < 31; i++) targets.add(menu.getSlot(i));
        } else {
            if (index < 9 || index >= 27) for (int i = 26; i >= 9; i--) targets.add(menu.getSlot(i));
            for (int i = menu.slots.size() - 1; i >= playerStart; i--) targets.add(menu.getSlot(i));
        }
        if (output) {
            int room = 0;
            for (var target : targets) if (!target.hasItem() || ItemStack.isSameItemSameComponents(stack, target.getItem()))
                room += target.getMaxStackSize(stack) - target.getItem().getCount();
            if (room < stack.getCount()) return ItemStack.EMPTY;
        }
        for (int pass = 0; pass < 2 && !stack.isEmpty(); pass++) {
            for (var target : targets) {
                if (stack.isEmpty()) break;
                if (target.hasItem() == (pass == 0) && target.mayPlace(stack))
                    transfer(target.container, target.getContainerSlot(), stack);
            }
        }
        if (stack.getCount() == original.getCount()) return ItemStack.EMPTY;
        if (output) slot.remove(original.getCount());
        else if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
        slot.setChanged();
        slot.onTake(player, original);
        refresh();
        return original;
    }

    private final class Grid implements CraftingContainer {
        final int start, width, height;
        final ResultContainer result = new ResultContainer();
        Grid(int start, int width, int height) {
            this.start = start;
            this.width = width;
            this.height = height;
        }
        ItemStack product() {
            var input = asCraftInput();
            if (input.isEmpty()) return ItemStack.EMPTY;
            var world = player.level();
            var recipe = world.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, world).orElse(null);
            result.setRecipeUsed(recipe);
            return recipe == null ? ItemStack.EMPTY : recipe.value().assemble(input, world.registryAccess());
        }
        public List<ItemStack> getItems() {
            return IntStream.range(0, getContainerSize()).mapToObj(this::getItem).toList();
        }
        public int getWidth() { return width; }
        public int getHeight() { return height; }
        public int getContainerSize() { return width * height; }
        public boolean isEmpty() { return getItems().stream().allMatch(ItemStack::isEmpty); }
        public ItemStack getItem(int i) { return inv.getItem(start + i); }
        public void setItem(int i, ItemStack stack) { inv.setItem(start + i, stack); }
        public ItemStack removeItem(int i, int n) { return inv.removeItem(start + i, n); }
        public ItemStack removeItemNoUpdate(int i) { return inv.removeItemNoUpdate(start + i); }
        public void setChanged() { inv.setChanged(); }
        public boolean stillValid(Player player) { return inv.stillValid(player); }
        public void clearContent() { for (int i = 0; i < getContainerSize(); i++) setItem(i, ItemStack.EMPTY); }
        public void fillStackedContents(StackedContents contents) { getItems().forEach(contents::accountStack); }
    }
}
