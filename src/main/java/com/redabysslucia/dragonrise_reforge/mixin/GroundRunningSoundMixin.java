package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.init.ModSounds;
import com.redabysslucia.dragonrise_reforge.powertrain.AdvancedDriving;
import net.minecraft.sounds.SoundEvent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 行走层由附属调度，保留 SBW 的打滑和刹车音。轮椅不参与本附属的换挡和音效系统。 */
@Mixin(targets = "com.atsuishio.superbwarfare.physics.ground.GroundRunningSound$Layer", remap = false)
public abstract class GroundRunningSoundMixin {
    @Shadow @Final private SoundEvent event;

    @Inject(method = "update", at = @At("HEAD"), cancellable = true)
    private void dragonrise$replaceMovementLoops(VehicleEntity vehicle, float target, float pitch, float scale,
                                                CallbackInfo ci) {
        if (!AdvancedDriving.ground(vehicle)) return;
        if (event == ModSounds.TRACK_VEHICLE_STEP.get() || event == ModSounds.WHEEL_VEHICLE_STEP.get()
                || event == ModSounds.VEHICLE_SWIM.get()) {
            ci.cancel();
        }
    }
}
