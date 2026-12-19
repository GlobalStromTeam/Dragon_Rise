package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.physics.ground.GroundTransmission;
import com.atsuishio.superbwarfare.physics.ground.GroundTransmissionInput;
import com.atsuishio.superbwarfare.physics.ground.GroundTransmissionOutput;
import com.atsuishio.superbwarfare.physics.ground.ResolvedGroundTransmissionSpec;
import com.redabysslucia.dragonrise_reforge.powertrain.DrivingState;
import com.redabysslucia.dragonrise_reforge.powertrain.GroundDrive;
import com.redabysslucia.dragonrise_reforge.powertrain.Transmission;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Spark 物理线程。自动模式沿用原版 GroundTransmission。手动模式只接管选挡和挡位限速，
 * 保留上游扭矩曲线、变矩器、换向制动、坡道补偿和发动机制动。
 */
@Mixin(value = GroundTransmission.class, remap = false)
public abstract class VehicleEngineTransmissionMixin {
    @Shadow public abstract ResolvedGroundTransmissionSpec getSpec();
    @Shadow private int currentGear;
    @Shadow private int pendingGear;
    @Shadow private double shiftTimerS;
    @Shadow private double shiftCooldownS;
    @Shadow private double smoothedThrottle;
    @Shadow private void beginShift(int targetGear) { throw new AssertionError(); }

    @Unique private GroundDrive.Channel dragonrise$channel;
    @Unique private int dragonrise$manual = Transmission.NONE;

    @ModifyVariable(method = "step", at = @At("HEAD"), argsOnly = true, require = 1)
    private GroundTransmissionInput dragonrise$beginStep(GroundTransmissionInput input) {
        if (dragonrise$channel == null) dragonrise$channel = GroundDrive.channel(getSpec());
        if (dragonrise$channel == null) return input;
        // 每个子步只读取一次指令，避免中途收包使选挡与限速分别使用不同状态。
        DrivingState state = dragonrise$channel.command();
        int previous = dragonrise$manual;
        dragonrise$manual = state == null || state.mode() == DrivingState.Mode.AUTO ? Transmission.NONE
                : state.stalled() ? Transmission.NEUTRAL : state.slot();
        if (previous != dragonrise$manual) {
            shiftTimerS = shiftCooldownS = 0;
            pendingGear = 0;
        }
        if (dragonrise$manual == Transmission.NONE) return input;
        if (dragonrise$manual == Transmission.NEUTRAL || (smoothedThrottle < 0) != Transmission.reverse(dragonrise$manual)) {
            smoothedThrottle = 0;
        }
        if (dragonrise$manual == Transmission.NEUTRAL) currentGear = 0;
        return GroundDrive.filter(input, dragonrise$manual, state.stalled(), getSpec().getDriveKind());
    }

    // 只有上游确认允许接挡后才到这里。刹车、失电和高速换向仍交由上游保护。
    @Inject(method = "updateGearSelection", at = @At("HEAD"), cancellable = true, require = 1)
    private void dragonrise$manualGear(CallbackInfo ci) {
        if (dragonrise$manual == Transmission.NONE) return;
        int target = Transmission.toSbw(dragonrise$manual);
        // 同向换挡沿用原生换挡计时和坡道扭矩保持。原方法会先推进已有换挡再返回。
        if (shiftTimerS > 0 && pendingGear == target) return;
        if (currentGear * target > 0 && currentGear != target) beginShift(target);
        else currentGear = target;
        ci.cancel();
    }

    @Redirect(method = "step", require = 1,
            at = @At(value = "INVOKE", ordinal = 0, target = "Lcom/atsuishio/superbwarfare/physics/ground/ResolvedGroundTransmissionSpec;getMaxForwardSpeedMps()D"))
    private double dragonrise$forwardCap(ResolvedGroundTransmissionSpec spec) {
        double top = spec.getMaxForwardSpeedMps();
        return dragonrise$manual >= 0 && currentGear > 0 ? Math.min(top, spec.gearRedlineSpeedMps(currentGear)) : top;
    }

    @Redirect(method = "step", require = 1,
            at = @At(value = "INVOKE", target = "Lcom/atsuishio/superbwarfare/physics/ground/ResolvedGroundTransmissionSpec;getMaxReverseSpeedMps()D"))
    private double dragonrise$reverseCap(ResolvedGroundTransmissionSpec spec) {
        double top = spec.getMaxReverseSpeedMps();
        return Transmission.reverse(dragonrise$manual) && currentGear < 0
                ? Math.min(top, spec.gearRedlineSpeedMps(currentGear)) : top;
    }

    @Inject(method = "step", at = @At("RETURN"), require = 1)
    private void dragonrise$endStep(GroundTransmissionInput input,
                                    CallbackInfoReturnable<GroundTransmissionOutput> cir) {
        if (dragonrise$channel != null) dragonrise$channel.publish(cir.getReturnValue(), input.getPowered());
    }
}
