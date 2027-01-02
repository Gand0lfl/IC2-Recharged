package dev.ic2recharged;

import java.util.*;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import static dev.ic2recharged.Equipment.*;
import static dev.ic2recharged.ElectricItem.*;

final class SuitControls {
    private static final Map<Player, SuitControls> STATES = Collections.synchronizedMap(new WeakHashMap<>());
    private int helmetTimer, hoverTimer, speedTicks;
    private boolean grounded;
    private float jumpCharge;

    static void tick(PlayerTickEvent.Post event) {
        var p = event.getEntity();
        if (p.isSpectator() || (p.level().isClientSide && !p.isLocalPlayer())) return;
        STATES.computeIfAbsent(p, ignored -> new SuitControls()).update(p);
    }

    void update(Player p) {
        boolean server = !p.level().isClientSide;
        var head = p.getItemBySlot(EquipmentSlot.HEAD);
        if (server && head.getItem() instanceof PowerArmor helmet) helmet(p, head, helmet);
        var chest = p.getItemBySlot(EquipmentSlot.CHEST);
        boolean quantum = chest.getItem() instanceof PowerArmor armor && armor.quantum();
        if (quantum) p.clearFire();
        if (chest.getItem() instanceof PowerArmor.FuelPack || quantum
                || chest.getItem() instanceof PowerArmor pack && !pack.suit()) {
            if (server && hoverTimer == 0 && down(p, MODE) && down(p, JUMP)) {
                mode(chest, mode(chest) ^ 1);
                hoverTimer = 10;
                message(p, "hover", mode(chest));
            }
            if (hoverTimer > 0) hoverTimer--;
            boolean hover = mode(chest) != 0;
            if (down(p, JUMP) || hover) fly(p, chest, hover, quantum);
            if (server && hover && p.onGround()) {
                mode(chest, 0);
                message(p, "hover", 0);
            }
        }

        var legs = p.getItemBySlot(EquipmentSlot.LEGS);
        if (PowerArmor.protects(legs) && eu(legs) >= 1000 && (p.onGround() || p.isInWater())
                && down(p, FORWARD) && p.isSprinting()) {
            if (server && ++speedTicks >= 10) {
                speedTicks = 0;
                use(legs, 1000);
            }
            if (p.isInWater() && down(p, JUMP)) p.addDeltaMovement(new Vec3(0, .1, 0));
            p.moveRelative(p.isInWater() ? .1f : .22f, new Vec3(0, 0, 1));
        }
        var boots = p.getItemBySlot(EquipmentSlot.FEET);
        boolean boost = down(p, JUMP) && down(p, BOOST);
        if (PowerArmor.protects(boots) && eu(boots) >= 4000) {
            if (server && grounded && !p.onGround() && boost) use(boots, 4000);
            if (!server) {
                if (p.onGround()) jumpCharge = 1;
                var velocity = p.getDeltaMovement();
                if (velocity.y >= 0 && jumpCharge > 0 && !p.isInWater()) {
                    if (boost) {
                        if (jumpCharge == 1) velocity = velocity.multiply(3.5, 1, 3.5);
                        p.setDeltaMovement(velocity.add(0, jumpCharge * .3f, 0));
                        jumpCharge *= .75f;
                    } else if (jumpCharge < 1) jumpCharge = 0;
                }
            }
        } else jumpCharge = 0;
        grounded = p.onGround();
    }

    static boolean hasFuel(ItemStack stack) {
        if (stack.getItem() instanceof PowerArmor.FuelPack) return !PowerArmor.fuel(stack).getFluid().isEmpty();
        return stack.getItem() instanceof PowerArmor armor && (armor.quantum() || !armor.suit()) && eu(stack) > 0;
    }

    static void fly(Player p, ItemStack stack, boolean hover, boolean quantum) {
        boolean gas = stack.getItem() instanceof PowerArmor.FuelPack;
        double fraction = gas ? PowerArmor.fuel(stack).getFluid().getAmount() / 30000.0
                : eu(stack) / ((ElectricItem)stack.getItem()).spec().capacity();
        if (fraction <= 0) return;
        float power = (float)((gas || quantum ? 1f : .7f) * Math.min(1, fraction / (gas ? .2f : .05f)));
        if (down(p, FORWARD)) p.moveRelative(.02f, new Vec3(0, 0, .4f * power * (hover ? 1 : .15f) * 2));
        int ceiling = (int)(p.level().getMaxBuildHeight() / (gas ? 1f : quantum ? .9f : 1.28f));
        power *= Math.clamp((ceiling - p.getY()) / 25, 0, 1);
        var v = p.getDeltaMovement();
        double y = Math.min(v.y + power * .2f, .6f);
        if (hover) {
            float target = ((down(p, JUMP) ? 1 : 0) - (down(p, DOWN) ? 1 : 0)) * (gas ? .2f : .1f);
            if (y > target) y = Math.max(v.y, target);
        }
        p.setDeltaMovement(v.x, y, v.z);
        p.fallDistance = 0;
        if (p instanceof ServerPlayer player && player.connection != null) player.connection.aboveGroundTickCount = 0;
        if (!p.onGround() && !p.level().isClientSide) {
            if (gas) {
                var tank = PowerArmor.fuel(stack);
                int amount = hover ? 1 : 2;
                if (tank.getFluid().getAmount() >= amount) tank.drain(amount, FluidAction.EXECUTE);
            } else drain(stack, hover ? 7 : 8);
        }
    }

    private static void message(Player p, String key, int value) {
        p.displayClientMessage(Component.translatable("gear.ic2recharged." + key + "." + value), true);
    }

    private void helmet(Player p, ItemStack stack, PowerArmor armor) {
        if (armor.quantum()) {
            if (p.getAirSupply() < 100 && use(stack, 1000)) p.setAirSupply(p.getAirSupply() + 200);
            if (p.getFoodData().needsFood() && eu(stack) >= 1000) {
                for (var food : p.getInventory().items) if (food.is(Canning.item("filled_tin_can"))) {
                    if (TinCan.eat(p.level(), p, food).getResult().consumesAction()) use(stack, 1000);
                    break;
                }
            }
            cure(p, stack, MobEffects.POISON, 10000);
            cure(p, stack, Radiation.EFFECT, 10000);
            cure(p, stack, MobEffects.WITHER, 25000);
        }
        if (helmetTimer == 0 && down(p, ALT)) {
            if (down(p, MODE)) {
                mode(stack, mode(stack) ^ 1);
                helmetTimer = 10;
                message(p, "vision", mode(stack) & 1);
            } else if (armor.suit() && down(p, HUD)) {
                mode(stack, (mode(stack) + 2) & 7);
                helmetTimer = 10;
                message(p, "hud", mode(stack) >> 1);
            }
        }
        if (helmetTimer > 0) helmetTimer--;
        if ((mode(stack) & 1) != 0 && use(stack, 1)) {
            boolean bright = p.level().getMaxLocalRawBrightness(p.blockPosition()) > 8;
            p.removeEffect(bright ? MobEffects.NIGHT_VISION : MobEffects.BLINDNESS);
            p.addEffect(new MobEffectInstance(bright ? MobEffects.BLINDNESS : MobEffects.NIGHT_VISION,
                    bright ? 100 : 300, 0, true, true));
        }
    }

    private static void cure(Player p, ItemStack stack, Holder<MobEffect> type, int cost) {
        var effect = p.getEffect(type);
        if (effect != null && use(stack, cost * (effect.getAmplifier() + 1))) p.removeEffect(type);
    }
}
