package com.redabysslucia.dragonrise_reforge.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 纯陈列纪念品，无定时效果。 */
public final class HelmetWreathBlock extends HorizontalDirectionalBlock {
    private static final VoxelShape HELMET = box(3, 5, 3, 13, 12, 13);
    private static final VoxelShape NORTH_SOUTH = Shapes.or(HELMET,
            box(2, 0, 4, 14, 2.5, 12), box(3, 2.5, 6, 13, 16, 10), box(0, 4, 6, 16, 13, 10));
    private static final VoxelShape EAST_WEST = Shapes.or(HELMET,
            box(4, 0, 2, 12, 2.5, 14), box(6, 2.5, 3, 10, 16, 13), box(6, 4, 0, 10, 13, 16));

    public HelmetWreathBlock() {
        super(Properties.of().mapColor(MapColor.COLOR_LIGHT_BLUE).sound(SoundType.METAL).strength(1.5F).noOcclusion());
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(FACING).getAxis() == Direction.Axis.Z ? NORTH_SOUTH : EAST_WEST;
    }
}
