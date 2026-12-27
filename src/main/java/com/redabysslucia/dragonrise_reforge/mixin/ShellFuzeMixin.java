package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.entity.projectile.CannonShellEntity;
import com.atsuishio.superbwarfare.entity.projectile.FastThrowableProjectile;
import com.atsuishio.superbwarfare.entity.projectile.MediumRocketEntity;
import com.atsuishio.superbwarfare.entity.projectile.MortarShellEntity;
import com.redabysslucia.dragonrise_reforge.entities.LoadedFlight;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Cluster and white phosphorus fuzes do independent eight-tick lookaheads after super.tick(). */
@Mixin({CannonShellEntity.class, MediumRocketEntity.class, MortarShellEntity.class})
public abstract class ShellFuzeMixin {
    @ModifyArg(method = "tick()V", index = 1, require = 1, at = @At(value = "INVOKE", remap = false,
            target = "Lnet/minecraft/world/level/ClipContext;<init>(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/level/ClipContext$Block;Lnet/minecraft/world/level/ClipContext$Fluid;Lnet/minecraft/world/entity/Entity;)V"))
    private Vec3 dragonrise$readyEnd(Vec3 end) {
        var shot = (FastThrowableProjectile)(Object)this;
        if (shot.level().isClientSide) return end;
        var start = shot.position();
        if (shot.isRemoved()) return start;
        var delta = end.subtract(start);
        return start.add(delta.scale(LoadedFlight.projectileLimit(shot.level(), start, delta)));
    }

    // Only CannonShellEntity also does a second, view-directed Entity.pick().
    @ModifyArg(method = "tick()V", index = 1, require = 0, at = @At(value = "INVOKE", remap = false,
            target = "Lcom/atsuishio/superbwarfare/tools/TraceTool;findLookingEntity(Lnet/minecraft/world/entity/Entity;D)Lnet/minecraft/world/entity/Entity;"))
    private double dragonrise$readyReach(double reach) {
        var shot = (FastThrowableProjectile)(Object)this;
        if (shot.level().isClientSide) return reach;
        if (shot.isRemoved()) return 0;
        return reach * LoadedFlight.projectileLimit(shot.level(), shot.getEyePosition(1), shot.getViewVector(1).scale(reach));
    }
}
