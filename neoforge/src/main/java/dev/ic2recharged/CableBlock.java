package dev.ic2recharged;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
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
    private final boolean paintable;
    private static final VoxelShape CENTER = box(6, 6, 6, 10, 10, 10);
    private static final VoxelShape[] ARM_SHAPES = {
            box(6,0,6,10,6,10), box(6,10,6,10,16,10), box(6,6,0,10,10,6),
            box(6,6,10,10,10,16), box(0,6,6,6,10,10), box(10,6,6,16,10,10)
    };

    private CableBlock(String family, int limit, double loss, boolean paintable) {
        super(Properties.of().strength(0.3F).sound(SoundType.METAL).noOcclusion().pushReaction(PushReaction.DESTROY));
        this.family = family;
        this.limit = limit;
        this.loss = loss;
        this.paintable = paintable;
    }

    static void register(IEventBus bus) {
        series("tin", 2, 32, 0.20);
        series("copper", 2, 128, 0.20);
        series("gold", 3, 512, 0.40);
        series("iron", 4, 2048, 0.80);
        register("glass_cable", "glass", 8192, 0.025);
        register("detector_cable", "detector", 8192, 0.50);
        register("splitter_cable", "splitter", 8192, 0.50);
        BLOCKS.register(bus);
        ITEMS.register(bus);
    }

    private static void series(String metal, int count, int limit, double loss) {
        for (int i = 0; i < count; i++) register(metal + "_cable_" + i, metal, limit, loss);
    }

    private static void register(String id, String family, int limit, double loss) {
        boolean paintable = family.equals("glass") || id.matches(".+_cable_[123]");
        var block = BLOCKS.register(id, () -> {
            if (paintable) return new Paintable(family, limit, loss);
            if (family.equals("detector")) return new Detector();
            return new CableBlock(family, limit, loss, false);
        });
        ITEMS.registerSimpleBlockItem(block);
    }

    static void populate(CreativeModeTab.Output output) {
        ITEMS.getEntries().forEach(item -> output.accept(item.get()));
    }

    static Block[] registeredBlocks() {
        return BLOCKS.getEntries().stream().map(entry -> entry.get()).toArray(Block[]::new);
    }

    static boolean loaded(LevelReader world, BlockPos pos) {
        return !world.isOutsideBuildHeight(pos) && world.hasChunkAt(pos);
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        ARMS.values().forEach(builder::add);
    }

    private static final class Paintable extends CableBlock {
        Paintable(String family, int limit, double loss) { super(family, limit, loss, true); }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(COLOR);
        }
    }

    private static final class Detector extends CableBlock {
        Detector() { super("detector", 8192, 0.50, false); }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(POWERED);
        }
    }

    static boolean colorsConnect(BlockState first, BlockState second) {
        int color = first.getOptionalValue(COLOR).orElse(0);
        int other = second.getOptionalValue(COLOR).orElse(0);
        return color == 0 || other == 0 || color == other;
    }

    private boolean connected(BlockState own, LevelReader world, BlockPos pos, Direction side) {
        var neighbor = pos.relative(side);
        if (!loaded(world, neighbor)) return false;
        var state = world.getBlockState(neighbor);
        if (state.getBlock() instanceof CableBlock) return colorsConnect(own, state);
        return state.getBlock() instanceof MachineBlock block && block.machine.ports(state, side.getOpposite());
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        var state = defaultBlockState();
        for (var entry : ARMS.entrySet()) {
            state = state.setValue(entry.getValue(), connected(state, context.getLevel(), context.getClickedPos(), entry.getKey()));
        }
        return state;
    }

    @Override protected BlockState updateShape(BlockState state, Direction side, BlockState neighbor, LevelAccessor world,
            BlockPos pos, BlockPos neighborPos) {
        return state.setValue(ARMS.get(side), connected(state, world, pos, side));
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level world, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        if (!paintable || !(stack.getItem() instanceof DyeItem dye)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        int color = dye.getDyeColor().getId() + 1;
        if (state.getValue(COLOR) == color) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!world.isClientSide) {
            var painted = state.setValue(COLOR, color);
            for (var entry : ARMS.entrySet()) {
                painted = painted.setValue(entry.getValue(), connected(painted, world, pos, entry.getKey()));
            }
            world.setBlock(pos, painted, UPDATE_ALL);
            stack.consume(1, player);
        }
        return ItemInteractionResult.sidedSuccess(world.isClientSide);
    }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext ctx) {
        var shape = CENTER;
        for (Direction side : Direction.values()) {
            if (state.getValue(ARMS.get(side))) shape = Shapes.or(shape, ARM_SHAPES[side.ordinal()]);
        }
        return shape;
    }

    boolean passes(Level world, BlockPos pos) {
        return !family.equals("splitter") || !world.hasNeighborSignal(pos);
    }

    void signal(Level world, BlockPos pos) {
        if (!family.equals("detector")) return;
        var state = world.getBlockState(pos);
        if (state.is(this) && !state.getValue(POWERED)) {
            world.setBlock(pos, state.setValue(POWERED, true), UPDATE_ALL);
            world.scheduleTick(pos, this, 4);
        }
    }

    @Override protected void tick(BlockState state, ServerLevel world, BlockPos pos, RandomSource random) {
        if (state.getOptionalValue(POWERED).orElse(false))
            world.setBlock(pos, state.setValue(POWERED, false), UPDATE_ALL);
    }

    @Override protected boolean isSignalSource(BlockState state) { return family.equals("detector"); }

    @Override protected int getSignal(BlockState state, BlockGetter world, BlockPos pos, Direction side) {
        return family.equals("detector") && state.getValue(POWERED) ? 15 : 0;
    }
}
