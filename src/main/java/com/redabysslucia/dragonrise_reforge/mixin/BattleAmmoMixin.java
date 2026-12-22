package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.data.gun.GunData;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.entities.ArmedNpc;
import com.redabysslucia.dragonrise_reforge.entities.BattleOrders;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = GunData.class, remap = false)
public abstract class BattleAmmoMixin {
    @Inject(method = "hasInfiniteBackupAmmo", at = @At("HEAD"), cancellable = true)
    private void dragonrise$infinite(Entity shooter, CallbackInfoReturnable<Boolean> cir) {
        if ((shooter instanceof ArmedNpc || shooter instanceof VehicleEntity)
                && BattleOrders.tagged(shooter, "dr_infinite_ammo")) cir.setReturnValue(true);
    }
}
