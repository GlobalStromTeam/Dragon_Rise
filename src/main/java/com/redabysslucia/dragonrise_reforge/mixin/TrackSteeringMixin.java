package com.redabysslucia.dragonrise_reforge.mixin;

import com.redabysslucia.dragonrise_reforge.entity.vehicle.RealismSteering;
import com.atsuishio.superbwarfare.physics.VehiclePhysicsSpec;
import com.atsuishio.superbwarfare.physics.tracked.TrackedDriveController;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import com.atsuishio.superbwarfare.physics.tracked.CompiledDrivetrain;

@Mixin(value = TrackedDriveController.Controller.class, remap = false)
public abstract class TrackSteeringMixin {
    // 6eead5cfd8: replace effectivePivot after the stock 48% taper, before left/right mixing.
    // The Kotlin compiler reuses this slot outside this branch.
    @ModifyVariable(method = "resolve", index = 29, require = 1, allow = 1,
            slice = @Slice(from = @At(value = "CONSTANT", args = "doubleValue=0.48")),
            at = @At(value = "STORE", ordinal = 0))
    private double dr$pivot(double original, float throttle, float steer, boolean brake, boolean powered,
                            CompiledDrivetrain drive, double dt, double left, double right,
                            double slope, double hullSpeed, boolean unilateral) {
        if (!((RealismSteering) this).dr$realismSteering()) return original;
        return drive.getPivotSpeedMps() * RealismSteering.authority(hullSpeed);
    }
}
