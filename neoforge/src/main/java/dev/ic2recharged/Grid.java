package dev.ic2recharged;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

// IC2 Experimental 2.8.222, energy.grid.Grid and ChangeHandler.
// Sources and sinks may have an extra node for each separate grid. Only wires join grids.
final class Grid {
    private final EuGrid enet;
    private final Map<Integer, Node> nodes = new HashMap<>();
    private boolean dirty = true;
    final EnergyCalculatorLeg.GridData data = new EnergyCalculatorLeg.GridData();

    Grid(EuGrid enet) {
        this.enet = enet;
        enet.grids.add(this);
    }

    Collection<Node> getNodes() { return nodes.values(); }

    void updateCache() {
        if (dirty) EnergyCalculatorLeg.updateCache(this, data);
        dirty = false;
    }

    void add(Node node, Collection<Node> neighbors) {
        this.invalidate();

        assert !this.nodes.isEmpty() || neighbors.isEmpty();

        assert this.nodes.isEmpty() || !neighbors.isEmpty() || node.isExtraNode();

        assert node.links.isEmpty();

        this.add(node);

        for (Node neighbor : neighbors) {
            assert neighbor != node;

            assert this.nodes.containsKey(neighbor.uid);

            double loss = (node.getInnerLoss() + neighbor.getInnerLoss()) / 2.0;
            NodeLink link = new NodeLink(node, neighbor, loss);
            node.links.add(link);
            neighbor.links.add(link);
        }
    }

    void remove(Node node) {
        this.invalidate();
        Iterator<NodeLink> it = node.links.iterator();

        while (it.hasNext()) {
            NodeLink link = it.next();
            Node neighbor = link.getNeighbor(node);
            boolean found = false;
            Iterator<NodeLink> it2 = neighbor.links.iterator();

            while (it2.hasNext()) {
                if (it2.next() == link) {
                    it2.remove();
                    found = true;
                    break;
                }
            }

            assert found;

            if (neighbor.links.isEmpty() && neighbor.tile.removeExtraNode(neighbor)) {
                assert neighbor.getType() != NodeType.Conductor;

                it.remove();
                this.nodes.remove(neighbor.uid);
                neighbor.clearGrid();
            }
        }

        this.nodes.remove(node.uid);
        node.clearGrid();
        int linkCount = node.links.size();
        if (linkCount == 0) {
            assert this.nodes.isEmpty();

            this.enet.grids.remove(this);
        } else if (linkCount > 1 && node.nodeType == NodeType.Conductor) {
            @SuppressWarnings("unchecked")
            Set<Node>[] nodeTable = (Set<Node>[]) new Set<?>[linkCount];
            int gridCount = 0;
            Queue<Node> nodesToCheck = new ArrayDeque<>();

            neighborLoop:
            for (int i = 0; i < linkCount; i++) {
                Node neighbor = node.links.get(i).getNeighbor(node);
                if (neighbor.getType() != NodeType.Conductor) {
                    if (neighbor.links.isEmpty()) {
                        nodeTable[i] = Collections.singleton(neighbor);
                        gridCount++;
                    }
                } else {
                    for (int j = 0; j < i; j++) {
                        Set<Node> nodes = nodeTable[j];
                        if (nodes != null && nodes.contains(neighbor)) {
                            continue neighborLoop;
                        }
                    }

                    Set<Node> connectedNodes = Collections.newSetFromMap(new IdentityHashMap<>());
                    nodesToCheck.add(neighbor);
                    connectedNodes.add(neighbor);

                    Node cNode;
                    while ((cNode = nodesToCheck.poll()) != null) {
                        for (NodeLink link : cNode.links) {
                            Node nNode = link.getNeighbor(cNode);
                            if (connectedNodes.add(nNode) && nNode.getType() == NodeType.Conductor) {
                                nodesToCheck.add(nNode);
                            }
                        }
                    }

                    assert !connectedNodes.contains(node);

                    nodeTable[i] = connectedNodes;
                    gridCount++;
                }
            }

            assert gridCount > 0;

            if (gridCount <= 1) {
                return;
            }

            for (int part = 1; part < linkCount; part++) {
                Set<Node> connectedNodes = nodeTable[part];
                if (connectedNodes != null) {
                    Grid grid = new Grid(this.enet);

                    for (Node member : connectedNodes) {
                        boolean needsExtraNode = false;
                        if (!member.links.isEmpty() && member.nodeType != NodeType.Conductor) {
                            for (int jx = 0; jx < part; jx++) {
                                Set<Node> nodes = nodeTable[jx];
                                if (nodes != null && nodes.contains(member)) {
                                    needsExtraNode = true;
                                    break;
                                }
                            }
                        }

                        if (needsExtraNode) {
                            Node extraNode = new Node(this.enet.allocateNodeId(), member.tile, member.nodeType);

                            member.tile.addExtraNode(extraNode);
                            Iterator<NodeLink> edges = member.links.iterator();

                            while (edges.hasNext()) {
                                NodeLink edge = edges.next();
                                Node neighbor = edge.getNeighbor(member);
                                if (connectedNodes.contains(neighbor)) {
                                    assert neighbor.nodeType == NodeType.Conductor;

                                    edge.replaceNode(member, extraNode);
                                    extraNode.links.add(edge);
                                    edges.remove();
                                }
                            }

                            assert !extraNode.links.isEmpty();

                            grid.add(extraNode);

                            assert extraNode.getGrid() != null;
                        } else {
                            assert this.nodes.containsKey(member.uid);

                            this.nodes.remove(member.uid);
                            member.clearGrid();
                            grid.add(member);

                            assert member.getGrid() != null;
                        }
                    }
                }
            }
        }
    }

