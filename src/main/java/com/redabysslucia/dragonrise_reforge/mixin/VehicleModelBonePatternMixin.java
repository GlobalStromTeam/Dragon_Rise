package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.resource.model.VehicleModelReloadListener;
import com.redabysslucia.dragonrise_reforge.client.animation.VehicleTrackAnimation;
import com.redabysslucia.dragonrise_reforge.utils.EngineSmokeBones;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 在模型烘焙时保留排气、主动轮和诱导轮骨骼。 */
@Mixin(value = VehicleModelReloadListener.class, remap = false)
public class VehicleModelBonePatternMixin {
    @Inject(method = "<clinit>", at = @At("TAIL"))
    private static void dragonrise$preserveVehicleBones(CallbackInfo ci) {
        VehicleModelReloadListener.registerPreservedBonePattern(EngineSmokeBones.BONE_PATTERN_REGEX);
        VehicleModelReloadListener.registerPreservedBonePattern("^antenna_1_[1-4]$");
        VehicleModelReloadListener.registerPreservedBonePattern(VehicleTrackAnimation.GUIDE_BONE_PATTERN);
    }
}
