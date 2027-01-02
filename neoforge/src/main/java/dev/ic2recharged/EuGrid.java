package dev.ic2recharged;

import dev.ic2recharged.Grid.Tile;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

// EnergyNetLocal and GridUpdater. Level access stays on the server thread in NeoForge.
final class EuGrid {
    private static final Map<ServerLevel, EuGrid> NETWORKS = new IdentityHashMap<>();
    private final ServerLevel level;
    final Map<BlockPos, Tile> registeredTiles = new HashMap<>();
    final List<Grid> grids = new ArrayList<>();
    private final Set<Tile> sources = new HashSet<>(), detectors = new HashSet<>();
    private Set<BlockPos> changes = new LinkedHashSet<>(), delayed = new LinkedHashSet<>();
    private boolean transferAtStart;
    private int nextNodeId;

    EuGrid(ServerLevel level) { this.level = level; }
    int allocateNodeId() { return nextNodeId++; }

    static void register() {
        var bus = NeoForge.EVENT_BUS;
        bus.addListener((LevelTickEvent.Pre e) -> {
            if (e.getLevel() instanceof ServerLevel level) { Wind.tick(level); network(level).onTickStart(); }
        });
        bus.addListener((LevelTickEvent.Post e) -> {
            if (e.getLevel() instanceof ServerLevel level) network(level).onTickEnd();
        });
        bus.addListener((LevelEvent.Unload e) -> {
            if (e.getLevel() instanceof ServerLevel level) NETWORKS.remove(level);
        });
        bus.addListener((ChunkEvent.Load e) -> {
            if (e.getLevel() instanceof ServerLevel level && e.getChunk() instanceof LevelChunk chunk)
                network(level).scan(chunk);
        });
        bus.addListener((ChunkEvent.Unload e) -> {
            if (e.getLevel() instanceof ServerLevel level && e.getChunk() instanceof LevelChunk chunk)
                network(level).scan(chunk);
        });
    }

    private static EuGrid network(ServerLevel level) {
        return NETWORKS.computeIfAbsent(level, EuGrid::new);
    }

    // Cables are regular blocks in this port, including in worlds saved before the network update.
    // Read section palettes only. Accessing neighboring chunks in ChunkEvent.Load can deadlock.
    private void scan(LevelChunk chunk) {
        var sections = chunk.getSections();
        for (int i = 0; i < sections.length; i++) {
            var section = sections[i];
            if (!section.maybeHas(s -> s.getBlock() instanceof CableBlock || s.getBlock() instanceof MachineBlock)) continue;
            int base = chunk.getSectionYFromSectionIndex(i) << 4;
            for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                var block = section.getBlockState(x, y, z).getBlock();
                if (block instanceof CableBlock || block instanceof MachineBlock)
                    invalidateNetwork(level, chunk.getPos().getBlockAt(x, base + y, z));
            }
        }
    }

    static void invalidateNetwork(Level world, BlockPos pos) {
        if (!(world instanceof ServerLevel level)) return;
        var net = network(level);
        Tile tile = net.registeredTiles.get(pos);
        if (tile != null) tile.disabled = true;
        net.changes.add(pos.immutable());
    }

    static int comparator(Level world, BlockPos pos) {
        if (!(world instanceof ServerLevel level)) return 0;
        Tile tile = network(level).registeredTiles.get(pos);
        return tile == null ? 0 : tile.comparator;
    }

    private void onTickStart() {
        if (transferAtStart) transfer();
        for (Tile tile : detectors) {
            if (!tile.disabled && ++tile.detectorTicks % 32 == 0) {
                double input = EnergyCalculatorLeg.energyIn(tile);
                tile.comparator = (int)(Math.min(1, input / tile.cable.limit) * 15);
                tile.cable.signal(level, tile.pos, input > 0);
            }
        }
    }

    private void onTickEnd() {
        var batch = delayed;
        delayed = changes;
        changes = new LinkedHashSet<>();
        transferAtStart = !batch.isEmpty();
        if (transferAtStart) {
            for (BlockPos pos : batch) {
                remove(pos);
                if (!delayed.contains(pos)) add(pos);
            }
            for (Grid grid : grids) grid.updateCache();
        } else transfer();
    }

    private void remove(BlockPos pos) {
        Tile tile = registeredTiles.remove(pos);
        if (tile == null) return;
        sources.remove(tile);
        detectors.remove(tile);
        for (var node : tile.nodes) node.getGrid().remove(node);
    }

    void add(BlockPos pos) {
        if (!CableBlock.loaded(level, pos)) return;
        var state = level.getBlockState(pos);
        MachineEntity machine = null;
        if (state.getBlock() instanceof CableBlock cable) {
            if (!cable.passes(level, pos)) return;
        } else if (state.getBlock() instanceof MachineBlock block && block.machine != Machine.IRON_FURNACE
                && block.machine != Machine.BLAST_FURNACE && block.machine != Machine.INDUSTRIAL_WORKBENCH
                && level.getBlockEntity(pos) instanceof MachineEntity be) machine = be;
        else return;

        Tile tile = new Tile(this, pos, state, machine);
        registeredTiles.put(pos, tile);
        if (machine != null && (machine.machine.gridDevice() || machine.machine.generator())) sources.add(tile);
        if (tile.cable != null && tile.cable.family.equals("detector")) detectors.add(tile);
        Grid.addTileToGrids(this, tile);
    }

    void transfer() {
        boolean active = false;
        for (Tile tile : sources) {
            var reactor = tile.machine.reactor;
            if (reactor != null) reactor.remaining = reactor.cooling.active ? 0 : reactor.output * 5f;
        }
        for (Tile tile : sources) {
            var source = tile.machine;
            double offer = source.offer();
            int power = source.outputVoltage();
            int packets = source.machine.transformer && !source.stepUp() ? 4 : 1;
            if (source.machine.gridDevice()) packets = Math.min(packets, (int)Math.floor(source.energy / power));
            tile.amount = tile.disabled || !source.sendingEnabled() ? 0 : Math.min(offer, power * packets);
            tile.packetCount = packets;
            if (tile.amount > 0) active = true;
        }
        if (!active) return;
        for (var grid : grids) {
            grid.updateCache();
            EnergyCalculatorLeg.runCalculation(level, grid, grid.data);
        }
        if (grids.size() > 1) Collections.shuffle(grids);
    }
}
