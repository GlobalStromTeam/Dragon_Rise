package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.event.ClickEventHandler;
import com.atsuishio.superbwarfare.init.ModKeyMappings;
import com.mojang.blaze3d.platform.InputConstants;
import com.redabysslucia.dragonrise_reforge.client.VehicleNightVision;
import net.minecraftforge.client.event.InputEvent;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** SBW 自动盘旋配置默认也用 J。仅在同键且当前能用夜视时让出这次按键。 */
@Mixin(value = ClickEventHandler.class, remap = false)
public class VehicleNightVisionKeyMixin {
    @Inject(method = "onKeyPressed", at = @At("HEAD"), cancellable = true)
    private void dr$prioritizeVehicleNightVision(InputEvent.Key event, CallbackInfo ci) {
        if (event.getAction() == GLFW.GLFW_PRESS
                && ModKeyMappings.LOITER_CONFIG.matches(event.getKey(), event.getScanCode())
                && VehicleNightVision.matches(InputConstants.getKey(event.getKey(), event.getScanCode()))) {
            ci.cancel();
        }
    }
}
