package dev.ic2recharged;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import static dev.ic2recharged.ReactorPart.Type.*;
import static dev.ic2recharged.ReactorPart.wear;

// InvSlotReactor always stores nine columns, even when only three are visible.
final class Reactor {
    final MachineEntity owner;
    int clock = java.util.concurrent.ThreadLocalRandom.current().nextInt(20);
    int maxHeat = 10000, emitted;
    float output, modifier;
    double remaining;
    private static final int[] OFFSETS = {-1, 1, -9, 9};

    final ReactorCooling cooling;

    Reactor(MachineEntity owner) {
        this.owner = owner;
        cooling = new ReactorCooling(owner);
    }

    int width() {
        int width = 3;
        for (Direction side : Direction.values())
            if (chamber(owner.getBlockPos().relative(side))) width++;
        return width;
    }

    private boolean chamber(BlockPos pos) {
        return owner.getLevel().getBlockState(pos).is(Machine.REACTOR_CHAMBER.block.get());
    }

    static void animate(net.minecraft.world.level.Level world, BlockPos pos, MachineEntity be) {
        if (world.random.nextInt(8) != 0) return;
        var core = be.core();
        if (core == null || core.owner.heat < 1000) return;
        int smoke = world.random.nextInt(core.owner.heat / 1000);
        for (int i = 0; i < smoke; i++)
            world.addParticle(net.minecraft.core.particles.ParticleTypes.SMOKE,
                    pos.getX() + world.random.nextFloat(), pos.getY() + 1, pos.getZ() + world.random.nextFloat(), 0, 0, 0);
        int flame = smoke - world.random.nextInt(4) - 3;
        for (int i = 0; i < flame; i++)
            world.addParticle(net.minecraft.core.particles.ParticleTypes.FLAME,
                    pos.getX() + world.random.nextFloat(), pos.getY() + 1, pos.getZ() + world.random.nextFloat(), 0, 0, 0);
    }

