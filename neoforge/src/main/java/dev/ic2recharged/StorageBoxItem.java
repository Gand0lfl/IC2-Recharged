package dev.ic2recharged;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;

final class StorageBoxItem extends BlockItem {
    private final Machine kind;

    StorageBoxItem(Machine kind) {
        super(kind.block.get(), new Item.Properties().rarity(switch (kind) {
            case STEEL_STORAGE_BOX -> Rarity.UNCOMMON;
            case IRIDIUM_STORAGE_BOX -> Rarity.EPIC;
            default -> Rarity.COMMON;
        }));
        this.kind = kind;
    }

    static BlockBehaviour.Properties properties(Machine kind) {
        if (kind == Machine.WOODEN_STORAGE_BOX)
            return BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS).strength(1, 10);
        var props = BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).sound(SoundType.METAL);
        return switch (kind) {
            case STEEL_STORAGE_BOX -> props.strength(2, 20);
            case IRIDIUM_STORAGE_BOX -> props.strength(3, 100);
            default -> props.strength(1, 15);
        };
    }

    static int color(Machine kind) {
        return switch (kind) {
            case WOODEN_STORAGE_BOX -> 10454093;
            case IRON_STORAGE_BOX -> 13158600;
            case BRONZE_STORAGE_BOX -> 16744448;
            case STEEL_STORAGE_BOX -> 8421504;
            default -> 0xffffff;
        };
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag);
        lines.add(Component.translatable("ic2recharged.box.keeps"));
        lines.add(Component.translatable("ic2recharged.box.size", kind.slots()));
    }
}
