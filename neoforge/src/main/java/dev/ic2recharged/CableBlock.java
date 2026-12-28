package dev.ic2recharged;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

class CableBlock extends Block {
    static final BooleanProperty POWERED = BooleanProperty.create("powered");
    static final IntegerProperty COLOR = IntegerProperty.create("color", 0, 16);
    private static final Map<Direction, BooleanProperty> ARMS = new LinkedHashMap<>();
    static {
        for (Direction side : Direction.values()) ARMS.put(side, BooleanProperty.create(side.getName()));
    }

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(IC2Port.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(IC2Port.MOD_ID);
    final int limit;
    final double loss;
    final String family;
    final int insulation;
    final CableGeometry geometry;

    private CableBlock(String family, int limit, double loss, int insulation) {
        super(Properties.of().strength(0.5F, 5F).sound(SoundType.METAL).noOcclusion().pushReaction(PushReaction.DESTROY));
        this.family = family;
        this.limit = limit;
        this.loss = loss;
        this.insulation = insulation;
        this.geometry = new CableGeometry(family, insulation);
        var state = defaultBlockState();
        for (var arm : ARMS.values()) state = state.setValue(arm, false);
        if (state.hasProperty(COLOR)) state = state.setValue(COLOR, 0);
        if (state.hasProperty(POWERED)) state = state.setValue(POWERED, false);
        registerDefaultState(state);
    }

    static void register(IEventBus bus) {
        series("tin", 2, 32, 0.20);
        series("copper", 2, 128, 0.20);
        series("gold", 3, 512, 0.40);
        series("iron", 4, 2048, 0.80);
        register("glass_cable", "glass", 8192, 0.025, 0);
        register("detector_cable", "detector", 8192, 0.50, 0);
        register("splitter_cable", "splitter", 8192, 0.50, 0);
        BLOCKS.register(bus);
        ITEMS.register(bus);
    }

    private static void series(String metal, int count, int limit, double loss) {
        for (int i = 0; i < count; i++) register(metal + "_cable_" + i, metal, limit, loss, i);
    }

    private static void register(String id, String family, int limit, double loss, int insulation) {
        var block = BLOCKS.register(id, () -> {
            if (insulation > 0 || family.equals("glass")) return new Paintable(family, limit, loss, insulation);
            if (family.equals("detector")) return new Detector();
            if (family.equals("splitter")) return new Splitter();
            return new CableBlock(family, limit, loss, insulation);
        });
        ITEMS.registerSimpleBlockItem(block);
    }

    static void populate(CreativeModeTab.Output output) {
        ITEMS.getEntries().forEach(item -> output.accept(item.get()));
    }

    static CableBlock[] registeredBlocks() {
        return BLOCKS.getEntries().stream().map(entry -> (CableBlock) entry.get()).toArray(CableBlock[]::new);
    }

    static boolean loaded(LevelReader world, BlockPos pos) {
        return !world.isOutsideBuildHeight(pos) && world.hasChunkAt(pos);
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        ARMS.values().forEach(builder::add);
    }

    private static final class Paintable extends CableBlock {
        Paintable(String family, int limit, double loss, int insulation) { super(family, limit, loss, insulation); }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(COLOR);
        }
    }

