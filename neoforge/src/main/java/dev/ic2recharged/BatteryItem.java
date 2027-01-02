package dev.ic2recharged;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;

public final class BatteryItem extends Item implements ElectricItem {
    private final BatterySpec spec;

    BatteryItem(BatterySpec spec) {
        super(new Properties().stacksTo(1));
        this.spec = spec;
    }

    @Override public BatterySpec spec() { return spec; }

    float modelCharge(ItemStack stack) {
        return spec.textureLevel(stored(stack)) / 4.0F;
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
