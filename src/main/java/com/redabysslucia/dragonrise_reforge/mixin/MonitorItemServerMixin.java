package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.item.misc.MonitorItem;
import com.redabysslucia.dragonrise_reforge.entities.special.R6DroneEntity;
import com.redabysslucia.dragonrise_reforge.util.R6DroneMonitorHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Handles right-click toggle/unlink for DragonRise's standalone {@link R6DroneEntity}
 * on SBW 0.8.10's {@link MonitorItem#use}.
 */
@Mixin(MonitorItem.class)
public class MonitorItemServerMixin {

    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void dr$handleR6DroneUse(Level level, Player player, InteractionHand hand,
                                     CallbackInfoReturnable<InteractionResultHolder<ItemStack>> cir) {
        ItemStack stack = player.getItemInHand(hand);
        CompoundTag tag = stack.getTag();
        if (tag == null || !tag.getBoolean(R6DroneMonitorHelper.LINKED)) {
            return;
        }
        String linked = tag.getString(R6DroneMonitorHelper.LINKED_DRONE);
        if (linked.isEmpty()) {
            return;
        }
        if (level instanceof ServerLevel serverLevel) {
            if (R6DroneEntity.findServerDrone(serverLevel, linked) == null) {
                R6DroneMonitorHelper.disLink(stack, player);
                return;
            }
            if (player.isShiftKeyDown()) {
                R6DroneMonitorHelper.disLink(stack, player);
                player.displayClientMessage(Component.translatable("tips.superbwarfare.monitor.unlinked"), true);
            } else {
                tag.putBoolean(R6DroneMonitorHelper.USING, !tag.getBoolean(R6DroneMonitorHelper.USING));
            }
        }
        cir.setReturnValue(InteractionResultHolder.sidedSuccess(stack, level.isClientSide()));
    }
}
