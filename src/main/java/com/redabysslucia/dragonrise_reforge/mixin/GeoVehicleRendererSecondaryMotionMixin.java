package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.client.model.entity.VehicleModelInstance;
import com.atsuishio.superbwarfare.client.renderer.entity.GeoVehicleRenderer;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.redabysslucia.dragonrise_reforge.client.secondarymotion.VehicleSecondaryMotionRuntime;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 在 GeoVehicleRenderer.poseModel 末尾统一注入龙腾载具客户端二级骨骼物理
 * （背包/箱子摆动、多节鞭状天线、多节柔性伪装网波浪飘动），对所有配置了
 * assets/<ns>/vehicle_secondary_motion/<id>.json 的载具自动生效。
 */
@Mixin(value = GeoVehicleRenderer.class, remap = false)
public abstract class GeoVehicleRendererSecondaryMotionMixin {

    @Inject(method = "poseModel", at = @At("TAIL"), remap = false, require = 0)
    private void dragonrise$applySecondaryMotion(
            VehicleEntity entity,
            VehicleModelInstance instance,
            float partialTicks,
            float entityYaw,
            PoseStack poseStack,
            boolean animate,
            boolean isLOD,
            boolean tickAnimation,
            CallbackInfo ci
    ) {
        if (!animate || isLOD) return;
        VehicleSecondaryMotionRuntime.apply(entity, instance, partialTicks, isLOD, tickAnimation);
    }
}
