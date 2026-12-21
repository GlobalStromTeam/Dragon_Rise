package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.entity.vehicle.engine.EngineControl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = com.atsuishio.superbwarfare.physics.ground.GroundEngine.Companion.class, remap = false)
public abstract class GroundDriveSwitchMixin {
    // While cranking the motor already owns the audio, but torque is still locked.
    @Inject(method = "canRun", at = @At("HEAD"), cancellable = true)
    private void dragonrise$drive(VehicleEntity vehicle, boolean driver, boolean energy,
                                   CallbackInfoReturnable<Boolean> cir) {
        if (EngineControl.blocksInput(vehicle)) cir.setReturnValue(false);
    }
}
