package dev.ic2recharged;

import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.FoliageColor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

@EventBusSubscriber(modid = IC2Port.MOD_ID, value = Dist.CLIENT)
public final class FoliageColors {
    @SubscribeEvent
    public static void blocks(RegisterColorHandlersEvent.Block event) {
        event.register((state, level, pos, tint) -> level != null && pos != null
                ? BiomeColors.getAverageFoliageColor(level, pos) : FoliageColor.getDefaultColor(),
                Materials.LEAVES.get());
        event.register((state, level, pos, tint) -> {
            int color = state.getOptionalValue(CableBlock.COLOR).orElse(0);
            return color == 0 ? -1 : DyeColor.byId(color - 1).getTextureDiffuseColor();
        }, CableBlock.registeredBlocks());
    }

    @SubscribeEvent
    public static void items(RegisterColorHandlersEvent.Item event) {
        event.register((stack, tint) -> FoliageColor.getDefaultColor(), Materials.LEAVES.get());
    }
}
