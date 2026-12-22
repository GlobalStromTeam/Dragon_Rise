package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleAutomationController;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.entities.S75DvinaEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = VehicleAutomationController.class, remap = false)
public abstract class S75AutomationMixin {
    @Shadow @Final private VehicleEntity vehicle;

    @Inject(method = "tick$superbwarfare", at = @At("HEAD"), cancellable = true)
    private void dragonrise$airDefense(CallbackInfo ci) {
        if (vehicle instanceof S75DvinaEntity launcher) {
            launcher.tickAirDefense((VehicleAutomationController) (Object) this);
            ci.cancel();
        }
    }
}
