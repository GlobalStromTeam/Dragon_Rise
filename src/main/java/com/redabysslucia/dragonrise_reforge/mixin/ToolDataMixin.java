package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.toolgun.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import com.atsuishio.superbwarfare.data.vehicle.DefaultVehicleData;
import com.atsuishio.superbwarfare.data.vehicle.VehicleData;

@Mixin(value=VehicleData.class, remap=false)
abstract class ToolDataMixin {
    @Inject(method="compute()Lcom/atsuishio/superbwarfare/data/vehicle/DefaultVehicleData;", at=@At("RETURN"), cancellable=true)
    private void dr$overlay(CallbackInfoReturnable<DefaultVehicleData> ci) {
        var t = Tuning.of(((VehicleData)(Object)this).vehicle);
        if (t != null) ci.setReturnValue(t.apply(ci.getReturnValue()));
    }
}
