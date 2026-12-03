package com.redabysslucia.dragonrise_reforge.item;

import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.gameevent.GameEvent;

public final class MilanF1Deployer extends Item {
    public MilanF1Deployer() {
        super(new Properties().rarity(Rarity.EPIC));
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        var player = context.getPlayer();
        if (player == null) return InteractionResult.PASS;
        var level = context.getLevel();
        BlockPos clicked = context.getClickedPos();
        BlockPos target = level.getBlockState(clicked).getCollisionShape(level, clicked).isEmpty()
                ? clicked : clicked.relative(context.getClickedFace());
        if (!player.mayUseItemAt(target, context.getClickedFace(), context.getItemInHand())) {
            return InteractionResult.FAIL;
        }
        if (!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS;

        var launcher = ModEntities.MILAN_F1.get().create(server);
        if (launcher == null) return InteractionResult.FAIL;
        launcher.moveTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5, player.getYRot(), 0);
        if (!server.noCollision(launcher) || !server.addFreshEntity(launcher)) {
            return InteractionResult.FAIL;
        }
        if (!player.getAbilities().instabuild) context.getItemInHand().shrink(1);
        player.awardStat(Stats.ITEM_USED.get(this));
        server.gameEvent(player, GameEvent.ENTITY_PLACE, target);
        return InteractionResult.CONSUME;
    }
}
