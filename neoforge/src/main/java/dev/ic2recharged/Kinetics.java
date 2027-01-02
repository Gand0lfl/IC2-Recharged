package dev.ic2recharged;

import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayer;
import static dev.ic2recharged.Machine.*;

final class Kinetics implements IKineticSource {
    private final MachineEntity be;
    private final boolean water;
    private Direction coastFacing;
    private boolean ocean, river, shoreAhead;
    private int distance = 200, clicks, flow;
    private double produced, strength;
    double ku, maximum, last;
    int clock;
    boolean active;

    Kinetics(MachineEntity be) {
        this.be = be;
        water = be.machine == WATER_KINETIC_GENERATOR;
        clock = ThreadLocalRandom.current().nextInt(water ? 20 : 32);
    }

    static boolean accepts(Machine machine, int slot, ItemStack stack) {
        if (machine == ELECTRIC_KINETIC_GENERATOR) {
            if (slot != MachineEntity.POWER) return stack.is(Canning.item("electric_motor"));
            return MachineRates.disposableEnergy(stack) > 0
                    || stack.getItem() instanceof ElectricItem cell && cell.transfer(stack, 1, 4, false, true) > 0;
        }
        Rotor rotor = Rotor.of(stack);
        return machine.turbine() && rotor != null && (machine != WATER_KINETIC_GENERATOR || rotor != Rotor.WOOD);
    }

    void click(Player player) {
        if (player.getFoodData().getFoodLevel() <= 6 || clicks >= 10) return;
        ku = Math.min(ku + (player instanceof FakePlayer ? 20 : 400), 1000);
        player.causeFoodExhaustion(0.25F);
        clicks++;
    }

    int bandwidth() {
        int result = 0;
        for (int i = 0; i < 11; i++)
            if (i != MachineEntity.POWER && !be.getItem(i).isEmpty()) result += 100;
        return result;
    }

    int status() {
        if (water && !ocean && !river) return 4;
        var rotor = Rotor.of(be.getItem(0));
        if (rotor == null) return 1;
        if (!active) return 2;
        if (!water && strength < rotor.min) return 3;
        return strength > rotor.max ? 5 : 0;
    }

    int output() {
        if (be.machine == MANUAL_KINETIC_GENERATOR) return (int) ku;
        if (be.machine == ELECTRIC_KINETIC_GENERATOR) return (int) Math.min(ku, bandwidth());
        if (!active) return 0;
        if (water) return (int) Math.abs(flow * 0.2F);
        Rotor rotor = Rotor.of(be.getItem(0));
        return rotor != null && strength >= rotor.min ? (int) (strength * 10 * rotor.efficiency) : 0;
    }

    @Override public int getConnectionBandwidth(Direction side) {
        return switch (be.machine) {
            case STIRLING_KINETIC_GENERATOR -> side == HeatPortBlock.port(be.getBlockState()) ? 2000 : 0;
            case STEAM_KINETIC_GENERATOR -> side == HeatPortBlock.port(be.getBlockState()) ? (int) ku : 0;
            case MANUAL_KINETIC_GENERATOR -> 1000;
            case ELECTRIC_KINETIC_GENERATOR -> side == HeatPortBlock.port(be.getBlockState()) ? bandwidth() : 0;
            case WATER_KINETIC_GENERATOR, WIND_KINETIC_GENERATOR -> side == facing().getOpposite() ? output() : 0;
            default -> 0;
        };
    }

    @Override public int drawKineticEnergy(Direction side, int request, boolean simulate) {
        // The steam generator reports its entire instantaneous output even on partial draws.
        if (be.machine == STEAM_KINETIC_GENERATOR) return getConnectionBandwidth(side);
        if (request <= 0) return 0;
        int taken = Math.min(request, getConnectionBandwidth(side));
        if (!be.machine.turbine()) taken = Math.min(taken, (int) ku);
        if (!simulate && !be.machine.turbine()) ku -= taken;
        return taken;
    }

    private int pull(int amount, boolean simulate) {
        Direction side = HeatPortBlock.port(be.getBlockState());
        var pos = be.getBlockPos().relative(side);
        if (!be.getLevel().hasChunkAt(pos)) return 0;
        if (be.machine == STIRLING_GENERATOR) {
            var heat = HeatCycle.source(be, side);
            if (heat == null) return 0;
            var face = side.getOpposite();
            return heat.drawHeat(face, simulate ? heat.getConnectionBandwidth(face) : amount, simulate);
        }
        var source = be.getLevel().getCapability(IKineticSource.CAPABILITY, pos, null);
        if (source == null) return 0;
        var output = side.getOpposite();
        return source.drawKineticEnergy(output, simulate ? source.getConnectionBandwidth(output) : amount, simulate);
    }

    double offer() {
        return maximum = pull(Integer.MAX_VALUE, true) * (be.machine == STIRLING_GENERATOR ? 0.5 : 0.25);
    }

    void convert(double amount) {
        produced += amount;
        pull((int) Math.ceil(amount * (be.machine == STIRLING_GENERATOR ? 2 : 4)), false);
    }

