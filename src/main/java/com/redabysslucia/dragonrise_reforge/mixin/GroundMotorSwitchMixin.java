package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.entity.vehicle.engine.EngineControl;
import org.spongepowered.asm.mixin.Mixin;
import com.atsuishio.superbwarfare.physics.ground.GroundEngine;
import com.atsuishio.superbwarfare.physics.ground.GroundTransmissionOutput;
import com.atsuishio.superbwarfare.physics.wheeled.WheelChairControl;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = GroundEngine.class, remap = false)
public abstract class GroundMotorSwitchMixin {
    @Shadow public abstract void stop();

    // SBW starts as soon as a driver is present. Crank on HOLD, never on mounting.
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void dragonrise$ignition(VehicleEntity vehicle, GroundTransmissionOutput transmission,
                                      WheelChairControl chair, CallbackInfo ci) {
        if (EngineControl.appliesTo(vehicle) && EngineControl.state(vehicle) == EngineControl.OFF) {
            stop();
            ci.cancel();
        }
    }
}
