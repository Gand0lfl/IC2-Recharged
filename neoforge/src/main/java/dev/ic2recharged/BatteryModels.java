package dev.ic2recharged;

import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

@EventBusSubscriber(modid = IC2Port.MOD_ID, value = Dist.CLIENT)
public final class BatteryModels {
    private BatteryModels() {}

    @SubscribeEvent
    public static void register(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            var side = ResourceLocation.fromNamespaceAndPath(IC2Port.MOD_ID, "transfer_side");
            for (var module : java.util.List.of(Machine.EJECTOR, Machine.PULLING, Machine.ADVANCED_EJECTOR,
                    Machine.ADVANCED_PULLING, Machine.FLUID_EJECTOR, Machine.FLUID_PULLING))
                ItemProperties.register(module.get(), side, (stack, level, entity, seed) -> TransferUpgrade.side(stack) / 8F);
            var property = ResourceLocation.fromNamespaceAndPath(IC2Port.MOD_ID, "charge");
            for (var entry : IC2Port.BATTERIES) {
                var battery = entry.get();
                ItemProperties.register(battery, property,
                        (stack, level, entity, seed) -> battery.modelCharge(stack));
            }
        });
    }
}
