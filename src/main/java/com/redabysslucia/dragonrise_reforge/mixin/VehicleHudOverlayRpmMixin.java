package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.client.overlay.VehicleHudOverlay;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.client.hud.VehicleHUD;
import com.sighs.apricityui.init.Document;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = VehicleHudOverlay.class, remap = false)
public class VehicleHudOverlayRpmMixin {
    // SBW 在 Document.runWithContext 内更新车速，随后统一绘制面板。
    @Inject(method = "update", at = @At("TAIL"), require = 1)
    private void dragonrise$renderRpm(Document document, Player player, VehicleEntity vehicle,
                                      int compatHeight, CallbackInfo ci) {
        VehicleHUD.updateDrivingPanel(document, player, vehicle);
    }
}
