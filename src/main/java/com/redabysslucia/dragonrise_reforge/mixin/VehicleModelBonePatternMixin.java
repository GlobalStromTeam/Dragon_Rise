package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.resource.model.VehicleModelReloadListener;
import com.redabysslucia.dragonrise_reforge.utils.EngineSmokeBones;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 通过 SBW 0.8.10 的注册接口保留排气骨骼，避免每次模型烘焙时复制正则集合。 */
@Mixin(value = VehicleModelReloadListener.class, remap = false)
public class VehicleModelBonePatternMixin {
    @Inject(method = "<clinit>", at = @At("TAIL"))
    private static void dragonrise$preserveEngineSmokeBones(CallbackInfo ci) {
        VehicleModelReloadListener.registerPreservedBonePattern(EngineSmokeBones.BONE_PATTERN_REGEX);
    }
}
