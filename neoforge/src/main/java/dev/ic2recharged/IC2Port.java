package dev.ic2recharged;

import java.util.List;
import com.mojang.serialization.Codec;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.*;

@Mod(IC2Port.MOD_ID)
public final class IC2Port {
    public static final String MOD_ID = "ic2recharged";
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MOD_ID);
    private static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, MOD_ID);
    static final DeferredHolder<DataComponentType<?>, DataComponentType<Double>> EU =
            COMPONENTS.registerComponentType("eu", b -> b.persistent(Codec.DOUBLE)
                    .networkSynchronized(ByteBufCodecs.DOUBLE));
    static final List<DeferredItem<BatteryItem>> BATTERIES = List.of(
            battery("re_battery", BatterySpec.RE),
            battery("advanced_re_battery", BatterySpec.ADVANCED),
            battery("energy_crystal", BatterySpec.ENERGY),
            battery("lapotron_crystal", BatterySpec.LAPOTRON));

    private static DeferredItem<BatteryItem> battery(String id, BatterySpec spec) {
        return ITEMS.register(id, () -> new BatteryItem(spec));
    }

    public IC2Port(IEventBus bus) {
        Materials.register(bus);
        COMPONENTS.register(bus);
        ITEMS.register(bus);
        bus.addListener(this::populate);
    }

    private void populate(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() != CreativeModeTabs.INGREDIENTS) return;
        for (var entry : BATTERIES) {
            event.accept(entry.get());
            event.accept(entry.get().full());
        }
    }
}
