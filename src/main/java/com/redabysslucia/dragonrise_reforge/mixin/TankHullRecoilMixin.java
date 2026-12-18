package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.data.gun.GunData;
import com.atsuishio.superbwarfare.data.gun.GunProp;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.physics.VehiclePhysics;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Set;

@Mixin(value = VehiclePhysics.class, remap = false)
public abstract class TankHullRecoilMixin {
    @Unique
    private static final Set<String> DR_MODERN_TANKS = Set.of(
            "2s25m", "amx56", "challenger_ds", "chonmaho5", "k1a1", "leopard2a4", "leopard2a7",
            "m10booker", "m1a1hc", "m1a2sepv1", "m1a2sepv2", "merkava_mk4", "project640",
            "strv103", "t72b3", "t80", "t80b", "t90mh", "type100", "vt4a1", "vt4b", "ztd05",
            "ztq15", "ztz59a", "ztz96a", "ztz99a", "ztz99ah", "ztz99bh");

    // Superb supplies the first impulse via the slide (or afterShoot's fallback).
    // Never scale the slide input: add the remaining two directly to the hull.
    @Inject(method = "fireRecoil", at = @At("RETURN"), require = 1)
    private void dr$extraHullImpulse(Entity entity, GunData gun, Vec3 direction, Vec3 point,
                                    int projectileAmount, CallbackInfoReturnable<Boolean> result) {
        if (!(entity instanceof VehicleEntity vehicle) || entity.level().isClientSide
                || gun != vehicle.getGunData("Cannon")) return;
        var id = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        if (id == null || !"dragonrise_reforge".equals(id.getNamespace())
                || !DR_MODERN_TANKS.contains(id.getPath())) return;
        double force = gun.get(GunProp.RECOIL_FORCE);
        if (force < 0.3 || "dragonrise_reforge:gp125".equals(gun.get(GunProp.NAME))) return;
        var physics = vehicle.computed().getPhysics();
        double scale = physics.getRecoilScale();
        if (result.getReturnValueZ() && VehiclePhysics.INSTANCE.drivesRecoilSlide(gun, vehicle)) {
            var tracked = physics.getTracked();
            if (tracked == null || tracked.getBarrelRecoil() == null) return;
            scale = tracked.getBarrelRecoil().getRecoilImpulseNs();
        }
        VehiclePhysics.INSTANCE.impulse(entity, direction.normalize().scale(-2.0 * scale * force), point);
    }
}
