package dev.ic2recharged;

import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

final class HeatPortBlock extends MachineBlock {
    HeatPortBlock(Machine machine) {
        super(machine);
        registerDefaultState(defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE, AttachFace.WALL));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(BlockStateProperties.ATTACH_FACE);
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        var face = switch (context.getNearestLookingDirection()) {
            case DOWN -> AttachFace.FLOOR;
            case UP -> AttachFace.CEILING;
            default -> AttachFace.WALL;
        };
        return super.getStateForPlacement(context).setValue(BlockStateProperties.ATTACH_FACE, face);
    }

    static Direction port(BlockState state) {
        return switch (state.getValue(BlockStateProperties.ATTACH_FACE)) {
            case FLOOR -> Direction.UP;
            case CEILING -> Direction.DOWN;
            case WALL -> state.getValue(FACING);
        };
    }
}
