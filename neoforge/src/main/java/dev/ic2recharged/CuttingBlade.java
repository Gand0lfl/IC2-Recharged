package dev.ic2recharged;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;

final class CuttingBlade extends Item {
    final int hardness;

    CuttingBlade(String id) {
        super(new Item.Properties());
        hardness = switch (id) {
            case "iron_block_cutting_blade" -> 3;
            case "steel_block_cutting_blade" -> 6;
            case "diamond_block_cutting_blade" -> 9;
            default -> throw new IllegalArgumentException(id);
        };
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("gui.ic2recharged.hardness", hardness));
    }
}