    void merge(Grid grid, Map<Node, Node> nodeReplacements) {
        assert this.enet.grids.contains(grid);

        this.invalidate();

        for (Node node : grid.nodes.values()) {
            boolean found = false;
            if (node.nodeType != NodeType.Conductor) {
                for (Node node2 : node.tile.nodes) {
                    if (node2.nodeType == node.nodeType && node2.getGrid() == this) {
                        found = true;

                        for (NodeLink link : node.links) {
                            link.replaceNode(node, node2);
                            node2.links.add(link);
                        }

                        node2.tile.removeExtraNode(node);
                        nodeReplacements.put(node, node2);
                        break;
                    }
                }
            }

            if (!found) {
                node.clearGrid();
                this.add(node);

                assert node.getGrid() != null;
            }
        }

        this.enet.grids.remove(grid);
    }

    private void add(Node node) {
        node.setGrid(this);
        Node prev = this.nodes.put(node.uid, node);
        if (prev != null) {
            throw new IllegalStateException("duplicate node uid, new " + node + ", old " + prev);
        }
    }

    private void invalidate() {
        this.dirty = true;
    }

    static void addTileToGrids(EuGrid enet, Tile tile) {
        List<Node> extraNodes = new ArrayList<>();
        for (Node node : tile.nodes) {
            List<Node> neighbors = new ArrayList<>();
            for (Direction side : Direction.values()) {
                Tile adjacent = enet.registeredTiles.get(tile.pos.relative(side));
                if (adjacent == null || adjacent.disabled) continue;
                for (Node neighbor : adjacent.nodes) {
                    if (neighbor.isExtraNode()) continue;
                    if (node.emits(side) && neighbor.accepts(side.getOpposite())
                            || node.accepts(side) && neighbor.emits(side.getOpposite())) {
                        if (tile.cable == null || adjacent.cable == null || CableBlock.colorsConnect(tile.state, adjacent.state))
                            neighbors.add(neighbor);
                    }
                }
            }

            if (neighbors.isEmpty()) {
                Grid grid = new Grid(enet);
                grid.add(node, neighbors);
            } else {
                switch (node.nodeType) {
                    case Conductor:
                        Grid grid = null;

                        for (Node adjacent : neighbors) {
                            if (adjacent.nodeType == NodeType.Conductor || adjacent.links.isEmpty()) {
                                grid = adjacent.getGrid();
                                break;
                            }
                        }

                        if (grid == null) {
                            grid = new Grid(enet);
                        }

                        Map<Node, Node> neighborReplacements = new HashMap<>();
                        ListIterator<Node> it = neighbors.listIterator();

                        while (it.hasNext()) {
                            Node adjacent = it.next();
                            if (adjacent.getGrid() != grid) {
                                if (adjacent.nodeType != NodeType.Conductor && !adjacent.links.isEmpty()) {
                                    boolean found = false;

                                    for (int i = 0; i < it.previousIndex(); i++) {
                                        Node other = neighbors.get(i);
                                        if (other.tile == adjacent.tile && other.nodeType == adjacent.nodeType && other.getGrid() == grid) {
                                            found = true;
                                            it.set(other);
                                            break;
                                        }
                                    }

                                    if (!found) {
                                        adjacent = new Node(enet.allocateNodeId(), adjacent.tile, adjacent.nodeType);
                                        adjacent.tile.addExtraNode(adjacent);
                                        grid.add(adjacent, Collections.emptyList());
                                        it.set(adjacent);

                                        assert adjacent.getGrid() != null;
                                    }
                                } else {
                                    grid.merge(adjacent.getGrid(), neighborReplacements);
                                }
                            }
                        }

                        it = neighbors.listIterator();

                        while (it.hasNext()) {
                            Node adjacent = it.next();
                            Node replacement = neighborReplacements.get(adjacent);
                            if (replacement != null) {
                                adjacent = replacement;
                                it.set(replacement);
                            }

                            assert adjacent.getGrid() == grid;
                        }

                        grid.add(node, neighbors);

                        assert node.getGrid() != null;
                        break;
                    case Sink:
                    case Source:
                        for (int i = 0; i < neighbors.size(); i++) {
                            Node adjacent = neighbors.get(i);
                            if (adjacent.nodeType != NodeType.Conductor && !adjacent.links.isEmpty()) {
                                adjacent = new Node(enet.allocateNodeId(), adjacent.tile, adjacent.nodeType);
                                adjacent.tile.addExtraNode(adjacent);
                                new Grid(enet).add(adjacent, List.of());
                            }

                            Node currentNode = node;
                            if (i > 0) {
                                currentNode = new Node(enet.allocateNodeId(), tile, node.nodeType);
                                currentNode.setExtraNode(true);
                                extraNodes.add(currentNode);
                            }
                            adjacent.getGrid().add(currentNode, List.of(adjacent));
                        }
                }
            }
        }
        for (Node node : extraNodes) tile.addExtraNode(node);
    }

