package dev.ic2recharged;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.SingleRecipeInput;

final class OreProcessing {
    private static final int[] BLAST_OUTPUTS = {2, 3};
    private static final int[] OUTPUTS = {MachineEntity.OUTPUT, 7, 8};

    record Batch(MachineRecipe recipe, ItemStack[] outputs) {}

    // InvSlotOutput tries matching stacks first, then free slots, in recipe order.
    private static boolean add(ItemStack[] slots, ItemStack product) {
        int left = product.getCount();
        for (var slot : slots) {
            if (!ItemStack.isSameItemSameComponents(slot, product)) continue;
            int moved = Math.min(left, slot.getMaxStackSize() - slot.getCount());
            slot.grow(moved);
            left -= moved;
            if (left == 0) return true;
        }
        for (int i = 0; i < slots.length; i++) {
            if (slots[i].isEmpty()) {
                slots[i] = product.copyWithCount(left);
                return true;
            }
        }
        return false;
    }

    static Batch prepare(MachineEntity be) {
        if (be.getItem(0).isEmpty()) return null;
        var level = be.getLevel();
        var input = new SingleRecipeInput(be.getItem(0));
        var match = level.getRecipeManager().getRecipeFor(be.machine.recipes(0), input, level);
        if (match.isEmpty()) return null;
        var recipe = match.get().value();
        int[] slots = be.machine == Machine.BLAST_FURNACE ? BLAST_OUTPUTS : OUTPUTS;
        var outputs = new ItemStack[slots.length];
        for (int i = 0; i < slots.length; i++) outputs[i] = be.getItem(slots[i]).copy();
        if (!add(outputs, recipe.getResultItem(level.registryAccess()))) return null;
        for (var extra : recipe.byproducts) if (!add(outputs, extra)) return null;
        return new Batch(recipe, outputs);
    }

    private static boolean ready(MachineEntity be, Batch batch) {
        return batch != null && (be.tank == null ? be.heat : be.tank.getFluidAmount()) >= batch.recipe.requirement;
    }

    static boolean tick(MachineEntity be) {
        var batch = prepare(be);
        boolean active = false;
        if (!ready(be, batch)) be.progress = 0;
        else if (be.energy >= be.rates.demand()) {
            active = true;
            be.energy -= be.rates.demand();
            if (++be.progress >= be.rates.ticks()) {
                be.progress = 0;
                for (int i = 0; i < be.rates.operations() && ready(be, batch); i++) {
                    be.getItem(0).shrink(batch.recipe.count);
                    for (int j = 0; j < OUTPUTS.length; j++) be.setItem(OUTPUTS[j], batch.outputs[j]);
                    if (be.tank != null) be.tank.consume(batch.recipe.requirement);
                    batch = prepare(be);
                }
            }
        }
        if (be.tank != null) be.tank.emptyContainer();
        else updateHeat(be, batch);
        return active;
    }

    // TileEntityCentrifuge heats after processing, including at the exact set point.
    private static void updateHeat(MachineEntity be, Batch batch) {
        int requested = Short.MIN_VALUE;
        if (be.energy >= 1) {
            boolean powered = be.redstoneInput();
            if (batch != null && !powered) {
                requested = be.workHeat = Math.min(5000, batch.recipe.requirement);
                be.heat = Math.min(be.heat, requested);
            } else if (powered && be.heat <= 5000) {
                requested = be.workHeat = 5000;
            }
        }
        if (be.heat - 1 < requested) {
            be.energy--;
            be.heat++;
        } else if (be.heat > 0) {
            be.heat--;
            be.setChanged();
        }
    }
}
