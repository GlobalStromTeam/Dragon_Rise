package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.entity.vehicle.model.VehicleBoneRuntime;
import com.atsuishio.superbwarfare.entity.vehicle.model.VehicleSkeleton;
import com.redabysslucia.dragonrise_reforge.entities.PumaEntity;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Mirror the renderer's rack hinges in the gameplay skeleton, including on a dedicated server. */
@Mixin(value = VehicleBoneRuntime.class, remap = false)
public abstract class PumaLauncherPoseMixin {
    @Shadow @Final private VehicleEntity vehicle;

    @Inject(method = "pose(F)Lcom/atsuishio/superbwarfare/entity/vehicle/model/VehicleSkeleton;",
            at = @At("RETURN"), require = 1)
    private void dr$applyPumaLauncherPose(float partialTick, CallbackInfoReturnable<VehicleSkeleton> result) {
        VehicleSkeleton skeleton = result.getReturnValue();
        if (skeleton == null) return;
        if (vehicle instanceof PumaEntity puma) {
            skeleton.rotatePitch("move_missile_rack", puma.missileRackElevation(partialTick) * Mth.DEG_TO_RAD);
        }
    }
}