    enum NodeType { Source, Sink, Conductor }

    static final class Node {
        final int uid;
        final Tile tile;
        final NodeType nodeType;
        private boolean extra;
        private Grid grid;
        final List<NodeLink> links = new ArrayList<>();

        Node(int uid, Tile tile, NodeType nodeType) {
            this.uid = uid;
            this.tile = tile;
            this.nodeType = nodeType;
        }

        boolean accepts(Direction side) {
            return nodeType == NodeType.Conductor || nodeType == NodeType.Sink && tile.machine.acceptsEnergy(side);
        }

        boolean emits(Direction side) {
            return nodeType == NodeType.Conductor || nodeType == NodeType.Source && tile.machine.emits(side);
        }

        double getInnerLoss() { return nodeType == NodeType.Conductor ? tile.cable.loss : 0.002; }
        boolean isExtraNode() { return extra; }
        void setExtraNode(boolean value) { extra = value; }
        Grid getGrid() { return grid; }
        void setGrid(Grid grid) { this.grid = grid; }
        void clearGrid() { grid = null; }
        Tile getTile() { return tile; }
        NodeType getType() { return nodeType; }
        List<NodeLink> getLinks() { return links; }
    }

    static final class NodeLink {
        Node nodeA, nodeB;
        final double loss;

        NodeLink(Node nodeA, Node nodeB, double loss) {
            this.nodeA = nodeA;
            this.nodeB = nodeB;
            this.loss = loss;
        }

        Node getNeighbor(Node node) { return nodeA == node ? nodeB : nodeA; }
        double getLoss() { return loss; }

        void replaceNode(Node oldNode, Node newNode) {
            if (nodeA == oldNode) nodeA = newNode;
            else if (nodeB == oldNode) nodeB = newNode;
            else throw new IllegalArgumentException("Unlinked node");
        }
    }

    static final class Tile {
        final BlockPos pos;
        final MachineEntity machine;
        final BlockState state;
        final CableBlock cable;
        final List<Node> nodes = new ArrayList<>();
        boolean disabled;
        double amount;
        int packetCount;
        int detectorTicks, comparator;

        Tile(EuGrid enet, BlockPos pos, BlockState state, MachineEntity machine) {
            this.pos = pos;
            this.machine = machine;
            this.state = state;
            cable = state.getBlock() instanceof CableBlock wire ? wire : null;
            if (cable != null) {
                nodes.add(new Node(enet.allocateNodeId(), this, NodeType.Conductor));
            } else {
                if (machine.machine.gridDevice() || machine.machine == Machine.GENERATOR)
                    nodes.add(new Node(enet.allocateNodeId(), this, NodeType.Source));
                if (machine.machine.gridDevice() || machine.machine.electric())
                    nodes.add(new Node(enet.allocateNodeId(), this, NodeType.Sink));
            }
        }

        void addExtraNode(Node node) {
            node.setExtraNode(true);
            nodes.add(node);
        }

        boolean removeExtraNode(Node node) {
            if (node.isExtraNode()) return nodes.remove(node);
            for (Node other : nodes) {
                if (other != node && other.nodeType == node.nodeType && other.isExtraNode()) {
                    other.setExtraNode(false);
                    return nodes.remove(node);
                }
            }
            return false;
        }
    }
}
