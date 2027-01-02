package com.redabysslucia.dragonrise_reforge.item;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

import java.util.List;

/** 火炮沿玩家朝向架设，点击台阶时保留实际接地高度。 */
public final class FixedGunDeployer extends Item {
    private final DeferredHolder<EntityType<?>, ? extends EntityType<? extends VehicleEntity>> type;

    public FixedGunDeployer(DeferredHolder<EntityType<?>, ? extends EntityType<? extends VehicleEntity>> type) {
        super(new Properties().rarity(Rarity.EPIC));
        this.type = type;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable(type.getId().toLanguageKey("info")).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("des.dragonrise_reforge.fixed_gun_deployer").withStyle(ChatFormatting.GRAY));
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        var player = context.getPlayer();
        if (player == null) return InteractionResult.PASS;
        var level = context.getLevel();
        var clicked = context.getClickedPos();
        var face = context.getClickedFace();
        var stack = context.getItemInHand();
        var shape = level.getBlockState(clicked).getCollisionShape(level, clicked);
        var target = shape.isEmpty() ? clicked : clicked.relative(face);
        if (!level.mayInteract(player, target) || !player.mayUseItemAt(target, face, stack)) {
            return InteractionResult.FAIL;
        }
        if (!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS;

        var gun = type.get().create(server);
        if (gun == null) return InteractionResult.FAIL;
        double y = !shape.isEmpty() && face == Direction.UP
                ? clicked.getY() + shape.max(Direction.Axis.Y) : target.getY();
        gun.moveTo(target.getX() + 0.5, y, target.getZ() + 0.5, player.getYRot(), 0);
        if (!server.noCollision(gun) || !server.addFreshEntity(gun)) return InteractionResult.FAIL;

        if (!player.getAbilities().instabuild) stack.shrink(1);
        server.gameEvent(player, GameEvent.ENTITY_PLACE, gun.position());
        return InteractionResult.CONSUME;
    }
}
