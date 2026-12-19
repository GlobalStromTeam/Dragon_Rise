package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.client.overlay.VehicleHudOverlay;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.client.hud.VehicleHUD;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = VehicleHudOverlay.class, remap = false)
public class VehicleHudOverlayRpmMixin {
    @Inject(
            method = "renderSpeedInfo(Lnet/minecraft/client/gui/GuiGraphics;Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;IIFI)V",
            at = @At("TAIL"),
            require = 1,
            remap = false
    )
    private void dragonrise$renderRpm(GuiGraphics gui, VehicleEntity vehicle, int screenWidth, int screenHeight,
                                      float partialTick, int armorPlateHeight, CallbackInfo ci) {
        VehicleHUD.render(gui, vehicle, screenHeight, partialTick, armorPlateHeight);
    }
}
