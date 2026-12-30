package dev.ic2recharged;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;

final class TankItem extends BlockItem {
    private final Machine kind;
    TankItem(Machine kind) {
        super(kind.block.get(), new Item.Properties());
        this.kind = kind;
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        var fluid = stack.get(IC2Port.FLUID.get());
        lines.add(Component.translatable("ic2recharged.pipe.capacity", kind.volume()));
        if (fluid == null || fluid.getAmount() == 0) lines.add(Component.translatable("ic2recharged.tank.empty"));
        else {
            var stored = fluid.copy();
            lines.add(stored.getHoverName().copy().append(" " + fluid.getAmount() + " mB"));
            lines.add(Component.translatable(stored.getFluidType().isLighterThanAir() ? "ic2recharged.tank.gas" : "ic2recharged.tank.liquid"));
        }
    }
}
