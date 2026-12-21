package com.redabysslucia.dragonrise_reforge.block;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;

public final class TrophyBlock extends HorizontalDirectionalBlock {
    private static final int RADIUS = 16;
    // 原版生命恢复 I 每 50 tick 恢复 1 点。相邻奖杯共用同一效果。
    private static final int INTERVAL = 50;
    private static final VoxelShape STEM = box(5.5, 3, 5.5, 10.5, 7, 10.5);
    private static final VoxelShape NORTH_SOUTH = Shapes.or(STEM,
            box(3, 0, 4, 13, 3, 12), box(3, 7, 3.5, 13, 16, 12), box(0, 9, 7, 16, 15, 9));
    private static final VoxelShape EAST_WEST = Shapes.or(STEM,
            box(4, 0, 3, 12, 3, 13), box(3.5, 7, 3, 12, 16, 13), box(7, 9, 0, 9, 15, 16));

    private final MobEffect effect;

    public TrophyBlock(MobEffect effect) {
        super(Properties.of().mapColor(MapColor.GOLD).sound(SoundType.METAL).strength(1.5F).noOcclusion());
        this.effect = effect;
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

    @Override
    public void appendHoverText(ItemStack stack, BlockGetter level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(getDescriptionId() + ".tooltip", RADIUS).withStyle(ChatFormatting.GRAY));
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moving) {
        if (!level.isClientSide && !oldState.is(this)) level.scheduleTick(pos, this, 1);
    }

    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        var center = pos.getCenter();
        for (var player : level.players()) {
            if (!player.isAlive() || player.isSpectator() || player.distanceToSqr(center) > RADIUS * RADIUS) continue;
            var current = player.getEffect(effect);
            // 生命恢复不能提前刷新，否则重叠奖杯会重置回血计时。抗性在到期前续上。
            if (current == null || (effect == MobEffects.DAMAGE_RESISTANCE && current.getAmplifier() == 0
                    && current.endsWithin(INTERVAL - 1))) {
                player.addEffect(new MobEffectInstance(effect, INTERVAL, 0, true, false, true));
            }
        }
        level.scheduleTick(pos, this, INTERVAL);
    }
}
