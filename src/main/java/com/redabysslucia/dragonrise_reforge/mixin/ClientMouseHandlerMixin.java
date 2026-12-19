package com.redabysslucia.dragonrise_reforge.mixin;

import com.redabysslucia.dragonrise_reforge.util.R6Monitor;
import com.atsuishio.superbwarfare.event.ClientMouseHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** R6 摄像头跟踪玩家视角，遥控期间保留原始鼠标灵敏度。 */
@Mixin(value = ClientMouseHandler.class, remap = false)
public class ClientMouseHandlerMixin {

    @Inject(method = "changeSensitivity", at = @At("HEAD"), cancellable = true)
    private static void dr$keepSensitivityForR6Drone(double original, CallbackInfoReturnable<Double> cir) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) return;

        ItemStack stack = player.getMainHandItem();
        if (!R6Monitor.isUsing(stack)) return;
        if (com.redabysslucia.dragonrise_reforge.client.R6DroneClientLookup
                .findDrone(player.level(), stack.getOrCreateTag().getString(R6Monitor.LINKED_DRONE)) != null) {
            cir.setReturnValue(original);
        }
    }
}
