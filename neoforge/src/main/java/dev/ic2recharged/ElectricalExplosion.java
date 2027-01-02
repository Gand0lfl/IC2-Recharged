package dev.ic2recharged;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;

// EnergyCalculatorLeg.explodeTile and the electrical branch of ExplosionIC2, 2.8.222-ex112.
final class ElectricalExplosion {
    private record Sample(Vec3 point, int step, double power) {}
    private static final Holder<SoundEvent> OVERLOAD = Holder.direct(SoundEvent.createVariableRangeEvent(
            ResourceLocation.fromNamespaceAndPath(IC2Port.MOD_ID, "machines.machine_overload")));

    static void explode(ServerLevel level, BlockPos pos) {
        if (!CableBlock.loaded(level, pos) || !(level.getBlockEntity(pos) instanceof MachineEntity machine)) return;
        // IC2 removes the overloaded tile before the explosion event, without harvesting its inventory.
        machine.clearContent();
        level.removeBlock(pos, false);
        explode(level, pos, 2.5F, 0.75F, false);
    }

    static void laser(ServerLevel level, BlockPos pos) {
        explode(level, pos, 5, .85f, false);
    }

    static void reactor(ServerLevel level, BlockPos pos, float strength) {
        explode(level, pos, strength, 0.01F, false);
    }

    static void thermal(ServerLevel level, BlockPos pos, boolean rupture) {
        if (rupture) level.removeBlock(pos, false);
        explode(level, pos, rupture ? 10 : 1, rupture ? 0.01F : 1, true);
    }

    private static void explode(ServerLevel level, BlockPos pos, float strength, float dropRate, boolean heat) {
        double maxDistance = strength / 0.4;
        int steps = (int) Math.ceil(Math.PI / Math.atan(1.0 / maxDistance));
        Vec3 center = pos.getCenter();
        var blast = new Explosion(level, null, center.x, center.y, center.z, strength, false, Explosion.BlockInteraction.DESTROY);
        if (EventHooks.onExplosionStart(level, blast)) return;
        level.gameEvent(null, GameEvent.EXPLODE, center);

        int range = (int) Math.ceil(maxDistance);
        Vec3 base = Vec3.atLowerCornerOf(pos);
        var bounds = new AABB(base.subtract(range, range, range), base.add(range, range, range));
        List<Entity> targets = level.getEntities(null, bounds);
        targets.removeIf(e -> !(e instanceof LivingEntity || e instanceof ItemEntity));
        targets.sort(Comparator.comparingInt(e -> (int) e.distanceToSqr(center)));

        // The original bitset is visited in Y, Z, X order, including at negative build heights here.
        var blocks = new TreeSet<BlockPos>();
        var samples = new ArrayList<Sample>();
        var vaporized = new TreeSet<BlockPos>();
        var cursor = new BlockPos.MutableBlockPos();
        for (int i = 0; i < 2 * steps; i++) {
            double phi = 2 * Math.PI / steps * i;
            for (int j = 0; j < steps; j++) {
                double theta = Math.PI / steps * j;
                double dx = Math.sin(theta) * Math.cos(phi);
                double dy = Math.cos(theta);
                double dz = Math.sin(theta) * Math.sin(phi);
                double x = center.x, y = center.y, z = center.z, power = strength;
                for (int step = 0; power >= 0.5; step++) {
                    cursor.set(x, y, z);
                    if (!CableBlock.loaded(level, cursor)) break;
                    BlockState state = level.getBlockState(cursor);
                    double absorption = absorption(level, cursor, state, blast, heat);
                    if (absorption < 0) break;
                    if (absorption > 1000 && !state.is(Blocks.BEDROCK)) {
                        absorption = 0.5;
                    } else {
                        if (absorption > power) break;
                        if (!state.isAir()) {
                            blocks.add(cursor.immutable());
                            if (power > 8) vaporized.add(cursor.immutable());
                        }
                    }
                    if (i % 8 == 0 && j % 8 == 0 && (step + 4) % 8 == 0)
                        samples.add(new Sample(new Vec3(x, y, z), step, power));
                    power -= absorption;
                    x += dx;
                    y += dy;
                    z += dz;
                }
            }
        }
        blast.getToBlow().addAll(blocks);
        EventHooks.onExplosionDetonate(level, blast, targets, maxDistance * 2);
        for (Entity target : targets) damage(level, blast, center, target, samples);
        for (var player : level.players()) {
            // NetworkManager.initiateExplosionEffect compares squared distance with 128.
            if (player.distanceToSqr(center) >= 128) continue;
            player.connection.send(new ClientboundSoundPacket(heat ? net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE : OVERLOAD, SoundSource.BLOCKS,
                    center.x, center.y, center.z, 1.2F, 1.0F, 0L));
            level.sendParticles(player, ParticleTypes.EXPLOSION_EMITTER, false,
                    center.x, center.y, center.z, 1, 0, 0, 0, 0);
        }
        destroyBlocks(level, blast, dropRate, vaporized);
    }

