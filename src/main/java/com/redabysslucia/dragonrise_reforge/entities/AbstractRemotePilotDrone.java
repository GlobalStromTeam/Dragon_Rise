package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.entity.vehicle.base.RCEntity;
import com.atsuishio.superbwarfare.init.ModItems;
import com.atsuishio.superbwarfare.init.ModTags;
import com.atsuishio.superbwarfare.item.container.ContainerBlockItem;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.server.level.ServerPlayer;
import kotlinx.serialization.json.JsonObject;
import kotlinx.serialization.json.JsonPrimitive;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.items.ItemHandlerHelper;

/** 0.8.10 用真实乘客维持遥控会话。逻辑武器席位不改变上游用于返回本体的挂乘关系。 */
public abstract class AbstractRemotePilotDrone extends RCEntity {
    public static final String DR_REMOTE_SEAT = "DrRemoteSeat";

    protected AbstractRemotePilotDrone(EntityType<? extends RCEntity> type, Level world) {
        super(type, world);
    }

    protected abstract EntityType<?> dr$containerType();

    public Player getController() {
        return getFirstPassenger() instanceof Player player ? player : null;
    }

    public int dr$remoteSeat(Player player) {
        if (player == null || player.getVehicle() != this || getFirstPassenger() != player) return -1;
        var tag = player.getMainHandItem().getTag();
        int seat = tag == null ? 0 : tag.getInt(DR_REMOTE_SEAT);
        return seat >= 0 && seat < getMaxPassengers() ? seat : 0;
    }

    @Override
    public int getSeatIndex(Entity entity) {
        if (entity instanceof Player player && player.getVehicle() == this && getFirstPassenger() == player) {
            return dr$remoteSeat(player);
        }
        return super.getSeatIndex(entity);
    }

    @Override
    public Entity getNthEntity(int index) {
        Player controller = getController();
        if (controller != null && index > 0 && dr$remoteSeat(controller) == index) return controller;
        return super.getNthEntity(index);
    }

    @Override
    public boolean banHand(LivingEntity entity) {
        return (entity instanceof Player player && dr$remoteSeat(player) >= 0) || super.banHand(entity);
    }

    public int dr$switchRemoteSeat(Player player, int index) {
        int current = dr$remoteSeat(player);
        if (current < 0 || index < 0 || index >= getMaxPassengers() || index == current
                || !player.getMainHandItem().is(ModItems.MONITOR.get())) return current;
        player.getMainHandItem().getOrCreateTag().putInt(DR_REMOTE_SEAT, index);
        player.displayClientMessage(Component.translatable("message.dragonrise_reforge.seat_switched", index + 1), true);
        return index;
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (stack.is(ModItems.MONITOR.get())) {
            if (com.redabysslucia.dragonrise_reforge.util.R6Monitor.isLinked(stack)) return InteractionResult.FAIL;
            var result = super.interact(player, hand);
            if (!level().isClientSide && result.consumesAction()) stack.removeTagKey(DR_REMOTE_SEAT);
            return result;
        }
        if (player.isShiftKeyDown() && stack.is(ModTags.Items.TOOLS_CROWBAR)) {
            if (player instanceof ServerPlayer serverPlayer) {
                if (!getPassengers().isEmpty() || !canBindRemoteControl(serverPlayer)) return InteractionResult.FAIL;
                ItemHandlerHelper.giveItemToPlayer(player, ContainerBlockItem.createInstance(dr$containerType()));
                discard();
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (player.isShiftKeyDown() && stack.isEmpty() && hasMenu() && getContainerSize() > 0 && !getLocked()) {
            if (!level().isClientSide) openMenu(player);
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        return super.interact(player, hand);
    }

    @Override
    public ItemStack getPickResult() {
        return ContainerBlockItem.createInstance(dr$containerType());
    }

    public float dr$cameraYaw(float partialTicks) { return getYaw(partialTicks); }
    public float dr$cameraPitch(float partialTicks) { return getPitch(partialTicks); }

    protected JsonObject dr$cfg() { return computed().getEngineInfo(); }

    public boolean dr$thirdPersonHud() {
        return dr$bool(dr$cfg(), "ThirdPersonHud", false);
    }

    protected static float dr$float(JsonObject cfg, String key, float fallback) {
        if (!(cfg.get(key) instanceof JsonPrimitive value)) return fallback;
        try {
            return Float.parseFloat(value.getContent());
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    protected static boolean dr$bool(JsonObject cfg, String key, boolean fallback) {
        if (!(cfg.get(key) instanceof JsonPrimitive value)) return fallback;
        return Boolean.parseBoolean(value.getContent());
    }
}
