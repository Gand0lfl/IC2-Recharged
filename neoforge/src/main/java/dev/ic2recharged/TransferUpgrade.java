package dev.ic2recharged;

import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;

final class TransferUpgrade extends Item {
    // StackUtil$1 compares every pair of ordinary inventories as -1, reversing EnumFacing order.
    private static final Direction[] ORDER = {Direction.EAST, Direction.WEST, Direction.SOUTH,
            Direction.NORTH, Direction.UP, Direction.DOWN};
    private final boolean pulling;

    TransferUpgrade(boolean pulling) {
        super(new Properties());
        this.pulling = pulling;
    }

    static int side(ItemStack stack) {
        return stack.getOrDefault(IC2Port.TRANSFER_SIDE.get(), 0);
    }

    private Component description(ItemStack stack) {
        int value = side(stack);
        String name = value == 0 ? "any" : Direction.from3DDataValue(value - 1).getName();
        return Component.translatable(getDescriptionId() + ".tooltip", Component.translatable("ic2recharged.side." + name));
    }

    @Override public InteractionResult useOn(UseOnContext context) {
        var stack = context.getItemInHand();
        int value = context.getClickedFace().get3DDataValue() + 1;
        if (side(stack) == value) stack.remove(IC2Port.TRANSFER_SIDE.get());
        else stack.set(IC2Port.TRANSFER_SIDE.get(), value);
        if (context.getLevel().isClientSide && context.getPlayer() != null)
            context.getPlayer().displayClientMessage(description(stack), false);
        return InteractionResult.SUCCESS;
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(description(stack));
    }

    static boolean supported(Machine machine) {
        return machine.specialFurnace() || machine.electric() && !machine.heatPort();
    }

    static void tick(MachineEntity machine) {
        if (!supported(machine.machine)) return;
        for (int i = machine.machine.specialFurnace() ? 5 : 3; i < 7; i++) {
            var stack = machine.getItem(i);
            if (!(stack.getItem() instanceof TransferUpgrade upgrade)) continue;
            int selected = side(stack);
            int limit = 1 << (2 * Math.min(4, stack.getCount() - 1));
            var level = machine.getLevel();
            var pos = machine.getBlockPos();
            for (var dir : ORDER) {
                if (selected != 0 && selected != dir.get3DDataValue() + 1) continue;
                var neighbor = pos.relative(dir);
                if (!level.hasChunkAt(neighbor)) continue;
                var other = level.getCapability(Capabilities.ItemHandler.BLOCK, neighbor, dir.getOpposite());
                if (other == null) continue;
                var own = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, dir);
                if (own == null || own == other) continue;
                if (upgrade.pulling) transfer(machine, other, own, limit);
                else transfer(machine, own, other, limit);
            }
        }
    }

    private static void transfer(MachineEntity machine, IItemHandler source, IItemHandler target, int remaining) {
        for (int i = 0; i < source.getSlots() && remaining > 0; i++) {
            var available = source.extractItem(i, remaining, true);
            if (available.isEmpty()) continue;
            // StackUtil.insert fills matching stacks before opening new slots.
            for (int pass = 0; pass < 2 && !available.isEmpty(); pass++) {
                for (int j = 0; j < target.getSlots() && !available.isEmpty(); j++) {
                    var existing = target.getStackInSlot(j);
                    if (pass == 0 ? !ItemStack.isSameItemSameComponents(existing, available) : !existing.isEmpty()) continue;
                    int count = available.getCount() - target.insertItem(j, available, true).getCount();
                    if (count <= 0) continue;
                    var extracted = source.extractItem(i, count, false);
                    if (extracted.isEmpty()) break;
                    var rejected = target.insertItem(j, extracted, false);
                    int moved = extracted.getCount() - rejected.getCount();
                    if (!rejected.isEmpty()) {
                        var leftover = source.insertItem(i, rejected, false);
                        var pos = machine.getBlockPos();
                        if (!leftover.isEmpty()) net.minecraft.world.Containers.dropItemStack(
                                machine.getLevel(), pos.getX(), pos.getY(), pos.getZ(), leftover);
                        return;
                    }
                    remaining -= moved;
                    if (remaining == 0) return;
                    available = source.extractItem(i, remaining, true);
                }
            }
        }
    }
}
