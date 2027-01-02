package dev.ic2recharged;

import java.util.Set;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.EffectCure;
import net.neoforged.neoforge.registries.*;

final class Radiation extends MobEffect {
    static final ResourceKey<DamageType> DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(IC2Port.MOD_ID, "radiation"));
    static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, IC2Port.MOD_ID);
    static final DeferredHolder<MobEffect, Radiation> EFFECT = EFFECTS.register("radiation", Radiation::new);

    private Radiation() { super(MobEffectCategory.HARMFUL, 5149489); }

    @Override public void fillEffectCures(Set<EffectCure> cures, MobEffectInstance effect) {
        // IC2Potion.radiation has an empty list of cures, including milk.
    }

    @Override public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        int rate = 25 >> amplifier;
        return rate <= 0 || duration % rate == 0;
    }

    @Override public boolean applyEffectTick(LivingEntity entity, int amplifier) {
        if (!entity.level().isClientSide)
            entity.hurt(entity.damageSources().source(DAMAGE), amplifier / 100 + .5f);
        return true;
    }

    static void expose(Entity entity, int seconds, int amplifier) {
        if (entity instanceof LivingEntity living && !entity.level().isClientSide && !Hazmat.complete(living))
            living.addEffect(new MobEffectInstance(EFFECT, seconds * 20, amplifier));
    }

    static final class Resource extends Item {
        final int seconds, amplifier;
        Resource(String id) {
            super(new Properties());
            seconds = switch (id) {
                case "nuclear_uranium", "nuclear_uranium_pellet" -> 60;
                case "nuclear_uranium_235", "nuclear_plutonium", "nuclear_small_uranium_235", "nuclear_small_plutonium" -> 150;
                case "nuclear_mox", "nuclear_mox_pellet" -> 300;
                case "nuclear_rtg_pellet" -> 2;
                default -> 10;
            };
            amplifier = id.endsWith("uranium_238") || id.equals("nuclear_rtg_pellet") ? 90 : 100;
        }

        @Override public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
            expose(entity, seconds, amplifier);
        }
    }

    static final class Tablet extends Item {
        Tablet() { super(new Properties()); }
        @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            var stack = player.getItemInHand(hand);
            var effect = player.getEffect(EFFECT);
            int seconds = effect == null ? 0 : effect.getDuration() / 20;
            int amount = Math.min(stack.getCount(), seconds);
            if (amount <= 0) return InteractionResultHolder.pass(stack);
            if (!level.isClientSide) {
                player.removeEffect(EFFECT);
                if (amount < seconds) player.addEffect(new MobEffectInstance(EFFECT, (seconds - amount) * 20));
                stack.shrink(amount);
                level.playSound(null, player.blockPosition(), Materials.EAT.get(), net.minecraft.sounds.SoundSource.PLAYERS, 1, 1);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
    }
}
