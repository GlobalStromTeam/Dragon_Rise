package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.toolgun.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import com.atsuishio.superbwarfare.client.camera.VehicleBoneCamera;
import com.atsuishio.superbwarfare.client.camera.VehicleBoneCamera.RigidView;

@Mixin(value=VehicleBoneCamera.class, remap=false)
abstract class ToolCameraMixin {
    @Inject(method="resolve",at=@At("RETURN"),cancellable=true)
    private static void dr$view(VehicleEntity v,int seat,float tick,boolean zoom,CallbackInfoReturnable<RigidView> ci) {
        dr$move(v,seat,tick,"view",ci);
    }
    @Inject(method="resolveThirdPerson",at=@At("RETURN"),cancellable=true)
    private static void dr$chase(VehicleEntity v,int seat,float tick,CallbackInfoReturnable<RigidView> ci) {
        // Non-bone cameras already consume the edited ThirdPersonCameraPos.
        if (v.seatHasThirdPersonBone(seat)) dr$move(v,seat,tick,"chase",ci);
    }
    @Unique private static void dr$move(VehicleEntity v,int seat,float tick,String key,CallbackInfoReturnable<RigidView> ci) {
        var view=ci.getReturnValue();
        var t=Tuning.of(v);
        if (view!=null && t!=null) ci.setReturnValue(view.copy(view.getPosition().add(t.offset(v,seat,key,tick)),view.getOrientation()));
    }
}