    boolean tick() {
        switch (be.machine) {
            case KINETIC_GENERATOR, STIRLING_GENERATOR -> {
                last = produced;
                produced = 0;
                return maximum > 0;
            }
            case MANUAL_KINETIC_GENERATOR -> {
                clicks = 0;
                return false;
            }
            case ELECTRIC_KINETIC_GENERATOR -> {
                double amount = 1000 - ku > 1 ? Math.min(1000 - ku, be.energy * 4) : 0;
                be.energy -= amount / 4;
                ku += amount;
                return amount > 0;
            }
            default -> {
                if (clock++ % (water ? 20 : 32) == 0) turbine();
                return active;
            }
        }
    }

    private Direction facing() {
        return be.getBlockState().getValue(MachineBlock.FACING);
    }

    private void coast() {
        coastFacing = facing();
        var level = be.getLevel();
        var biome = level.getBiome(be.getBlockPos());
        ocean = biome.is(BiomeTags.IS_OCEAN);
        river = !ocean && biome.is(BiomeTags.IS_RIVER);
        if (!ocean && !river) return;
        for (distance = 1; distance < 200; distance++) {
            for (int sign = 1; sign >= -1; sign -= 2) {
                var sample = level.getBiome(be.getBlockPos().relative(coastFacing, sign * distance));
                if (!sample.is(BiomeTags.IS_OCEAN) && !sample.is(BiomeTags.IS_RIVER)) {
                    shoreAhead = sign > 0;
                    return;
                }
            }
        }
        shoreAhead = true;
    }

    // Count blocked rays once per column. A second turbine invalidates the entire section.
    int scan(int diameter, boolean plane) {
        var world = be.getLevel();
        var front = facing();
        var right = front.getClockWise();
        int box = diameter / 2 * (plane ? 1 : 2);
        int length = plane ? 1 : diameter * 3;
        int count = 0;
        var pos = new BlockPos.MutableBlockPos();
        for (int y = -box; y <= box; y++) {
            for (int x = -box; x <= box; x++) {
                boolean occupied = false;
                pos.set(be.getBlockPos()).move(right, x).move(0, y, 0).move(front, plane ? 1 : -length);
                for (int z = plane ? 1 : -length; z <= length; z++, pos.move(front)) {
                    if (!world.hasChunkAt(pos)) return -1;
                    var state = world.getBlockState(pos);
                    if (water ? state.is(Blocks.WATER) && state.getFluidState().isSource() : state.isAir()) continue;
                    if (plane) return 1;
                    occupied = true;
                    if (!pos.equals(be.getBlockPos()) && state.is(be.machine.block.get())) return -1;
                }
                if (occupied) count++;
            }
        }
        return count;
    }

    static float tide(long time, int distance, double factor) {
        float wave = (float) Math.sin(time * Math.PI / 6000);
        wave *= Math.abs(wave);
        return (float) (wave * distance / 100F * factor);
    }

    static int wear(Rotor rotor, double strength) {
        return strength < rotor.min ? 0 : strength > rotor.max ? 4 : 1;
    }

    private void turbine() {
        var stack = be.getItem(0);
        Rotor rotor = Rotor.of(stack);
        if (water && coastFacing != facing()) coast();
        int diameter = rotor == null ? 0 : water && !ocean ? (rotor.diameter + 1) * 2 / 3 : rotor.diameter;
        active = rotor != null && scan(diameter, true) == 0;
        int blocked = active ? scan(diameter, false) : -1;
        if (blocked <= (diameter + 1) / 2 && blocked > 0) blocked = 0;
        int width = diameter / 2 * 4 + 1;
        int section = width * width;
        double factor = 1 - Math.pow((double) blocked / section, 2);
        float speed = 0;
        int damage = 0;
        flow = 0;
        strength = 0;
        if (blocked >= 0 && !water) {
            strength = Math.max(0, Wind.at(be) * factor);
            speed = (float) Math.clamp((strength - rotor.min) / rotor.max, 0, 2);
            damage = wear(rotor, strength);
        } else if (blocked >= 0 && ocean) {
            float rotation = tide(be.getLevel().getGameTime(), distance, factor);
            flow = (int) ((int) (rotation * 3000) * rotor.efficiency);
            speed = (shoreAhead ? -rotation : rotation) * 0.1F;
            damage = 2;
        } else if (blocked >= 0 && river) {
            float rotation = Math.clamp(distance, 20, 50) / 50F;
            flow = (int) ((int) (rotation * 1000) * rotor.efficiency
                    * (1 - 0.3F * be.getLevel().random.nextFloat() - 0.1F * ((float) blocked / section)));
            speed = (facing() == Direction.EAST || facing() == Direction.NORTH ? -rotation : rotation) * 0.1F;
            damage = 1;
        }
        if (damage > 0) {
            int wear = stack.getDamageValue() + damage;
            if (wear >= rotor.life) be.setItem(0, ItemStack.EMPTY);
            else stack.setDamageValue(wear);
        }
        be.spin(rotor, diameter, speed);
    }
}
