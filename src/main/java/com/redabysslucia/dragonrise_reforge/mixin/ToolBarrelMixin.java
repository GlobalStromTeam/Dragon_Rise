package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.client.model.entity.VehicleModelInstance;
import com.atsuishio.superbwarfare.client.renderer.entity.GeoVehicleRenderer;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.redabysslucia.dragonrise_reforge.client.toolgun.BarrelMotion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=GeoVehicleRenderer.class,remap=false)
abstract class ToolBarrelMixin {
    // The renderer consumes both wheel poses and the complete track path from the same solved frame.
    @Inject(method="physicsRender",at=@At("HEAD"),cancellable=true)
    private void dr$runningGear(VehicleEntity vehicle,float tick,org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<com.atsuishio.superbwarfare.physics.VehiclePhysicsRenderState> ci) {
        var state=BarrelMotion.runningGear(vehicle);
        if (state!=null) ci.setReturnValue(state);
    }

    @Inject(method="poseModel",at=@At("RETURN"))
    private void dr$slide(VehicleEntity v,VehicleModelInstance model,float partial,float yaw,PoseStack pose,
                          boolean animate,boolean lod,boolean tick,CallbackInfo ci) {
        if (tick && !lod) BarrelMotion.pose(v,model,partial);
    }
}
