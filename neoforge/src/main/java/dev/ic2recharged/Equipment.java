package dev.ic2recharged;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

final class Equipment {
    static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(IC2Port.MOD_ID);
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(IC2Port.MOD_ID);
    static final net.neoforged.neoforge.registries.DeferredBlock<TransparentBlock> GLASS = BLOCKS.register("reinforced_glass", () -> new TransparentBlock(
            BlockBehaviour.Properties.ofFullCopy(Blocks.GLASS).strength(5, 180)));
    static final int MODE = 1, ALT = 2, BOOST = 4, JUMP = 8, FORWARD = 16, DOWN = 32, HUD = 64;
    private static final Map<Player, Integer> KEYS = new WeakHashMap<>();

    record Keys(int bits) implements CustomPacketPayload {
        static final Type<Keys> ID = new Type<>(ResourceLocation.fromNamespaceAndPath(IC2Port.MOD_ID, "equipment_keys"));
        static final StreamCodec<RegistryFriendlyByteBuf, Keys> CODEC = StreamCodec.of(
                (buf, keys) -> buf.writeByte(keys.bits), buf -> new Keys(buf.readUnsignedByte() & 127));
        @Override public Type<Keys> type() { return ID; }
    }

    static synchronized void keys(Player player, int bits) { KEYS.put(player, bits); }
    static synchronized boolean down(Player player, int key) { return (KEYS.getOrDefault(player, 0) & key) != 0; }

    static void register(IEventBus bus) {
        for (var tool : PowerTool.Kind.values())
            ITEMS.register(tool.id(), () -> new PowerTool(tool));
        ITEMS.registerSimpleBlockItem(GLASS);
        ITEMS.registerSimpleItem("luminator_flat");
        PowerArmor.register(bus, ITEMS);
        BLOCKS.register(bus);
        ITEMS.register(bus);
        bus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar("1")
                .playToServer(Keys.ID, Keys.CODEC, (packet, ctx) -> keys(ctx.player(), packet.bits)));
        NeoForge.EVENT_BUS.addListener(Equipment::breakSpeed);
        NeoForge.EVENT_BUS.addListener(MiningLaser::tick);
        NeoForge.EVENT_BUS.addListener(MiningLaser::unload);
        NeoForge.EVENT_BUS.addListener(PowerTool::shearDrops);
    }

    private static void breakSpeed(PlayerEvent.BreakSpeed event) {
        var p = event.getEntity();
        if (p.getMainHandItem().getItem() instanceof PowerTool tool && tool.kind.drill()) {
            float speed = event.getNewSpeed();
            if (p.isUnderWater() && p.getAttributeValue(Attributes.SUBMERGED_MINING_SPEED) < 1) speed *= 5;
            if (!p.onGround()) speed *= 5;
            event.setNewSpeed(speed);
        }
    }

    static int mode(ItemStack stack) { return stack.getOrDefault(IC2Port.GEAR_MODE.get(), 0); }
    static void mode(ItemStack stack, int value) {
        if (value == 0) stack.remove(IC2Port.GEAR_MODE.get());
        else stack.set(IC2Port.GEAR_MODE.get(), value);
    }

    static void sound(LivingEntity entity, String id) {
        if (!entity.level().isClientSide)
            entity.level().playSound(null, entity.blockPosition(), SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(IC2Port.MOD_ID, "tools." + id)), SoundSource.PLAYERS, 1, 1);
    }

    static void populate(CreativeModeTab.Output out) {
        for (var entry : ITEMS.getEntries()) {
            var item = entry.get();
            out.accept(item);
            if (item instanceof PowerArmor.FuelPack) out.accept(PowerArmor.filledPack());
            else if (item instanceof ElectricItem electric) out.accept(electric.full());
        }
    }
}
