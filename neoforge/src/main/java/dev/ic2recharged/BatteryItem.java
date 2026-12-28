package dev.ic2recharged;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;

public final class BatteryItem extends Item {
    private final BatterySpec spec;

    BatteryItem(BatterySpec spec) {
        super(new Properties().stacksTo(1));
        this.spec = spec;
    }

    ItemStack full() {
        var stack = new ItemStack(this);
        stack.set(IC2Port.EU.get(), (double) spec.capacity());
        return stack;
    }

    private double stored(ItemStack stack) {
        return stack.getOrDefault(IC2Port.EU.get(), 0.0);
    }

    int legacyDamage(ItemStack stack) {
        return spec.legacyDamage(stored(stack));
    }

    float modelCharge(ItemStack stack) {
        return spec.textureLevel(stored(stack)) / 4.0F;
    }

    double chargeFromPad(ItemStack stack, double amount, int tier) {
        if (tier < spec.tier() || stack.getCount() != 1) return 0;
        double before = stored(stack);
        double moved = Math.clamp(amount, 0, Math.max(0, spec.capacity() - before));
        if (moved > 0) stack.set(IC2Port.EU.get(), before + moved);
        return moved;
    }

    public double transfer(ItemStack stack, double amount, int tier, boolean charge, boolean simulate) {
        if (!stack.is(this) || stack.getCount() != 1) return 0;
        double before = stored(stack);
        double moved = spec.transfer(before, amount, tier, charge);
        if (!simulate && moved > 0) {
            double after = charge ? before + moved : before - moved;
            if (after == 0) stack.remove(IC2Port.EU.get());
            else stack.set(IC2Port.EU.get(), after);
        }
        return moved;
    }

    @Override public boolean isBarVisible(ItemStack stack) { return true; }
    @Override public int getBarWidth(ItemStack stack) {
        return (int) Math.round(13 * stored(stack) / spec.capacity());
    }
    @Override public int getBarColor(ItemStack stack) { return 0x43c58b; }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.literal(stored(stack) + " / " + spec.capacity() + " EU"));
        lines.add(Component.translatable("tooltip.ic2recharged.tier", spec.tier(), spec.rate()));
    }
}
