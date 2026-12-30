package dev.ic2recharged;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

@EventBusSubscriber(modid = IC2Port.MOD_ID, value = Dist.CLIENT)
public final class TransportColors {
    @SubscribeEvent public static void blocks(RegisterColorHandlersEvent.Block event) {
        for (var pipe : FluidPipe.PIPES)
            event.register((state, level, pos, tint) -> 0xff000000 | pipe.get().color, pipe.get());
        for (var kind : Machine.values()) if (kind.box())
            event.register((state, level, pos, tint) -> 0xff000000 | StorageBoxItem.color(kind), kind.block.get());
    }

    @SubscribeEvent public static void items(RegisterColorHandlersEvent.Item event) {
        for (var pipe : FluidPipe.PIPES)
            event.register((stack, tint) -> 0xff000000 | pipe.get().color, pipe.get());
        for (var kind : Machine.values()) if (kind.box())
            event.register((stack, tint) -> 0xff000000 | StorageBoxItem.color(kind), kind.block.get());
        event.register((stack, tint) -> {
            var content = stack.get(IC2Port.FLUID.get());
            if (tint != 1 || content == null || content.getAmount() == 0) return 0xffffffff;
            var fluid = content.copy();
            return net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions.of(fluid.getFluid()).getTintColor(fluid);
        }, Materials.FILLED_CELL.get());
        event.register((stack, tint) -> tint == 0 ? 0xffffffff :
                stack.is(FluidPipe.LV.get()) ? 0xff00ff00 : 0xffffff00, FluidPipe.LV.get(), FluidPipe.MV.get());
    }
}
