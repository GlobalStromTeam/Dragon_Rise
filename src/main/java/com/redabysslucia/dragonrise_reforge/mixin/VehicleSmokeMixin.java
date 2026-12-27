package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.entity.projectile.SmokeDecoyEntity;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.entities.TankSmoke;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** SBW does not retain the launcher. Capture it before addFreshEntity, including CAV's custom salvo. */
@Mixin(value = SmokeDecoyEntity.class, remap = false)
public abstract class VehicleSmokeMixin {
    @Unique private boolean dragonrise$vehicleSmoke;

    @Inject(method = "decoyShoot", at = @At("HEAD"))
    private void dragonrise$identify(Entity source, Vec3 direction, float velocity, float spread, CallbackInfo ci) {
        dragonrise$vehicleSmoke = source instanceof VehicleEntity vehicle && vehicle.level() instanceof ServerLevel
                && vehicle.getPassengers().stream().anyMatch(Player.class::isInstance);
    }

    @Inject(method = "onAddedToWorld", at = @At("RETURN"))
    private void dragonrise$added(CallbackInfo ci) {
        if (dragonrise$vehicleSmoke) TankSmoke.add((SmokeDecoyEntity)(Object)this);
    }

    @Inject(method = "onRemovedFromWorld", at = @At("HEAD"))
    private void dragonrise$removed(CallbackInfo ci) {
        if (dragonrise$vehicleSmoke) TankSmoke.remove((SmokeDecoyEntity)(Object)this);
    }
}
