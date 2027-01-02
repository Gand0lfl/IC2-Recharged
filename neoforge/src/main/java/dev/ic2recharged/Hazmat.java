package dev.ic2recharged;

import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.*;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.registries.*;

final class Hazmat extends ArmorItem {
    private static final List<EquipmentSlot> SLOTS = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST,
            EquipmentSlot.LEGS, EquipmentSlot.FEET);
    private static final DeferredRegister<ArmorMaterial> ARMOR = DeferredRegister.create(Registries.ARMOR_MATERIAL, IC2Port.MOD_ID);
    private static final DeferredHolder<ArmorMaterial, ArmorMaterial> MATERIAL = ARMOR.register("hazmat",
            () -> new ArmorMaterial(Map.of(Type.HELMET, 1, Type.CHESTPLATE, 1, Type.LEGGINGS, 1, Type.BOOTS, 1),
                    10, SoundEvents.ARMOR_EQUIP_LEATHER, () -> Ingredient.EMPTY,
                    List.of(new ArmorMaterial.Layer(ResourceLocation.fromNamespaceAndPath(IC2Port.MOD_ID, "hazmat"))), 0, 0));

    private Hazmat(Type type) { super(MATERIAL, type, new Properties().durability(64)); }

    static void register(IEventBus bus) {
        ARMOR.register(bus);
        Radiation.EFFECTS.register(bus);
        NeoForge.EVENT_BUS.addListener(Hazmat::incoming);
        NeoForge.EVENT_BUS.addListener(Hazmat::armorDamage);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOW, Hazmat::fall);
        NeoForge.EVENT_BUS.addListener(Hazmat::tick);
    }

    static void items(DeferredRegister.Items items) {
        items.register("hazmat_helmet", () -> new Hazmat(Type.HELMET));
        items.register("hazmat_chestplate", () -> new Hazmat(Type.CHESTPLATE));
        items.register("hazmat_leggings", () -> new Hazmat(Type.LEGGINGS));
        items.register("rubber_boots", () -> new Hazmat(Type.BOOTS));
    }

    @Override public ResourceLocation getArmorTexture(ItemStack stack, Entity entity, EquipmentSlot slot,
                                                       ArmorMaterial.Layer layer, boolean inner) {
        return ResourceLocation.fromNamespaceAndPath(IC2Port.MOD_ID, "textures/armor/hazmat_" + (inner ? 2 : 1) + ".png");
    }

    private static boolean worn(LivingEntity entity, EquipmentSlot slot) {
        return entity.getItemBySlot(slot).getItem() instanceof Hazmat suit && suit.getEquipmentSlot() == slot;
    }

    static boolean complete(LivingEntity entity) {
        for (var slot : SLOTS) if (!worn(entity, slot) && !PowerArmor.protects(entity.getItemBySlot(slot))) return false;
        return true;
    }

    private static void incoming(LivingIncomingDamageEvent event) {
        var entity = event.getEntity();
        var source = event.getSource();
        boolean hot = source.is(DamageTypes.IN_FIRE) || source.is(DamageTypes.LAVA) || source.is(DamageTypes.HOT_FLOOR);
        if ((hot || source.is(DamageTypes.ON_FIRE) || source.is(DamageTypes.IN_WALL)
                || source.is(EnergyNetSettings.ELECTRICITY) || source.is(Radiation.DAMAGE)) && worn(entity, EquipmentSlot.HEAD) && complete(entity)) {
            if (hot) entity.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 60, 1));
            event.setCanceled(true);
            return;
        }
        if (source.is(DamageTypes.FALL) && worn(entity, EquipmentSlot.FEET)) {
            var boots = entity.getItemBySlot(EquipmentSlot.FEET);
            float amount = event.getAmount();
            float absorbed = Math.min(amount * (amount < 8 ? 1 : .875f),
                    (boots.getMaxDamage() - boots.getDamageValue() + 2) * 2f);
            boots.hurtAndBreak((Math.max(1, (int) absorbed) + 1) / 2, entity, EquipmentSlot.FEET);
            if (absorbed >= amount) event.setCanceled(true);
            else event.setAmount(amount - absorbed);
        }
        if (source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_ARMOR)) return;
        // Apply IC2 special armor after shields. Leave mixed armor sets to NeoForge's armor calculation.
        int pieces = 0;
        for (var slot : SLOTS) {
            if (worn(entity, slot)) pieces++;
            else if (!entity.getItemBySlot(slot).isEmpty()) return;
        }
        if (pieces > 0) event.addReductionModifier(DamageContainer.Reduction.ARMOR, (damage, reduction) -> {
            float absorbed = 0;
            for (var slot : SLOTS) {
                if (!worn(entity, slot)) continue;
                var armor = entity.getItemBySlot(slot);
                absorbed += Math.min(damage.getNewDamage() * .05f, (armor.getMaxDamage() - armor.getDamageValue() + 2) / 2);
            }
            return absorbed;
        });
    }

    private static void armorDamage(ArmorHurtEvent event) {
        for (var entry : event.getArmorMap().entrySet()) {
            if (entry.getValue().armorItemStack.getItem() instanceof Hazmat)
                event.setNewDamage(entry.getKey(), 2 * Math.max(1, (int) (entry.getValue().originalDamage * .2f)));
        }
    }

    private static void fall(LivingFallEvent event) {
        if (!(event.getEntity() instanceof Player p) || p.level().isClientSide || !worn(p, EquipmentSlot.FEET)) return;
        int damage = (int) event.getDistance() - 3;
        int wear = (damage + 1) / 2;
        var boots = p.getItemBySlot(EquipmentSlot.FEET);
        if (damage < 8 && wear >= 0 && wear <= boots.getMaxDamage() - boots.getDamageValue()) {
            boots.hurtAndBreak(wear, p, EquipmentSlot.FEET);
            event.setCanceled(true);
        }
    }

    private static void tick(PlayerTickEvent.Post event) {
        var p = event.getEntity();
        if (p.level().isClientSide || !worn(p, EquipmentSlot.HEAD)) return;
        if (p.isOnFire() && complete(p)) {
            if (p.isInLava()) p.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 20, 0, true, true));
            p.clearFire();
        }
        refill(p);
    }

    static void refill(Player p) {
        int air = p.getAirSupply();
        if (air > 100) return;
        int needed = (300 - air) * 1000 / 150, supplied = 0;
        var inventory = p.getInventory();
        for (int i = 0; i < inventory.items.size() && needed > 0; i++) {
            var stack = inventory.items.get(i);
            if (stack.isEmpty()) continue;
            var handler = FluidUtil.getFluidHandler(stack.copyWithCount(1)).orElse(null);
            if (handler == null) continue;
            int amount = handler.drain(new FluidStack(IndustrialFluids.AIR.get(), needed), FluidAction.EXECUTE).getAmount();
            if (amount < 7) continue;
            var rest = handler.getContainer();
            if (stack.getCount() == 1) inventory.setItem(i, rest);
            else {
                if (!rest.isEmpty() && !inventory.add(rest)) continue;
                stack.shrink(1);
            }
            supplied += amount;
            needed -= amount;
        }
        p.setAirSupply(air + supplied * 150 / 1000);
    }
}
