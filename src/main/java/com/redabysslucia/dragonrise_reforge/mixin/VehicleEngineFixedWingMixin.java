package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.physics.air.AirCraftAeroSpec;
import com.atsuishio.superbwarfare.physics.air.AirPhysicsSpec;
import com.atsuishio.superbwarfare.physics.air.AirStepContext;
import com.atsuishio.superbwarfare.physics.air.AirWrenchOutput;
import com.atsuishio.superbwarfare.physics.air.FixedWingDynamics;
import com.redabysslucia.dragonrise_reforge.powertrain.FlightDrive;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** I.K. 固定翼模式依靠矢量推力，保留原生阻力、姿态控制和坠毁逻辑。 */
@Mixin(value = FixedWingDynamics.class, remap = false)
public abstract class VehicleEngineFixedWingMixin {
    @Unique private boolean dragonrise$thrustOnly;

    @Inject(method = "<init>", at = @At("RETURN"), require = 1)
    private void dragonrise$init(AirPhysicsSpec spec, CallbackInfo ci) {
        dragonrise$thrustOnly = FlightDrive.thrustOnly(spec);
    }

    // 第一次读取用于跑道升力系数的分母，只改第二次计算实际升力的读取。
    @Redirect(method = "step", require = 1, at = @At(value = "INVOKE", ordinal = 1,
            target = "Lcom/atsuishio/superbwarfare/physics/air/AirCraftAeroSpec;getWingAreaM2()D"))
    private double dragonrise$liftArea(AirCraftAeroSpec aero) {
        return dragonrise$thrustOnly ? 0 : aero.getWingAreaM2();
    }

    @Inject(method = "step", at = @At("TAIL"), require = 1)
    private void dragonrise$compensateWeight(AirStepContext step, AirWrenchOutput out, CallbackInfo ci) {
        if (dragonrise$thrustOnly && step.getDtSeconds() > 0 && !step.getInput().getWreckedOrCritical()) {
            out.getForceWorld().y += (float) (step.getMassKg() * step.getGravity());
        }
    }
}
