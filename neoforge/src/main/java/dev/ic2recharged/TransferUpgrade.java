package dev.ic2recharged;

import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;

final class TransferUpgrade extends Item {
    // StackUtil$1 compares every pair of ordinary inventories as -1, reversing EnumFacing order.
    static final Direction[] ORDER = {Direction.EAST, Direction.WEST, Direction.SOUTH,
            Direction.NORTH, Direction.UP, Direction.DOWN};
    private static final Direction[] FLUID_ORDER = Direction.values();
    private final boolean pulling, advanced, fluid;

    TransferUpgrade(boolean pulling) {
        this(pulling, false, false);
    }

    TransferUpgrade(boolean pulling, boolean advanced, boolean fluid) {
        super(new Properties());
        this.pulling = pulling;
        this.advanced = advanced;
        this.fluid = fluid;
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (!advanced) return InteractionResultHolder.pass(stack);
        if (!level.isClientSide) player.openMenu(new SimpleMenuProvider(
                (id, inventory, owner) -> new FilterMenu(id, inventory, hand), stack.getHoverName()));
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    boolean acceptsMachine(Machine machine) {
        if (machine == Machine.TANK || machine == Machine.REACTOR_FLUID_PORT) return fluid;
        if (machine == Machine.STEAM_KINETIC_GENERATOR) return fluid || pulling;
        if (machine == Machine.LIQUID_HEAT_EXCHANGER || machine == Machine.STIRLING_KINETIC_GENERATOR || machine == Machine.CONDENSER) return true;
        if (machine == Machine.ELECTROLYZER) return fluid && pulling;
        if (machine == Machine.FLUID_BOTTLER || machine == Machine.FERMENTER) return true;
        if (machine == Machine.PUMP || machine == Machine.SOLAR_DISTILLER) return !fluid || !pulling;
        if (machine.logistics()) return !fluid && (machine == Machine.ITEM_BUFFER_2 || machine == Machine.ITEM_BUFFER && !pulling);
        return fluid ? machine == Machine.CANNER || pulling && (machine == Machine.ORE_WASHING_PLANT
                || machine == Machine.BLAST_FURNACE) : supported(machine);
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
        return !machine.logistics() && (machine.specialFurnace() || machine.electric() && !machine.heatPort());
    }

    static void tick(MachineEntity machine) {
        if (!supported(machine.machine)) return;
        tickSlots(machine, machine.machine.specialFurnace() ? 5 : 3, 7);
    }

    static void tickSlots(MachineEntity machine, int start, int end) {
        for (int i = start; i < end; i++) {
            var stack = machine.getItem(i);
            if (!(stack.getItem() instanceof TransferUpgrade upgrade) || !upgrade.acceptsMachine(machine.machine)) continue;
            var filter = upgrade.advanced ? stack : ItemStack.EMPTY;
            int selected = side(stack);
            int limit = 1 << (2 * Math.min(4, stack.getCount() - 1));
            var level = machine.getLevel();
            var pos = machine.getBlockPos();
            for (var dir : upgrade.fluid ? FLUID_ORDER : ORDER) {
                if (selected != 0 && selected != dir.get3DDataValue() + 1) continue;
                var neighbor = pos.relative(dir);
                if (!level.hasChunkAt(neighbor)) continue;
                if (upgrade.fluid) {
                    var other = level.getCapability(Capabilities.FluidHandler.BLOCK, neighbor, dir.getOpposite());
                    if (other == null) continue;
                    var own = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, dir);
                    if (own == null || own == other) continue;
                    if (upgrade.pulling) transferFluid(other, own, limit * 50);
                    else transferFluid(own, other, limit * 50);
                    continue;
                }
                var other = level.getCapability(Capabilities.ItemHandler.BLOCK, neighbor, dir.getOpposite());
                if (other == null) continue;
                var own = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, dir);
                if (own == null || own == other) continue;
                if (upgrade.pulling) transfer(machine, other, own, limit, filter);
                else transfer(machine, own, other, limit, filter);
            }
        }
    }

    // LiquidUtil.transfer repeats both simulations if only part of the batch fits.
    static void transferFluid(IFluidHandler source, IFluidHandler target, int limit) {
        while (limit > 0) {
            var preview = source.drain(limit, SIMULATE);
            if (preview.isEmpty() || preview.getAmount() > limit) return;
            int accepted = target.fill(preview.copy(), SIMULATE);
            if (accepted <= 0 || accepted > preview.getAmount()) return;
            if (accepted != preview.getAmount()) {
                limit = accepted;
                continue;
            }
            var drained = source.drain(accepted, EXECUTE);
            if (drained.getAmount() != accepted || target.fill(drained, EXECUTE) != accepted)
                throw new IllegalStateException("Fluid handler changed its transfer amount after simulation");
            return;
        }
    }

    private static void transfer(MachineEntity machine, IItemHandler source, IItemHandler target, int remaining,
                                 ItemStack filter) {
        for (int i = 0; i < source.getSlots() && remaining > 0; i++) {
            var available = source.extractItem(i, remaining, true);
            if (available.isEmpty() || !filter.isEmpty() && !FilterMenu.matches(filter, available)) continue;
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
