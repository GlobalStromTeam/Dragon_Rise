package com.redabysslucia.dragonrise_reforge.mixin;

import com.redabysslucia.dragonrise_reforge.entities.CivilianNearMiss;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
public abstract class CivilianProjectileMixin {
    // ServerLevel snapshots xOld/yOld/zOld before ticking both vanilla and SBW projectiles.
    @Inject(method = "tickNonPassenger", at = @At("RETURN"))
    private void dragonrise$checkFlyby(Entity entity, CallbackInfo ci) {
        if (entity instanceof Projectile shot) CivilianNearMiss.sweep(shot);
    }
}