    private static double absorption(ServerLevel level, BlockPos pos, BlockState state, Explosion blast, boolean heat) {
        if (state.isAir()) return 0.5;
        if (state.is(Blocks.WATER)) return 1.5;
        float resistance = state.getExplosionResistance(level, pos, blast);
        return resistance < 0 ? resistance : 0.5 + (resistance + 4.0F) * 0.3 * (heat ? 6 : 1);
    }

    private static void damage(ServerLevel level, Explosion blast, Vec3 center, Entity target, List<Sample> samples) {
        double distance = target.distanceToSqr(center);
        float damage = 0;
        Vec3 delta = target.position().subtract(center).normalize().scale(0.0875);
        Vec3 impulse = Vec3.ZERO;
        var source = level.damageSources().explosion(blast);
        for (Sample sample : samples) {
            if (distance >= (sample.step + 5) * (sample.step + 5)) continue;
            Vec3 point = sample.point;
            if (target.distanceToSqr(point) > 25) continue;
            damage += (float) (4 * sample.power);
            impulse = impulse.add(delta.scale(sample.power));
            if (target instanceof ItemEntity && damage >= 5) {
                target.hurt(source, damage);
                if (!target.isAlive()) return;
            }
        }
        if (damage == 0) return;
        target.hurt(source, damage);
        Vec3 motion = target.getDeltaMovement();
        // The original limiter combines the X impulse with the entity's current Y and Z velocity.
        double squared = impulse.x * impulse.x + motion.y * motion.y + motion.z * motion.z;
        if (squared > 3600) impulse = impulse.scale(Math.sqrt(3600 / squared));
        target.push(EventHooks.getExplosionKnockback(level, blast, target, impulse));
        target.hurtMarked = true;
    }

    private record DropKey(int x, int z, ItemStack stack) {
        @Override public boolean equals(Object other) {
            return other instanceof DropKey key && x == key.x && z == key.z
                    && ItemStack.isSameItemSameComponents(stack, key.stack);
        }

        @Override public int hashCode() {
            return (x * 31 + z) * 31 + ItemStack.hashItemAndComponents(stack);
        }
    }

    private record Drop(int count, int maxY) {
        Drop merge(Drop other) { return new Drop(count + other.count, Math.max(maxY, other.maxY)); }
    }

    private static void destroyBlocks(ServerLevel level, Explosion blast, float dropRate, TreeSet<BlockPos> vaporized) {
        Map<DropKey, Drop> drops = new HashMap<>();
        boolean doDrops = level.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS);
        for (BlockPos pos : blast.getToBlow()) {
            if (!CableBlock.loaded(level, pos)) continue;
            level.getBlockState(pos).onExplosionHit(level, pos, blast, (stack, at) -> {
                if (!doDrops || stack.isEmpty() || vaporized.contains(pos) || level.random.nextFloat() > dropRate) return;
                var key = new DropKey(at.getX() / 2, at.getZ() / 2, stack.copyWithCount(1));
                drops.merge(key, new Drop(stack.getCount(), at.getY()), Drop::merge);
            });
        }
        drops.forEach((key, drop) -> {
            int count = drop.count;
            while (count > 0) {
                int size = Math.min(count, 64);
                double x = (key.x + level.random.nextFloat()) * 2.0F;
                double z = (key.z + level.random.nextFloat()) * 2.0F;
                var item = new ItemEntity(level, x, drop.maxY + 0.5, z, key.stack.copyWithCount(size));
                item.setDefaultPickUpDelay();
                level.addFreshEntity(item);
                count -= size;
            }
        });
    }
}
