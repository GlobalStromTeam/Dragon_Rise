package com.redabysslucia.dragonrise_reforge.spawner;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;

import java.util.List;

import static net.minecraft.world.level.block.state.properties.BlockStateProperties.POWERED;

/** Map-making block. The power latch is part of the saved block state, not a ticking timer. */
public final class ScriptSpawnerBlock extends BaseEntityBlock implements GameMasterBlock {
    final boolean vehicle;

    public ScriptSpawnerBlock(boolean vehicle) {
        super(Properties.of().strength(-1, 3600000).sound(SoundType.METAL).noLootTable().pushReaction(PushReaction.BLOCK));
        this.vehicle = vehicle;
        registerDefaultState(defaultBlockState().setValue(POWERED, false));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(POWERED);
    }

    @Override public RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ScriptSpawnerBlockEntity(pos, state);
    }

    @Override public void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighbor,
                                          BlockPos from, boolean moving) {
        if (!(level instanceof ServerLevel server)) return;
        boolean powered = level.hasNeighborSignal(pos);
        if (powered == state.getValue(POWERED)) return;
        level.setBlock(pos, state.setValue(POWERED, powered), Block.UPDATE_CLIENTS);
        if (powered && level.getBlockEntity(pos) instanceof ScriptSpawnerBlockEntity spawner)
            spawner.fire(server, ScriptSpawnerEvent.Cause.REDSTONE);
    }

    @Override public void appendHoverText(ItemStack stack, BlockGetter level, List<Component> lines, TooltipFlag flag) {
        lines.add(SpawnerCommands.text("tooltip").withStyle(ChatFormatting.GRAY));
        lines.add(SpawnerCommands.text("inputs").withStyle(vehicle ? ChatFormatting.GOLD : ChatFormatting.AQUA));
    }

    @Override public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                           InteractionHand hand, BlockHitResult hit) {
        if (!player.canUseGameMasterBlocks()) return InteractionResult.PASS;
        if (player instanceof ServerPlayer editor && level.getBlockEntity(pos) instanceof ScriptSpawnerBlockEntity spawner)
            SpawnerPackets.open(editor, spawner, null);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