    private static final class Detector extends CableBlock {
        Detector() { super("detector", 8192, 0.50, 0); }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(POWERED);
        }
    }

    private static final class Splitter extends CableBlock {
        Splitter() { super("splitter", 8192, 0.50, 0); }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(POWERED);
        }

        @Override protected void neighborChanged(BlockState state, Level world, BlockPos pos, Block neighbor,
                BlockPos neighborPos, boolean moving) {
            super.neighborChanged(state, world, pos, neighbor, neighborPos, moving);
            if (!world.isClientSide && state.getValue(POWERED) != world.hasNeighborSignal(pos)) {
                world.setBlock(pos, state.cycle(POWERED), UPDATE_ALL);
                EuGrid.invalidateNetwork(world, pos);
            }
        }
    }

    static DyeColor color(BlockState state) {
        int index = state.getOptionalValue(COLOR).orElse(0);
        return index == 0 ? DyeColor.BLACK : DyeColor.byId(index - 1);
    }

    static boolean colorsConnect(BlockState first, BlockState second) {
        var color = color(first);
        var other = color(second);
        return color == DyeColor.BLACK || other == DyeColor.BLACK || color == other;
    }

    private boolean connected(BlockState own, LevelReader world, BlockPos pos, Direction side) {
        var neighbor = pos.relative(side);
        if (!loaded(world, neighbor)) return false;
        var state = world.getBlockState(neighbor);
        if (state.getBlock() instanceof CableBlock) return colorsConnect(own, state);
        return state.getBlock() instanceof MachineBlock block && block.machine.ports(state, side.getOpposite());
    }

    private BlockState refreshConnections(BlockState state, Level world, BlockPos pos) {
        for (var entry : ARMS.entrySet()) {
            state = state.setValue(entry.getValue(), connected(state, world, pos, entry.getKey()));
        }
        return this instanceof Splitter ? state.setValue(POWERED, world.hasNeighborSignal(pos)) : state;
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return refreshConnections(defaultBlockState(), context.getLevel(), context.getClickedPos());
    }

    @Override protected void onPlace(BlockState state, Level world, BlockPos pos, BlockState old, boolean moving) {
        super.onPlace(state, world, pos, old, moving);
        if (world.isClientSide || old.is(this) && color(old) == color(state)) return;
        var connected = refreshConnections(state, world, pos);
        if (state != connected) world.setBlock(pos, connected, UPDATE_ALL);
        EuGrid.invalidateNetwork(world, pos);
    }

    @Override protected void onRemove(BlockState state, Level world, BlockPos pos, BlockState next, boolean moving) {
        super.onRemove(state, world, pos, next, moving);
        if (!world.isClientSide && !next.is(this)) EuGrid.invalidateNetwork(world, pos);
    }

    @Override protected BlockState updateShape(BlockState state, Direction side, BlockState neighbor, LevelAccessor world,
            BlockPos pos, BlockPos neighborPos) {
        return state.setValue(ARMS.get(side), connected(state, world, pos, side));
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level world, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        if (!state.hasProperty(COLOR) || !(stack.getItem() instanceof DyeItem dye) || dye.getDyeColor() == color(state))
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        int color = dye.getDyeColor() == DyeColor.BLACK ? 0 : dye.getDyeColor().getId() + 1;
        if (!world.isClientSide) {
            world.setBlock(pos, refreshConnections(state.setValue(COLOR, color), world, pos), UPDATE_ALL);
            EuGrid.invalidateNetwork(world, pos);
            stack.consume(1, player);
        }
        return ItemInteractionResult.sidedSuccess(world.isClientSide);
    }

    static int connections(BlockState state) {
        int mask = 0;
        for (var arm : ARMS.entrySet())
            if (state.getValue(arm.getValue())) mask |= 1 << arm.getKey().ordinal();
        return mask;
    }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext ctx) {
        return geometry.shape(connections(state));
    }

    boolean passes(Level world, BlockPos pos) {
        return !family.equals("splitter") || !world.hasNeighborSignal(pos);
    }

    double absorption() {
        return switch (family) {
            case "glass", "detector", "splitter" -> Integer.MAX_VALUE;
            case "tin" -> Machine.voltage(insulation);
            default -> Machine.voltage(insulation + 1);
        };
    }

    void melt(ServerLevel world, BlockPos pos) {
        if (!loaded(world, pos) || !world.getBlockState(pos).is(this)) return;
        world.removeBlock(pos, false);
        world.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.5F,
                2.6F + (world.random.nextFloat() - world.random.nextFloat()) * 0.8F);
        for (int i = 0; i < 8; i++)
            world.sendParticles(ParticleTypes.LARGE_SMOKE, pos.getX() + world.random.nextDouble(),
                    pos.getY() + 1.2, pos.getZ() + world.random.nextDouble(), 1, 0, 0, 0, 0);
    }

    void signal(ServerLevel world, BlockPos pos, boolean powered) {
        var state = world.getBlockState(pos);
        if (state.is(this) && state.getValue(POWERED) != powered)
            world.setBlock(pos, state.setValue(POWERED, powered), UPDATE_ALL);
        world.updateNeighbourForOutputSignal(pos, this);
    }

    @Override protected boolean hasAnalogOutputSignal(BlockState state) { return this instanceof Detector; }

    @Override protected int getAnalogOutputSignal(BlockState state, Level world, BlockPos pos) {
        return EuGrid.comparator(world, pos);
    }

    @Override protected boolean isSignalSource(BlockState state) { return family.equals("detector"); }

    @Override protected int getSignal(BlockState state, BlockGetter world, BlockPos pos, Direction side) {
        return family.equals("detector") && state.getValue(POWERED) ? 15 : 0;
    }
}
