package dev.ic2recharged;

import dev.ic2recharged.Grid.*;
import java.util.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;

// Port of ic2.core.energy.leg.EnergyCalculatorLeg, Experimental 2.8.222-ex112.
// MachineEntity is the single-block Energy delegate. Offers are snapshotted across all grids.
final class EnergyCalculatorLeg {
    static final class GridData {
        boolean active;
        final Map<Node, List<EnergyPath>> energySourceToEnergyPathMap = new IdentityHashMap<>();
        final List<Node> activeSources = new ArrayList<>();
        final Map<Node, Double> activeSinks = new IdentityHashMap<>();
        final Set<EnergyPath> eventPaths = Collections.newSetFromMap(new IdentityHashMap<>());
        final Map<Node, List<EnergyPath>> pathCache = new IdentityHashMap<>();
        int currentCalcId = -1;
    }

    static final class EnergyPath {
        final Node target;
        final List<Node> conductors;
        final double loss;
        final double minEffectEnergy;
        int lastCalcId = -1;
        double energySupplied, maxPacketConducted;

        EnergyPath(Node source, Node target, List<Node> conductors, double loss) {
            this.target = target;
            this.conductors = conductors;
            this.loss = loss;
            double min = Double.POSITIVE_INFINITY;
            for (Node node : conductors) {
                CableBlock cable = node.tile.cable;
                min = Math.min(min, Math.min(cable.absorption(), cable.limit + 1));
            }
            minEffectEnergy = min;
        }
    }

    static double energyIn(Tile detector) {
        Node node = detector.nodes.getFirst();
        GridData data = node.getGrid().data;
        if (!data.active) return 0;
        var paths = data.pathCache.computeIfAbsent(node, key -> {
            List<EnergyPath> list = new ArrayList<>();
            for (var routes : data.energySourceToEnergyPathMap.values())
                for (var path : routes) if (path.conductors.contains(key)) list.add(path);
            return list;
        });
        double sum = 0;
        for (var path : paths) if (path.lastCalcId == data.currentCalcId) sum += path.energySupplied;
        return sum;
    }

    static void updateCache(Grid grid, GridData data) {
        data.active = false;
        data.energySourceToEnergyPathMap.clear();
        data.activeSources.clear();
        data.activeSinks.clear();
        data.pathCache.clear();
        data.currentCalcId = -1;
        Collection<Node> nodes = grid.getNodes();
        if (nodes.size() >= 2) {
            List<Node> sources = new ArrayList<>();
            int sinkCount = 0;

            for (Node node : nodes) {
                if (node.getType() == NodeType.Source) {
                    sources.add(node);
                } else if (node.getType() == NodeType.Sink) {
                    sinkCount++;
                }
            }

            if (!sources.isEmpty() && sinkCount != 0) {
                Map<Node, Node> path = new IdentityHashMap<>();
                final Map<Node, Double> lossMap = new IdentityHashMap<>();
                Queue<Node> queue;
                if (sources.size() <= 2048) {
                    queue = new PriorityQueue<>(nodes.size(), new Comparator<Node>() {
                        public int compare(Node a, Node b) {
                            return lossMap.get(a).compareTo(lossMap.get(b));
                        }
                    });
                } else {
                    queue = new ArrayDeque<>(nodes.size());
                }

                Map<Tile, EnergyPath> paths = new LinkedHashMap<>();

                for (Node srcNode : sources) {
                    lossMap.put(srcNode, 0.0);
                    queue.add(srcNode);

                    Node current;
                    while ((current = queue.poll()) != null) {
                        if (current.getType() == NodeType.Sink) {
                            double loss = lossMap.get(current);
                            Tile tile = current.getTile();
                            EnergyPath prev = paths.get(tile);
                            if (prev == null || !(prev.loss <= loss)) {
                                if (EnergyNetSettings.roundEnetLoss.get()) {
                                    loss = Math.floor(loss);
                                }

                                paths.put(tile, new EnergyPath(srcNode, current, reconstructPath(srcNode, current, path), loss));
                                if (paths.size() == sinkCount) {
                                    break;
                                }
                            }
                        } else if (current.getType() == NodeType.Conductor || current == srcNode) {
                            double loss = lossMap.get(current);

                            for (NodeLink link : current.getLinks()) {
                                Node neighbor = link.getNeighbor(current);
                                if (neighbor.getType() == NodeType.Source) {
                                    List<EnergyPath> srcPaths = data.energySourceToEnergyPathMap.get(neighbor);
                                    if (srcPaths != null) {
                                        if (srcPaths.isEmpty()) {
                                            break;
                                        }

                                        loss -= link.getLoss();
                                        List<Node> pathToHere = null;

                                        for (EnergyPath cPath : srcPaths) {
                                            double cLoss = loss + cPath.loss;
                                            Tile tile = cPath.target.getTile();
                                            EnergyPath prev = paths.get(tile);
                                            if (prev == null || !(prev.loss <= cLoss)) {
                                                if (EnergyNetSettings.roundEnetLoss.get()) {
                                                    cLoss = Math.floor(cLoss);
                                                }

                                                if (pathToHere == null) {
                                                    pathToHere = reconstructPath(srcNode, current, path);
                                                }

                                                List<Node> conductors = new ArrayList<>(pathToHere.size() + cPath.conductors.size());
                                                conductors.addAll(pathToHere);
                                                conductors.addAll(cPath.conductors);
                                                paths.put(tile, new EnergyPath(srcNode, cPath.target, conductors, cLoss));
                                            }
                                        }
                                        break;
                                    }
                                } else {
                                    double newLoss = loss + link.getLoss();
                                    Double prevLoss = lossMap.get(neighbor);
                                    if (prevLoss == null || prevLoss > newLoss) {
                                        if (prevLoss != null) {
                                            queue.remove(neighbor);
                                        }

                                        lossMap.put(neighbor, newLoss);
                                        path.put(neighbor, current);
                                        queue.add(neighbor);
                                    }
                                }
                            }
                        }
                    }

                    if (!paths.isEmpty()) {
                        data.energySourceToEnergyPathMap.put(srcNode, new ArrayList<>(paths.values()));
                    }

                    lossMap.clear();
                    path.clear();
                    paths.clear();
                    queue.clear();
                }

                if (!data.energySourceToEnergyPathMap.isEmpty()) {
                    data.active = true;
                }
            }
        }
    }

