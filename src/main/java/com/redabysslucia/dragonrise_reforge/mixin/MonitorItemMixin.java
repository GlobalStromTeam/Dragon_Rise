package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.item.misc.MonitorItem;
import com.redabysslucia.dragonrise_reforge.util.R6Monitor;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** R6 使用独立链路。其他平板的绑定、连接、断开和解绑全部交给 SBW 的 RemoteControl。 */
@Mixin(MonitorItem.class)
public class MonitorItemMixin {
    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void dragonrise$useR6Monitor(Level level, Player player, InteractionHand hand,
                                        CallbackInfoReturnable<InteractionResultHolder<ItemStack>> cir) {
        ItemStack stack = player.getItemInHand(hand);
        if (!R6Monitor.isLinked(stack)) return;
        R6Monitor.use(player, stack);
        cir.setReturnValue(InteractionResultHolder.sidedSuccess(stack, level.isClientSide()));
    }
}
