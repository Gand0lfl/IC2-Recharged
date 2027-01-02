package dev.ic2recharged;

import java.util.List;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import com.mojang.serialization.Codec;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.registries.*;

@Mod(IC2Port.MOD_ID)
public final class IC2Port {
    public static final String MOD_ID = "ic2recharged";
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MOD_ID);
    private static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, MOD_ID);
    static final DeferredHolder<DataComponentType<?>, DataComponentType<ItemContainerContents>> FILTER =
            COMPONENTS.registerComponentType("filter", b -> b.persistent(ItemContainerContents.CODEC)
                    .networkSynchronized(ItemContainerContents.STREAM_CODEC));
    static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> FILTER_FLAGS =
            COMPONENTS.registerComponentType("filter_flags", b -> b.persistent(Codec.intRange(0, 3))
                    .networkSynchronized(ByteBufCodecs.VAR_INT));
    static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> TRANSFER_SIDE =
            COMPONENTS.registerComponentType("transfer_side", b -> b.persistent(Codec.intRange(1, 6))
                    .networkSynchronized(ByteBufCodecs.VAR_INT));
    static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> REACTOR_WEAR =
            COMPONENTS.registerComponentType("reactor_wear", b -> b.persistent(Codec.intRange(0, 120000))
                    .networkSynchronized(ByteBufCodecs.VAR_INT));
    static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> GEAR_MODE =
            COMPONENTS.registerComponentType("gear_mode", b -> b.persistent(Codec.intRange(0, 15))
                    .networkSynchronized(ByteBufCodecs.VAR_INT));
    static final DeferredHolder<DataComponentType<?>, DataComponentType<Double>> EU =
            COMPONENTS.registerComponentType("eu", b -> b.persistent(Codec.DOUBLE)
                    .networkSynchronized(ByteBufCodecs.DOUBLE));
    static final DeferredHolder<DataComponentType<?>, DataComponentType<SimpleFluidContent>> FLUID =
            COMPONENTS.registerComponentType("fluid", b -> b.persistent(SimpleFluidContent.CODEC)
                    .networkSynchronized(SimpleFluidContent.STREAM_CODEC));
    static final List<DeferredItem<BatteryItem>> BATTERIES = List.of(
            battery("re_battery", BatterySpec.RE),
            battery("advanced_re_battery", BatterySpec.ADVANCED),
            battery("energy_crystal", BatterySpec.ENERGY),
            battery("lapotron_crystal", BatterySpec.LAPOTRON));

    private static DeferredItem<BatteryItem> battery(String id, BatterySpec spec) {
        return ITEMS.register(id, () -> new BatteryItem(spec));
    }

    public IC2Port(IEventBus bus, ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, EnergyNetSettings.SPEC);
        IndustrialFluids.register(bus);
        Equipment.register(bus);
        Hazmat.register(bus);
        Materials.register(bus);
        COMPONENTS.register(bus);
        ITEMS.register(bus);
        CableBlock.register(bus);
        FluidPipe.register(bus);
        Machine.register(bus);
        EuGrid.register();
    }
}
