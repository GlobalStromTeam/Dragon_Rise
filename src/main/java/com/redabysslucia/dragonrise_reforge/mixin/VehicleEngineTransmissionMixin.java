package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.physics.ground.GroundDriveConfig;
import com.atsuishio.superbwarfare.physics.ground.GroundDriveController;
import com.atsuishio.superbwarfare.physics.ground.GroundDriveInput;
import com.atsuishio.superbwarfare.physics.ground.GroundDriveOutput;
import com.redabysslucia.dragonrise_reforge.powertrain.GroundDrive;
import com.redabysslucia.dragonrise_reforge.powertrain.GradeControl;
import com.redabysslucia.dragonrise_reforge.powertrain.Transmission;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 两种地面底盘共用的物理子步。自动挡沿用 SBW 的轮端功率，手动挡限制目标速度。 */
@Mixin(value = GroundDriveController.class, remap = false)
public abstract class VehicleEngineTransmissionMixin {
    @Shadow @Final private GroundDriveConfig config;
    @Shadow private double steer;

    @Unique private GroundDrive.Channel dragonrise$channel;
    @Unique private GroundDrive.Command dragonrise$command;
    @Unique private GradeControl dragonrise$grade;

    @ModifyVariable(method = "step", at = @At("HEAD"), argsOnly = true, require = 1)
    private GroundDriveInput dragonrise$beginStep(GroundDriveInput input) {
        if (dragonrise$channel == null) dragonrise$channel = GroundDrive.channel(config);
        if (dragonrise$channel == null) return input;
        // 在本子步只读一次，避免换挡收包夹在离合过滤与限速之间。
        var command = dragonrise$command = dragonrise$channel.command();
        if (command != null && (command.stalled() || (config.getTracked() && command.disconnected()))) {
            steer = 0; // 断开离合时同时清除上个子步留下的履带差速。
        }
        var filtered = GroundDrive.filter(input, command, config.getTracked());
        if (dragonrise$channel.tuneGrades()) {
            if (dragonrise$grade == null) dragonrise$grade = new GradeControl();
            dragonrise$grade.sample(filtered, command == null ? 0 : command.motionSlope());
        }
        return filtered;
    }

    @Redirect(method = "step", require = 1, at = @At(value = "INVOKE", target =
            "Lcom/atsuishio/superbwarfare/physics/ground/GroundDriveConfig;getMaxForwardSpeedMps()D"))
    private double dragonrise$forwardCap(GroundDriveConfig spec) {
        double top = spec.getMaxForwardSpeedMps();
        var command = dragonrise$command;
        return command != null && command.manual() && command.slot() >= 0 ? Math.min(top, command.speedLimit()) : top;
    }

    @Redirect(method = "step", require = 1, at = @At(value = "INVOKE", target =
            "Lcom/atsuishio/superbwarfare/physics/ground/GroundDriveConfig;getMaxReverseSpeedMps()D"))
    private double dragonrise$reverseCap(GroundDriveConfig spec) {
        double top = spec.getMaxReverseSpeedMps();
        var command = dragonrise$command;
        return command != null && command.manual() && Transmission.reverse(command.slot())
                ? Math.min(top, command.speedLimit()) : top;
    }

    @Inject(method = "step", at = @At("RETURN"), cancellable = true, require = 1)
    private void dragonrise$endStep(GroundDriveInput input, CallbackInfoReturnable<GroundDriveOutput> cir) {
        if (dragonrise$channel == null) return;
        var tx = cir.getReturnValue();
        double slope = input.getForwardSlopeSin();
        boolean hold = false;
        if (dragonrise$grade != null) {
            var tuned = dragonrise$grade.apply(config, input, tx, dragonrise$command);
            if (tuned != tx) cir.setReturnValue(tuned);
            tx = tuned;
            slope = dragonrise$grade.selectionGrade(slope);
            hold = dragonrise$grade.holdUpshift(dragonrise$command);
        }
        var adjusted = dragonrise$channel.adjust(input, tx);
        if (adjusted != tx) cir.setReturnValue(adjusted);
        dragonrise$channel.publish(adjusted, input.getPowered(), slope, hold);
    }
}
