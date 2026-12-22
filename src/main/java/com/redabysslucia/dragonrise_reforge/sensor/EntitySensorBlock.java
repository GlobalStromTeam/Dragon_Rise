package com.redabysslucia.dragonrise_reforge.sensor;

import com.redabysslucia.dragonrise_reforge.init.ModBlocks;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.GameMasterBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;

import java.util.List;

import static net.minecraft.world.level.block.state.properties.BlockStateProperties.POWERED;

public final class EntitySensorBlock extends BaseEntityBlock implements GameMasterBlock {
    public EntitySensorBlock() {
        super(Properties.of().strength(-1, 3600000).sound(SoundType.METAL).noLootTable().pushReaction(PushReaction.BLOCK));
        registerDefaultState(defaultBlockState().setValue(POWERED, false));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(POWERED);
    }

    @Override public RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
    @Override public boolean isSignalSource(BlockState state) { return true; }

    @Override public int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return state.getValue(POWERED) ? 15 : 0;
    }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new EntitySensorBlockEntity(pos, state);
    }

    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, ModBlocks.ENTITY_SENSOR_TYPE.get(), EntitySensorBlockEntity::tick);
    }

    @Override public void appendHoverText(ItemStack stack, BlockGetter level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("spawner.dragonrise_reforge.tooltip").withStyle(ChatFormatting.GRAY));
        lines.add(SensorCommands.text("tooltip").withStyle(ChatFormatting.LIGHT_PURPLE));
    }

    @Override public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                           InteractionHand hand, BlockHitResult hit) {
        if (!player.canUseGameMasterBlocks()) return InteractionResult.PASS;
        if (player instanceof ServerPlayer editor && level.getBlockEntity(pos) instanceof EntitySensorBlockEntity sensor)
            SensorPackets.open(editor, sensor, null, "");
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