    private static List<Node> reconstructPath(Node srcNode, Node dstNode, Map<Node, Node> path) {
        List<Node> ret = new ArrayList<>();
        Node node = dstNode;

        while ((node = path.get(node)) != srcNode) {
            assert node != null;

            ret.add(node);
        }

        Collections.reverse(ret);
        return ret;
    }

    static boolean runCalculation(ServerLevel world, Grid grid, GridData data) {
        if (!data.active) {
            return false;
        } else {
            List<Node> activeSources = data.activeSources;
            Map<Node, Double> activeSinks = data.activeSinks;
            activeSources.clear();
            activeSinks.clear();
            int calcId = ++data.currentCalcId;

            for (Node node : grid.getNodes()) {
                Tile tile = node.getTile();
                if (!tile.disabled) {
                    if (node.getType() == NodeType.Source && data.energySourceToEnergyPathMap.containsKey(node) && tile.amount > 0.0) {
                        activeSources.add(node);
                    } else {
                        double amount;
                        if (node.getType() == NodeType.Sink && (amount = tile.machine.demandedEnergy()) > 0.0) {
                            activeSinks.put(node, amount);
                        }
                    }
                }
            }

            if (!activeSources.isEmpty() && !activeSinks.isEmpty()) {
                RandomSource rand = world.random;
                boolean shufflePaths = (world.getGameTime() & 3L) != 0L;
                int sourcesOffset;
                if (activeSources.size() > 1) {
                    sourcesOffset = rand.nextInt(activeSources.size());
                } else {
                    sourcesOffset = 0;
                }

                for (int i = sourcesOffset; i < activeSources.size() && !activeSinks.isEmpty(); i++) {
                    distribute(activeSources.get(i), data, shufflePaths, calcId, rand);
                }

                for (int i = 0; i < sourcesOffset && !activeSinks.isEmpty(); i++) {
                    distribute(activeSources.get(i), data, shufflePaths, calcId, rand);
                }

                if (!data.eventPaths.isEmpty()) {
                    applyCableEffects(data.eventPaths, world);
                    data.eventPaths.clear();
                }

                return true;
            } else {
                return false;
            }
        }
    }

    private static void distribute(Node srcNode, GridData data, boolean shufflePaths, int calcId, RandomSource rand) {
        Tile tile = srcNode.getTile();
        int packetCount = tile.packetCount;

        assert packetCount > 0;

        List<EnergyPath> paths = data.energySourceToEnergyPathMap.get(srcNode);
        int pathOffset;
        if (paths.size() > 1 && shufflePaths) {
            pathOffset = rand.nextInt(paths.size());
        } else {
            pathOffset = 0;
        }

        double totalOffer = tile.amount;
        // The hull and its chambers share a single offer, even on disjoint grids.
        if (tile.machine.machine.nuclear()) {
            totalOffer = Math.min(totalOffer, tile.machine.offer());
            if (totalOffer <= 0) return;
        }

        assert totalOffer > 0.0;

        double offer;
        if (packetCount == 1) {
            offer = distributeSingle(totalOffer, tile, paths, pathOffset, data, calcId);
        } else {
            offer = distributeMultiple(totalOffer, tile, paths, pathOffset, data, calcId, packetCount);
        }

        double used = totalOffer - Math.max(0.0, offer);
        if (used > 0.0) {
            tile.amount = Math.max(0, offer);
            tile.machine.drawEU(used);
            tile.machine.setChanged();
        }
    }

