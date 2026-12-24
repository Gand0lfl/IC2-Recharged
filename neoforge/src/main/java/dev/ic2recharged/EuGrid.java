package dev.ic2recharged;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

final class EuGrid {
    private static final int SEARCH_LIMIT = 4096;
    private static final double EPSILON = 1e-8;

    private record Wire(BlockPos pos, CableBlock cable, double loss, Wire previous) {}
    private record Receiver(MachineEntity machine, double loss, Wire route) {}

    static void send(MachineEntity source, int voltage) {
        Level world = source.getLevel();
        double budget = Math.min(source.energy, voltage);
        if (budget <= EPSILON) return;

        var queue = new PriorityQueue<>(Comparator.comparingDouble(Wire::loss).thenComparing(Wire::pos));
        Map<BlockPos, Double> best = new HashMap<>();
        Map<BlockPos, Receiver> receivers = new HashMap<>();
        for (Direction direction : Direction.values()) {
            if (source.emits(direction)) visit(world, source, source.getBlockPos(), direction, null, voltage,
                    budget, best, queue, receivers);
        }
        int visited = 0;
        while (!queue.isEmpty() && visited < SEARCH_LIMIT) {
            var wire = queue.remove();
            if (wire.loss > best.get(wire.pos)) continue;
            visited++;
            for (Direction direction : Direction.values()) {
                visit(world, source, wire.pos, direction, wire, voltage, budget, best, queue, receivers);
            }
        }

        // Fill small demands first, then divide the remaining budget among the other receivers.
        var targets = new ArrayList<>(receivers.values());
        targets.sort(Comparator.comparingDouble((Receiver target) -> demand(target.machine) + target.loss)
                .thenComparing(target -> target.machine.getBlockPos()));
        for (int i = 0; i < targets.size(); i++) {
            var target = targets.get(i);
            double share = budget / (targets.size() - i);
            double delivered = Math.min(demand(target.machine), share - target.loss);
            if (delivered <= EPSILON) continue;
            double spent = delivered + target.loss;
            target.machine.energy += delivered;
            target.machine.setChanged();
            source.energy = Math.max(0, source.energy - spent);
            budget -= spent;
            for (Wire wire = target.route; wire != null; wire = wire.previous) wire.cable.signal(world, wire.pos);
        }
    }

    private static double demand(MachineEntity machine) {
        return Math.max(0, machine.rates.capacity() - machine.energy);
    }

    private static void visit(Level world, MachineEntity source, BlockPos pos, Direction direction, Wire path, int voltage,
            double budget, Map<BlockPos, Double> best, PriorityQueue<Wire> queue, Map<BlockPos, Receiver> receivers) {
        var next = pos.relative(direction);
        if (next.equals(source.getBlockPos()) || !CableBlock.loaded(world, next)) return;
        var state = world.getBlockState(next);
        double loss = path == null ? 0 : path.loss;
        if (state.getBlock() instanceof CableBlock cable) {
            if (path != null && !CableBlock.colorsConnect(world.getBlockState(path.pos), state)) return;
            double cost = loss + cable.loss;
            if (voltage > cable.limit || cost >= budget || !cable.passes(world, next)
                    || cost >= best.getOrDefault(next, Double.POSITIVE_INFINITY)) return;
            best.put(next, cost);
            queue.add(new Wire(next, cable, cost, path));
        } else if (state.getBlock() instanceof MachineBlock
                && world.getBlockEntity(next) instanceof MachineEntity target) {
            target.refreshRates();
            if (!target.acceptsEnergy(direction.getOpposite(), voltage) || demand(target) <= EPSILON) return;
            receivers.merge(next, new Receiver(target, loss, path),
                    (old, candidate) -> candidate.loss < old.loss ? candidate : old);
        }
    }
}
