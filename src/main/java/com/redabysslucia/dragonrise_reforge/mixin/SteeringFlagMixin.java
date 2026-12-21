package com.redabysslucia.dragonrise_reforge.mixin;

import com.redabysslucia.dragonrise_reforge.entity.vehicle.RealismSteering;
import com.atsuishio.superbwarfare.physics.VehiclePhysicsSpec;
import com.atsuishio.superbwarfare.physics.tracked.TrackedDriveController;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(value = {VehiclePhysicsSpec.class, TrackedDriveController.Controller.class}, remap = false)
public abstract class SteeringFlagMixin implements RealismSteering {
    @Unique private boolean dr$realism;

    public boolean dr$realismSteering() { return dr$realism; }
    public void dr$setRealismSteering(boolean enabled) { dr$realism = enabled; }
}
