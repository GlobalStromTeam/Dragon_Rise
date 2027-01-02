package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.toolgun.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import com.atsuishio.superbwarfare.data.gun.GunData;
import com.atsuishio.superbwarfare.data.gun.GunProp;

@Mixin(value=GunData.class, remap=false)
abstract class ToolWeaponMixin implements Weapons.Holder {
    @Unique private Weapons dr$weapon;
    public void dr$weapon(Weapons overlay) { dr$weapon=overlay; }

    @Inject(method="get(Lcom/atsuishio/superbwarfare/data/gun/GunProp;)Ljava/lang/Object;",at=@At("RETURN"),cancellable=true)
    private void dr$prop(GunProp<?,?> prop,CallbackInfoReturnable<Object> ci) {
        if (dr$weapon == null) return;
        Object value=dr$weapon.get(((GunData)(Object)this).selectedAmmoType.get(),prop,ci.getReturnValue());
        if (value!=null) ci.setReturnValue(value);
    }
}
