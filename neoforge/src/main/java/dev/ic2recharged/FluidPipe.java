package dev.ic2recharged;

import com.mojang.serialization.MapCodec;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.*;
import net.neoforged.neoforge.registries.*;

final class FluidPipe extends BaseEntityBlock {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(IC2Port.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(IC2Port.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> TYPES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, IC2Port.MOD_ID);
    static final List<DeferredBlock<FluidPipe>> PIPES = new ArrayList<>();
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PipeEntity>> TYPE =
            TYPES.register("fluid_pipe", () -> BlockEntityType.Builder.of(PipeEntity::new,
                    PIPES.stream().map(DeferredBlock::get).toArray(Block[]::new)).build(null));
    static final DeferredItem<Item> LV = pump("pump_lv", 640);
    static final DeferredItem<Item> MV = pump("pump_mv", 2560);
    static final DeferredItem<Item> CROWBAR = ITEMS.registerSimpleItem("crowbar", new Item.Properties().durability(250));
    private static final EnumMap<Direction, IntegerProperty> SIDES = new EnumMap<>(Direction.class);
    static {
        for (var dir : Direction.values()) SIDES.put(dir, IntegerProperty.create(dir.getName(), 0, 3));
    }

    private static DeferredItem<Item> pump(String id, int rate) {
        return ITEMS.register(id, () -> new Item(new Item.Properties()) {
            @Override public void appendHoverText(ItemStack s, TooltipContext c, List<Component> lines, TooltipFlag flag) {
                lines.add(Component.translatable("ic2recharged.pipe.rate", rate));
            }
        });
    }

    static void register(IEventBus bus) {
        for (String material : List.of("bronze", "steel")) {
            int i = 0;
            for (String size : List.of("tiny", "small", "medium", "large")) {
                int index = i++;
                var block = BLOCKS.register(material + "_pipe_" + size, () -> new FluidPipe(material, index));
                PIPES.add(block);
                ITEMS.register(material + "_pipe_" + size, () -> new BlockItem(block.get(), new Item.Properties()) {
                    @Override public void appendHoverText(ItemStack s, TooltipContext c, List<Component> lines, TooltipFlag flag) {
                        lines.add(Component.translatable("ic2recharged.pipe.rate", block.get().capacity));
                        lines.add(Component.translatable("ic2recharged.pipe.capacity", block.get().capacity));
                        lines.add(Component.translatable("ic2recharged.pipe.connect"));
                    }
                });
            }
        }
        BLOCKS.register(bus);
        ITEMS.register(bus);
        TYPES.register(bus);
        bus.addListener(FluidPipe::capabilities);
    }

    static void populate(CreativeModeTab.Output out) {
        for (var pipe : PIPES) out.accept(pipe.get());
        out.accept(LV.get());
        out.accept(MV.get());
        out.accept(CROWBAR.get());
    }

    private static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, TYPE.get(), PipeEntity::port);
    }

    final int capacity, color;
    private final double half;

    private FluidPipe(String material, int size) {
        super(Properties.of().strength(1, 5).sound(SoundType.METAL).noOcclusion().dynamicShape().pushReaction(PushReaction.DESTROY));
        boolean steel = material.equals("steel");
        capacity = (int) ((steel ? 4800 : 2400) * new float[]{1F / 6, 1F / 3, 1F, 2F}[size]);
        color = steel ? 0x808080 : 0xae5111;
        half = 2 + size;
    }

    @Override protected MapCodec<FluidPipe> codec() { return MapCodec.unit(this); }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        SIDES.values().forEach(builder::add);
    }

    static BlockState connection(BlockState state, Direction dir, int value) {
        return state.setValue(SIDES.get(dir), value);
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        var dir = context.getClickedFace().getOpposite();
        var target = context.getClickedPos().relative(dir);
        var world = context.getLevel();
        boolean connect = world.getBlockEntity(target) instanceof PipeEntity ||
                world.getCapability(Capabilities.FluidHandler.BLOCK, target, dir.getOpposite()) != null;
        return connection(defaultBlockState(), dir, connect ? 1 : 0);
    }

    @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof PipeEntity pipe)
            for (var dir : Direction.values()) if (state.getValue(SIDES.get(dir)) == 1) pipe.connect(dir, true);
    }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new PipeEntity(pos, state); }

    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, TYPE.get(), (world, pos, s, pipe) -> pipe.tick());
    }

    @Override protected VoxelShape getCollisionShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext ctx) {
        double a = 8 - half, b = 8 + half;
        var shape = box(a, a, a, b, b, b);
        for (var dir : Direction.values()) {
            int side = state.getValue(SIDES.get(dir));
            if (side == 0 || side == 3) continue;
            shape = Shapes.or(shape, segment(dir, a, b, a));
            if (side == 2) shape = Shapes.or(shape, segment(dir, 0, 16, 1.6));
        }
        return shape;
    }

    private static VoxelShape segment(Direction side, double a, double b, double depth) {
        return switch (side) {
            case DOWN -> box(a, 0, a, b, depth, b);
            case UP -> box(a, 16 - depth, a, b, 16, b);
            case NORTH -> box(a, a, 0, b, b, depth);
            case SOUTH -> box(a, a, 16 - depth, b, b, 16);
            case WEST -> box(0, a, a, depth, b, b);
            case EAST -> box(16 - depth, a, a, 16, b, b);
        };
    }

    // RotationUtil.rotateByHit: center selects the clicked face, corners its opposite.
    static Direction select(BlockHitResult hit) {
        var p = hit.getLocation().subtract(net.minecraft.world.phys.Vec3.atLowerCornerOf(hit.getBlockPos()));
        var face = hit.getDirection();
        Direction edge = null;
        for (var axis : Direction.Axis.values()) {
            if (axis == face.getAxis()) continue;
            float v = (float) axis.choose(p.x, p.y, p.z);
            if (v > 0.25F && v < 0.75F) continue;
            if (edge != null) return face.getOpposite();
            edge = Direction.fromAxisAndDirection(axis, v <= 0.25F ? Direction.AxisDirection.NEGATIVE : Direction.AxisDirection.POSITIVE);
        }
        return edge == null ? face : edge;
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level world, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(world.getBlockEntity(pos) instanceof PipeEntity pipe)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        var dir = select(hit);
        if (stack.is(Materials.NEW_WRENCH.get())) {
            if (!world.isClientSide) {
                pipe.connect(dir, !pipe.connected(dir));
                world.playSound(null, pos, Materials.WRENCH_SOUND.get(), SoundSource.BLOCKS, 1, 1);
            }
        } else if (stack.is(LV.get()) || stack.is(MV.get())) {
            if (!world.isClientSide && pipe.attach(dir, stack.is(LV.get()) ? 1 : 2)) stack.shrink(1);
        } else if (stack.is(CROWBAR.get())) {
            if (!world.isClientSide && pipe.detach(dir)) {
                stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
                world.playSound(null, pos, Materials.CROWBAR_SOUND.get(), SoundSource.BLOCKS, 1, 1);
            }
        } else return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        return ItemInteractionResult.sidedSuccess(world.isClientSide);
    }

    @Override protected void onRemove(BlockState state, Level world, BlockPos pos, BlockState next, boolean moving) {
        if (!world.isClientSide && !state.is(next.getBlock()) && world.getBlockEntity(pos) instanceof PipeEntity pipe)
            pipe.broken(next);
        super.onRemove(state, world, pos, next, moving);
    }
}
