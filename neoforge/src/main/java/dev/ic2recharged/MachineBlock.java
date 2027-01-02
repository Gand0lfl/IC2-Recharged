package dev.ic2recharged;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;

class MachineBlock extends AbstractFurnaceBlock {
    private static final VoxelShape PAD = Block.box(0, 0, 0, 16, 15, 16);
    final Machine machine;

    MachineBlock(Machine machine) {
        super(machine.reactorWall() ? Properties.ofFullCopy(Blocks.IRON_BLOCK).strength(40, 90)
                : machine.box() ? StorageBoxItem.properties(machine)
                : Properties.ofFullCopy(Blocks.FURNACE).strength(machine.nuclear() || machine.kiln() || machine == Machine.STEAM_REPRESSURIZER ? 2 : 3, 10)
                        .sound(machine.kiln() ? SoundType.STONE : SoundType.METAL));
        this.machine = machine;
    }

    @Override protected MapCodec<MachineBlock> codec() { return MapCodec.unit(this); }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return machine.pad ? PAD : super.getShape(state, level, pos, context);
    }

    @Override public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext context) {
        if (machine == Machine.REACTOR_CHAMBER) {
            int count = 0;
            for (var side : Direction.values())
                if (context.getLevel().getBlockState(context.getClickedPos().relative(side)).is(Machine.NUCLEAR_REACTOR.block.get()))
                    count++;
            if (count != 1) return null;
        }
        return super.getStateForPlacement(context);
    }

    @Override protected boolean isSignalSource(BlockState state) { return machine.storage(); }

    @Override protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction side) {
        return machine.storage() && level.getBlockEntity(pos) instanceof MachineEntity be && be.emitting ? 15 : 0;
    }

    @Override protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        if (machine.logistics() && level.getBlockEntity(pos) instanceof MachineEntity logistics)
            return logistics.logistics.comparator();
        if (machine.batch() && level.getBlockEntity(pos) instanceof MachineEntity crafter)
            return crafter.progress * 15 / crafter.rates.ticks();
        if (machine == Machine.INDUCTION_FURNACE && level.getBlockEntity(pos) instanceof MachineEntity furnace)
            return furnace.heat * 15 / 10000;
        if (machine.storage() && level.getBlockEntity(pos) instanceof MachineEntity be)
            return Math.min(15, (int) (15 * be.energy / machine.capacity));
        return super.getAnalogOutputSignal(state, level, pos);
    }

    @Override protected net.minecraft.world.ItemInteractionResult useItemOn(net.minecraft.world.item.ItemStack stack,
            BlockState state, Level level, BlockPos pos, Player player, net.minecraft.world.InteractionHand hand,
            net.minecraft.world.phys.BlockHitResult hit) {
        if (machine.nuclear() && stack.is(Machine.REACTOR_CHAMBER.block.get().asItem()))
            return net.minecraft.world.ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        if (machine.portableTank() && net.neoforged.neoforge.fluids.FluidUtil.getFluidHandler(stack.copyWithCount(1)).isPresent()) {
            if (level.isClientSide || net.neoforged.neoforge.fluids.FluidUtil.interactWithFluidHandler(player, hand, level, pos, hit.getDirection()))
                return net.minecraft.world.ItemInteractionResult.SUCCESS;
            return net.minecraft.world.ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        }
        return super.useItemOn(stack, state, level, pos, player, hand, hit);
    }

    @Override protected void openContainer(Level level, BlockPos pos, Player player) {
        if (machine == Machine.REACTOR_REDSTONE_PORT) return;
        if (machine == Machine.REACTOR_ACCESS_HATCH && level.getBlockEntity(pos) instanceof MachineEntity wall) {
            var reactor = ReactorCooling.lookup(wall);
            if (reactor != null) player.openMenu(reactor.owner);
            return;
        }
        if (machine == Machine.REACTOR_CHAMBER && level.getBlockEntity(pos) instanceof MachineEntity chamber) {
            var core = chamber.core();
            if (core != null) player.openMenu(core.owner);
            return;
        }
        if (machine == Machine.MANUAL_KINETIC_GENERATOR && level.getBlockEntity(pos) instanceof MachineEntity be) {
            be.kinetics.click(player);
            return;
        }
        if (level.getBlockEntity(pos) instanceof MachineEntity be) player.openMenu(be);
    }

    @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state,
                                      net.minecraft.world.entity.LivingEntity placer, net.minecraft.world.item.ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (machine == Machine.INDUSTRIAL_WORKBENCH && !level.isClientSide
                && level.getBlockEntity(pos) instanceof MachineEntity be) Workbench.installTools(be, stack);
    }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MachineEntity(pos, state);
    }

    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (machine.reactorWall()) {
            if (level.isClientSide || machine != Machine.REACTOR_FLUID_PORT) return null;
            return createTickerHelper(type, Machine.ENTITY.get(), (world, pos, current, be) -> TransferUpgrade.tickSlots(be, 0, 1));
        }
        if (level.isClientSide && machine.nuclear())
            return createTickerHelper(type, Machine.ENTITY.get(), (world, pos, current, be) -> {
                Reactor.animate(world, pos, be);
                if (be.reactor != null) MachineAudio.update(be);
            });
        if (machine.kilnPort() || machine == Machine.REACTOR_CHAMBER) return null;
        if (level.isClientSide && machine == Machine.COKE_KILN)
            return createTickerHelper(type, Machine.ENTITY.get(), CokeKiln::animate);
        if (machine.box() || machine.portableTank() || machine == Machine.INDUSTRIAL_WORKBENCH) return null;
        if (level.isClientSide && (machine.logistics() && machine != Machine.PUMP && !machine.mill() && !machine.liquidGenerator() || machine.batch() || machine.auxiliaryInput() || machine.heatPort() || machine.gridDevice() || machine.multiOutput() || machine == Machine.METAL_FORMER)) return null;
        if (level.isClientSide)
            return createTickerHelper(type, Machine.ENTITY.get(), (world, pos, current, be) -> MachineAudio.update(be));
        return createTickerHelper(type, Machine.ENTITY.get(), MachineEntity::tick);
    }

    @Override protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        super.onPlace(state, level, pos, old, moving);
        if (!old.is(this) || old.getValue(FACING) != state.getValue(FACING)
                || machine.transformer && old.getValue(LIT) != state.getValue(LIT))
            EuGrid.invalidateNetwork(level, pos);
    }

    @Override protected void neighborChanged(BlockState state, Level world, BlockPos pos, Block neighbor,
                                               BlockPos neighborPos, boolean moving) {
        super.neighborChanged(state, world, pos, neighbor, neighborPos, moving);
        if (!world.isClientSide && machine == Machine.REACTOR_CHAMBER
                && world.getBlockEntity(pos) instanceof MachineEntity chamber) {
            chamber.invalidateCapabilities();
            if (chamber.core() == null) {
                world.removeBlock(pos, false);
                Block.popResource(world, pos, new net.minecraft.world.item.ItemStack(this));
            }
        }
    }

    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!state.is(next.getBlock()) && level.getBlockEntity(pos) instanceof MachineEntity be) {
            EuGrid.invalidateNetwork(level, pos);
            if (be.reactor != null) be.reactor.cooling.disconnect();
            // The loot table copies CONTAINER. Keep the removed entity intact until loot is evaluated.
            if (machine.box() || machine.portableTank()) {
                level.removeBlockEntity(pos);
                level.updateNeighbourForOutputSignal(pos, this);
                return;
            }
            Containers.dropContents(level, pos, be);
            level.updateNeighbourForOutputSignal(pos, this);
        }
        super.onRemove(state, level, pos, next, moving);
    }
}
