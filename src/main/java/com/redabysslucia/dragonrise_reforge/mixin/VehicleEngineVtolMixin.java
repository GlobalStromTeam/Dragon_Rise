package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.physics.AirRenderState;
import com.atsuishio.superbwarfare.physics.air.HelicopterEngine;
import com.redabysslucia.dragonrise_reforge.entities.utils.VariableEngineVehicle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 固定翼切换到旋翼时只传递一次油门，之后仍由原版处理飞行、悬停、故障及能耗。 */
@Mixin(value = HelicopterEngine.class, remap = false)
public abstract class VehicleEngineVtolMixin {
    @Shadow private double collective;
    @Shadow private boolean running;

    @Inject(method = "tick", at = @At("HEAD"), require = 1)
    private void dragonrise$resume(VehicleEntity vehicle, AirRenderState air, boolean pilot, CallbackInfo ci) {
        if (!(vehicle instanceof VariableEngineVehicle vtol)) return;
        float throttle = vtol.consumeTransferredPower();
        if (pilot && throttle > 0f) {
            collective = throttle;
            running = true;
            vehicle.setHoverMode(!vehicle.onGround());
        }
    }
}
