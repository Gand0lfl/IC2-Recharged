package dev.ic2recharged;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;

final class ThermalMachines {
    static boolean tick(MachineEntity be) {
        int previous = be.heat;
        boolean active = switch (be.machine) {
            case INDUCTION_FURNACE -> induction(be);
            case BLAST_FURNACE -> blast(be);
            case ELECTRIC_HEAT_GENERATOR -> heater(be);
            default -> throw new IllegalArgumentException(be.machine.id);
        };
        if (previous != be.heat) be.setChanged();
        return active;
    }

    private static boolean smelt(MachineEntity be, int input, int output, boolean execute) {
        var stack = be.getItem(input);
        if (stack.isEmpty()) return false;
        var world = be.getLevel();
        var probe = new SingleRecipeInput(stack);
        var match = world.getRecipeManager().getRecipeFor(RecipeType.SMELTING, probe, world);
        if (match.isEmpty()) return false;
        var product = match.get().value().assemble(probe, world.registryAccess());
        var slot = be.getItem(output);
        if (product.isEmpty() || !slot.isEmpty() && (!ItemStack.isSameItemSameComponents(slot, product)
                || slot.getCount() + product.getCount() > slot.getMaxStackSize())) return false;
        if (execute) {
            if (slot.isEmpty()) be.setItem(output, product);
            else slot.grow(product.getCount());
            stack.shrink(1);
        }
        return true;
    }

    // TileEntityInduction completes both channels before heating the next batch.
    private static boolean induction(MachineEntity be) {
        boolean active = be.heat != 0 && be.getBlockState().getValue(MachineBlock.LIT);
        boolean finished = be.progress >= 4000;
        if (finished) {
            smelt(be, 0, 2, true);
            smelt(be, 3, 4, true);
            be.progress = 0;
            active = false;
        }
        boolean ready = smelt(be, 0, 2, false) || smelt(be, 3, 4, false);
        if ((ready || be.redstoneInput()) && be.energy >= 1) {
            be.energy--;
            if (be.heat < 10000) be.heat++;
            active = true;
        } else be.heat -= Math.min(be.heat, 4);

        if (active && be.progress != 0) {
            if (!ready || be.energy < 15) {
                if (!ready) be.progress = 0;
                active = false;
                sound(be, 1);
            }
        } else if (ready) {
            if (be.energy >= 15) {
                active = true;
                sound(be, 0);
            }
        } else {
            if (finished) sound(be, 3);
            be.progress = 0;
        }
        if (active && ready) {
            be.progress += be.heat / 30;
            if (be.energy >= 15) be.energy -= 15;
        }
        return active;
    }

    private static void sound(MachineEntity be, int event) {
        be.getLevel().blockEvent(be.getBlockPos(), be.getBlockState().getBlock(), event, 0);
    }

    static int bandwidth(MachineEntity be) {
        int limit = 0;
        for (int i = 0; i < 11; i++) if (i != 1 && !be.getItem(i).isEmpty()) limit += 10;
        return limit;
    }

    private static boolean heater(MachineEntity be) {
        int room = bandwidth(be) - be.heat;
        if (room > 0) {
            int amount = Math.min(room, (int) be.energy);
            be.heating = amount > 0;
            be.energy -= amount;
            be.heat += amount;
        }
        return be.heating;
    }

    private static int drawHeat(MachineEntity be) {
        if (be.heat > 50000 || be.getItem(0).isEmpty() && be.progress < 1 && !be.redstoneInput()) return 0;
        var face = HeatPortBlock.port(be.getBlockState());
        if (be.getLevel().getBlockEntity(be.getBlockPos().relative(face)) instanceof MachineEntity source
                && source.machine == Machine.ELECTRIC_HEAT_GENERATOR
                && HeatPortBlock.port(source.getBlockState()) == face.getOpposite()) {
            source.transmitted = Math.min(source.heat, 50100 - be.heat);
            source.heat -= source.transmitted;
            if (source.transmitted > 0) source.setChanged();
            return source.transmitted;
        }
        return 0;
    }

    private static boolean blast(MachineEntity be) {
        int gain = drawHeat(be);
        be.heat += gain == 0 ? -Math.min(be.heat, 1) : gain;
        var batch = OreProcessing.prepare(be);
        boolean active = batch != null && be.heat >= 50000;
        if (active) {
            int air = batch.recipe().requirement;
            if (be.tank.getFluidAmount() >= air) {
                be.progress++;
                be.tank.consume(air);
            }
            be.duration = batch.recipe().duration;
            if (be.progress >= be.duration) {
                be.getItem(0).shrink(batch.recipe().count);
                be.setItem(2, batch.outputs()[0]);
                be.setItem(3, batch.outputs()[1]);
                be.progress = 0;
            }
        } else if (batch == null) be.progress = 0;
        be.tank.emptyContainer();
        return active;
    }
}