    boolean tick() {
        if (clock++ % 20 != 0) return owner.heat >= 1000 || output > 0;
        var level = (ServerLevel) owner.getLevel();
        var pos = owner.getBlockPos();
        if (!level.hasChunksAt(pos.offset(-8, 0, -8), pos.offset(8, 0, 8))) {
            output = 0;
            return false;
        }
        boolean powered = level.hasNeighborSignal(pos);
        for (Direction side : Direction.values()) {
            var adjacent = pos.relative(side);
            if (chamber(adjacent)) powered |= level.hasNeighborSignal(adjacent);
        }
        int width = width();
        powered |= cooling.update(width);
        for (int i = 0; i < 54; i++) {
            if (i % 9 >= width && !owner.getItem(i).isEmpty())
                Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), owner.removeItemNoUpdate(i));
        }
        float oldOutput = output;
        int oldHeat = owner.heat;
        cycle(width, powered);
        cooling.convert(emitted);
        if (oldOutput != output || oldHeat != owner.heat)
            level.sendBlockUpdated(pos, owner.getBlockState(), owner.getBlockState(), 2);
        owner.setChanged();
        if (owner.heat >= 4000) effects(level, pos);
        return owner.heat >= 1000 || output > 0;
    }

    private ReactorPart part(int i) {
        return owner.getItem(i).getItem() instanceof ReactorPart p ? p : null;
    }

    void cycle(int width, boolean powered) {
        emitted = 0;
        output = 0;
        modifier = 1;
        maxHeat = 10000;
        for (int pass = 0; pass < 2; pass++) {
            for (int y = 0; y < 6; y++) for (int x = 0; x < width; x++) {
                int i = y * 9 + x;
                ReactorPart p = part(i);
                if (p == null) continue;
                if (p.rod()) {
                    if (powered) rod(i, p, pass == 0);
                } else if (pass == 0) {
                    switch (p.type) {
                        case PLATING -> { maxHeat += p.hull; modifier *= p.modifier; }
                        case VENT -> {
                            int drain = Math.min(owner.heat, p.hull);
                            if (drain > 0) {
                                alter(i, drain);
                                owner.heat -= drain;
                            }
                            if (part(i) != null) cool(i, p.side);
                        }
                        case SPREAD -> {
                            for (int offset : OFFSETS) if (accepts(i, offset)) cool(i + offset, p.side);
                        }
                        case EXCHANGER -> exchange(i, p);
                        default -> {}
                    }
                }
            }
        }
    }

    private static boolean adjacent(int i, int offset) {
        int j = i + offset;
        return j >= 0 && j < 54 && (Math.abs(offset) == 9 || i / 9 == j / 9);
    }

    private boolean accepts(int i, int offset) {
        if (!adjacent(i, offset)) return false;
        var p = part(i + offset);
        return p != null && switch (p.type) {
            case STORAGE, VENT, EXCHANGER -> true;
            case CONDENSATOR -> wear(owner.getItem(i + offset)) < p.limit;
            default -> false;
        };
    }

    private void pulse(ReactorPart receiver) {
        output += receiver.type == MOX ? 4f * ((float) owner.heat / maxHeat) + 1f : 1f;
    }

    private void rod(int i, ReactorPart p, boolean heatRun) {
        for (int cell = 0; cell < p.side; cell++) {
            int pulses = 1 + p.side / 2;
            if (!heatRun) for (int k = 0; k < pulses; k++) pulse(p);
            int sinks = 0;
            for (int offset : OFFSETS) {
                if (!adjacent(i, offset)) continue;
                int j = i + offset;
                var neighbor = part(j);
                if (neighbor == null) continue;
                if (neighbor.rod()) {
                    pulses++;
                    if (!heatRun) pulse(neighbor);
                } else if (neighbor.type == REFLECTOR) {
                    pulses++;
                    if (!heatRun) pulse(p);
                    else if (neighbor.limit > 0) consume(j, neighbor.limit, ItemStack.EMPTY);
                } else if (heatRun && accepts(i, offset)) sinks++;
            }
            if (heatRun) {
                int heat = 4 * ((pulses * pulses + pulses) / 2);
                if (p.type == MOX && cooling.active && (float) owner.heat / maxHeat > .5f) heat *= 2;
                for (int offset : OFFSETS) {
                    if (heat <= 0 || !accepts(i, offset)) continue;
                    int share = heat / sinks--;
                    heat += alter(i + offset, share) - share;
                }
                if (heat > 0) owner.heat += heat;
            }
        }
        if (!heatRun) consume(i, p.limit, new ItemStack(Canning.item(p.depleted)));
    }

    private void consume(int i, int limit, ItemStack exhausted) {
        var stack = owner.getItem(i);
        int next = wear(stack) + 1;
        if (next >= limit) owner.setItem(i, exhausted);
        else wear(stack, next);
    }

    private void cool(int i, int amount) {
        int remainder = alter(i, -amount);
        if (remainder <= 0) emitted += amount + remainder;
    }

    private int alter(int i, int amount) {
        var p = part(i);
        var stack = owner.getItem(i);
        int next = wear(stack) + amount;
        if (p.type == CONDENSATOR) {
            if (amount < 0) return amount;
            wear(stack, Math.min(next, p.limit));
            return Math.max(0, next - p.limit);
        }
        if (next > p.limit) {
            owner.setItem(i, ItemStack.EMPTY);
            return p.limit - next + 1; // ItemReactorHeatStorage returns a signed remainder.
        }
        wear(stack, Math.max(0, next));
        return Math.min(0, next);
    }

    private void exchange(int i, ReactorPart p) {
        double self = wear(owner.getItem(i)) * 100.0 / p.limit;
        int change = 0;
        if (p.side > 0) for (int offset : OFFSETS) {
            if (!accepts(i, offset)) continue;
            int j = i + offset;
            var target = part(j);
            // Condensators inherit getCurrentHeat() == 0 from AbstractDamageableReactorComponent.
            int current = target.type == CONDENSATOR ? 0 : wear(owner.getItem(j));
            int amount = transfer(self, current, target.limit, p, false);
            change += alter(j, amount) - amount;
        }
        if (p.hull > 0) {
            int amount = transfer(self, owner.heat, maxHeat, p, true);
            owner.heat += amount;
            change -= amount;
        }
        alter(i, change);
    }

    private static int transfer(double self, int current, int capacity, ReactorPart p, boolean hull) {
        double other = current * 100.0 / capacity;
        double scale = other + self / 2;
        double raw = capacity / 100.0 * scale;
        int amount = Math.min(hull ? p.hull : p.side, hull ? (int) Math.round(raw) : (int) raw);
        // ItemReactorHeatSwitch uses switchSide even for the low-heat hull thresholds.
        if (scale < .25) amount = 1;
        else if (scale < .5) amount = p.side / 8;
        else if (scale < .75) amount = p.side / 4;
        else if (scale < 1) amount = p.side / 2;
        return Long.compare(Math.round(self * 10), Math.round(other * 10)) * amount;
    }

    float blastPower() {
        float power = 10, factor = 1;
        for (int i = 0; i < 54; i++) {
            var p = part(i);
            if (p == null) continue;
            if (p.rod()) power += 2 * p.side;
            if (p.type == REFLECTOR) power--;
            factor *= p.modifier;
        }
        return Math.min(45, power * (modifier * factor));
    }

    private static BlockPos nearby(ServerLevel level, BlockPos center) {
        var random = level.random;
        BlockPos result;
        do result = center.offset(random.nextInt(5) - 2, random.nextInt(5) - 2, random.nextInt(5) - 2);
        while (result.equals(center));
        return result;
    }

    private void effects(ServerLevel level, BlockPos pos) {
        float ratio = (float) owner.heat / maxHeat;
        if (ratio >= 1) {
            float power = blastPower();
            owner.clearContent();
            for (var side : Direction.values()) if (chamber(pos.relative(side))) level.removeBlock(pos.relative(side), false);
            level.removeBlock(pos, false);
            if (power > 0) ElectricalExplosion.reactor(level, pos, power);
            return;
        }
        if (ratio >= .85f && level.random.nextFloat() <= .2f * modifier) {
            var at = nearby(level, pos);
            var state = level.getBlockState(at);
            if (!state.hasBlockEntity() && state.getDestroySpeed(level, at) >= 0) {
                boolean melt = state.is(BlockTags.MINEABLE_WITH_PICKAXE) || state.is(BlockTags.DIRT)
                        || state.is(Blocks.CLAY) || state.is(Blocks.LAVA);
                level.setBlockAndUpdate(at, (melt ? Blocks.LAVA : Blocks.FIRE).defaultBlockState());
            }
        }
        if (ratio >= .7f) for (var living : level.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(3)))
            living.hurt(level.damageSources().source(Radiation.DAMAGE), (int) (level.random.nextInt(4) * modifier));
        if (ratio >= .5f && level.random.nextFloat() <= modifier) {
            var at = nearby(level, pos);
            if (level.getBlockState(at).is(Blocks.WATER)) level.removeBlock(at, false);
        }
        if (ratio >= .4f && level.random.nextFloat() <= modifier) {
            var at = nearby(level, pos);
            var state = level.getBlockState(at);
            if (!state.hasBlockEntity() && (state.is(BlockTags.LOGS) || state.is(BlockTags.PLANKS)
                    || state.is(BlockTags.LEAVES) || state.is(BlockTags.WOOL)))
                level.setBlockAndUpdate(at, Blocks.FIRE.defaultBlockState());
        }
    }
}
