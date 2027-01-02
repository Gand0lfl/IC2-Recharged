package dev.ic2recharged;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;

interface ElectricItem {
    BatterySpec spec();

    static double eu(ItemStack stack) { return stack.getOrDefault(IC2Port.EU.get(), 0.0); }

    static boolean use(ItemStack stack, double amount) {
        double charge = eu(stack);
        if (charge < amount) return false;
        if (charge == amount) stack.remove(IC2Port.EU.get());
        else stack.set(IC2Port.EU.get(), charge - amount);
        return true;
    }

    static void drain(ItemStack stack, double amount) {
        use(stack, Math.min(eu(stack), amount));
    }

    default void tooltip(ItemStack stack, List<Component> lines) {
        lines.add(Component.literal((int) stored(stack) + " / " + spec().capacity() + " EU"));
        lines.add(Component.translatable("tooltip.ic2recharged.tier", spec().tier(), spec().rate()));
    }

    default ItemStack full() {
        var stack = new ItemStack((Item) this);
        stack.set(IC2Port.EU.get(), (double) spec().capacity());
        return stack;
    }

    default double stored(ItemStack stack) {
        return stack.getOrDefault(IC2Port.EU.get(), 0.0);
    }

    default int legacyDamage(ItemStack stack) {
        return spec().legacyDamage(stored(stack));
    }

    default double chargeFromPad(ItemStack stack, double amount, int tier) {
        if (tier < spec().tier() || stack.getCount() != 1) return 0;
        double before = stored(stack);
        double moved = Math.clamp(amount, 0, Math.max(0, spec().capacity() - before));
        if (moved > 0) stack.set(IC2Port.EU.get(), before + moved);
        return moved;
    }

    default double transfer(ItemStack stack, double amount, int tier, boolean charge, boolean simulate) {
        if (!charge && !(this instanceof BatteryItem)) return 0;
        if (!stack.is((Item) this) || stack.getCount() != 1) return 0;
        double before = stored(stack);
        double moved = spec().transfer(before, amount, tier, charge);
        if (!simulate && moved > 0) {
            double after = charge ? before + moved : before - moved;
            if (after == 0) stack.remove(IC2Port.EU.get());
            else stack.set(IC2Port.EU.get(), after);
        }
        return moved;
    }
}
