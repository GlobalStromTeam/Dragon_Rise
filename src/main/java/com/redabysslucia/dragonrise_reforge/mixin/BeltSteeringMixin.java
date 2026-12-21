package com.redabysslucia.dragonrise_reforge.mixin;

import com.redabysslucia.dragonrise_reforge.entity.vehicle.RealismSteering;
import com.atsuishio.superbwarfare.physics.VehiclePhysicsSpec;
import com.atsuishio.superbwarfare.physics.tracked.TrackedDriveController;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import com.atsuishio.superbwarfare.physics.tracked.AnimatedBeltRuntime;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = AnimatedBeltRuntime.class, remap = false)
public abstract class BeltSteeringMixin {
    @Shadow @Final private VehiclePhysicsSpec vehicle;
    @Shadow @Final private TrackedDriveController.Controller driveController;

    @Inject(method = "<init>", at = @At("RETURN"), require = 1)
    private void dr$bindSteering(CallbackInfo ci) {
        ((RealismSteering) (Object) driveController).dr$setRealismSteering(
                ((RealismSteering) (Object) vehicle).dr$realismSteering());
    }
}
