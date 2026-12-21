package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.entity.vehicle.engine.EngineControl;
import org.spongepowered.asm.mixin.Mixin;
import com.atsuishio.superbwarfare.physics.AirRenderState;
import com.atsuishio.superbwarfare.physics.air.HelicopterEngine;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = HelicopterEngine.class, remap = false)
public abstract class HelicopterMotorSwitchMixin {
    @Shadow private double collective;

    // Let SBW wind down normally (including coast audio) when the switch is off.
    @ModifyVariable(method = "tick", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private boolean dragonrise$powered(boolean pilot, VehicleEntity v, AirRenderState air, boolean original) {
        return pilot && (!EngineControl.appliesTo(v) || EngineControl.state(v) != EngineControl.OFF);
    }

    // Only replace the ignition check, never synthesize forward input for flight.
    @Redirect(method = "tick", at = @At(value = "INVOKE",
            target = "Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;forwardInputDown()Z"))
    private boolean dragonrise$start(VehicleEntity v) {
        return EngineControl.appliesTo(v) ? EngineControl.state(v) != EngineControl.OFF : v.forwardInputDown();
    }

    @Inject(method = "adjustCollective", at = @At("TAIL"))
    private void dragonrise$idle(VehicleEntity v, CallbackInfo ci) {
        if (!EngineControl.appliesTo(v)) return;
        if (EngineControl.state(v) == EngineControl.STARTING) collective = 0.01;
        else if (v.onGround()) collective = Math.max(0.01, collective);
    }
}
