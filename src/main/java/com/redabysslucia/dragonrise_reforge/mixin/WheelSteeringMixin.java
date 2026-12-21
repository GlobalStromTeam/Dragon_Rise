package com.redabysslucia.dragonrise_reforge.mixin;

import com.redabysslucia.dragonrise_reforge.entity.vehicle.RealismSteering;
import com.atsuishio.superbwarfare.physics.VehiclePhysicsSpec;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import com.atsuishio.superbwarfare.physics.wheeled.WheeledTreeRuntime;
import com.atsuishio.superbwarfare.physics.DriveFrame;
import com.atsuishio.superbwarfare.physics.ground.GroundTransmissionOutput;

@Mixin(value = WheeledTreeRuntime.class, remap = false)
public abstract class WheelSteeringMixin {
    @Shadow @Final private VehiclePhysicsSpec vehicle;
    @Shadow @Final private double maxSteerRad;

    // Replace the speed cap only; retain the tyre grip and rollover limit.
    @Redirect(method = "prepareSteering", require = 1, at = @At(value = "INVOKE",
            target = "Ljava/lang/Math;min(DD)D", ordinal = 1))
    private double dr$wheelLock(double original, double safetyLimit, DriveFrame input, double[] positions,
                                double speed, double dt, GroundTransmissionOutput tx, double casterRate) {
        double cap = ((RealismSteering) (Object) vehicle).dr$realismSteering()
                ? maxSteerRad * RealismSteering.authority(speed) : original;
        return Math.min(cap, safetyLimit);
    }
}
