package dev.ic2recharged;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;

final class MachineBlock extends AbstractFurnaceBlock {
    final Machine machine;

    MachineBlock(Machine machine) {
        super(Properties.ofFullCopy(Blocks.FURNACE).strength(3, 10).sound(SoundType.METAL));
        this.machine = machine;
    }

    @Override protected MapCodec<MachineBlock> codec() { return MapCodec.unit(this); }
    @Override protected void openContainer(Level level, BlockPos pos, Player player) {
        if (level.getBlockEntity(pos) instanceof MachineEntity be) player.openMenu(be);
    }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MachineEntity(pos, state);
    }

    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide && machine.gridDevice()) return null;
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

    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!state.is(next.getBlock()) && level.getBlockEntity(pos) instanceof MachineEntity be) {
            EuGrid.invalidateNetwork(level, pos);
            Containers.dropContents(level, pos, be);
            level.updateNeighbourForOutputSignal(pos, this);
        }
        super.onRemove(state, level, pos, next, moving);
    }
}