    private static double distributeSingle(double offer, Tile tile, List<EnergyPath> paths, int pathOffset, GridData data, int calcId) {
        for (int i = pathOffset; i < paths.size(); i++) {
            offer -= emit(paths.get(i), offer, data, calcId);
            if (offer <= 0.0) {
                break;
            }
        }

        for (int ix = 0; ix < pathOffset && offer > 0.0; ix++) {
            offer -= emit(paths.get(ix), offer, data, calcId);
        }

        return offer;
    }

    private static double distributeMultiple(
        double offer, Tile tile, List<EnergyPath> paths, int pathOffset, GridData data, int calcId, int packetCount
    ) {
        MachineEntity source = tile.machine;
        double power = source.outputVoltage();

        do {
            double cOffer = Math.min(offer, power);
            double used = cOffer - distributeSingle(cOffer, tile, paths, pathOffset, data, calcId);
            if (used <= 0.0) {
                break;
            }

            offer -= used;
        } while (--packetCount > 0 && offer > 0.0);

        return offer;
    }

    private static double emit(EnergyPath path, double offer, GridData data, int calcId) {
        Tile targetTile = path.target.getTile();
        if (targetTile.disabled || path.conductors.stream().anyMatch(node -> node.tile.disabled)) {
            return 0.0;
        } else {
            double injectAmount = offer - path.loss;
            if (injectAmount <= 0.0) {
                return 0.0;
            } else {
                Double sinkDemand = data.activeSinks.get(path.target);
                if (sinkDemand == null) {
                    return 0.0;
                } else {
                    MachineEntity sink = targetTile.machine;
                    double amount = Math.min(injectAmount, sinkDemand);
                    double rejected = sink.injectEnergy(amount);
                    if (rejected >= amount) {
                        return 0.0;
                    } else {
                        double effectiveAmount = Math.max(0.0, amount - rejected + path.loss);
                        if (path.lastCalcId != calcId) {
                            path.lastCalcId = calcId;
                            path.energySupplied = 0.0;
                            path.maxPacketConducted = 0.0;
                        }

                        path.energySupplied += amount - rejected;
                        path.maxPacketConducted = Math.max(effectiveAmount, path.maxPacketConducted);
                        if (effectiveAmount > path.minEffectEnergy || amount > sink.inputVoltage()) {
                            data.eventPaths.add(path);
                        }

                        if (amount >= sinkDemand || rejected > 0.0) {
                            data.activeSinks.remove(path.target);
                        }

                        return effectiveAmount;
                    }
                }
            }
        }
    }

    private static void applyCableEffects(Collection<EnergyPath> eventPaths, ServerLevel world) {
        if (!EnergyNetSettings.enableEnetCableMeltdown.get()) return;
        Set<Tile> cablesToRemove = new HashSet<>();
        Set<Tile> sinksToExplode = new HashSet<>();
        Map<LivingEntity, Double> shockEnergyMap = new IdentityHashMap<>();
        for (EnergyPath path : eventPaths) {
            double amount = path.maxPacketConducted;
            boolean conductorOverload = false;
            Map<LivingEntity, Integer> localShockEnergyMap = new IdentityHashMap<>();
            for (Node node : path.conductors) {
                Tile tile = node.tile;
                // All registered conductors break below the insulation breakdown threshold of 9001.
                if (amount > tile.cable.limit + 1) {
                    conductorOverload = true;
                    cablesToRemove.add(tile);
                }
                int shock = (int)(amount - tile.cable.absorption());
                if (shock <= 0) continue;
                for (var entity : world.getEntitiesOfClass(LivingEntity.class, new AABB(tile.pos).inflate(1)))
                    localShockEnergyMap.merge(entity, shock, Math::max);
            }
            localShockEnergyMap.forEach((entity, shock) -> shockEnergyMap.merge(entity, shock.doubleValue(), Double::sum));
            Tile sink = path.target.tile;
            if (!conductorOverload && amount > sink.machine.inputVoltage()) sinksToExplode.add(sink);
        }
        for (Tile tile : cablesToRemove) tile.cable.melt(world, tile.pos);
        if (EnergyNetSettings.enableEnetExplosions.get())
            for (Tile tile : sinksToExplode) ElectricalExplosion.explode(world, tile.pos);
        shockEnergyMap.forEach((target, energy) -> {
            int damage = (int)Math.ceil(energy / 64.0);
            if (target.isAlive() && damage > 0) target.hurt(EnergyNetSettings.electricity(world), damage);
        });
    }
}
