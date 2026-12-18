package com.redabysslucia.dragonrise_reforge.entities.utils;

import com.atsuishio.superbwarfare.data.gun.GunData;
import com.atsuishio.superbwarfare.data.gun.GunProp;
import com.atsuishio.superbwarfare.data.gun.ShootParameters;
import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineType;
import com.atsuishio.superbwarfare.entity.projectile.MissileProjectile;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.network.message.receive.VehicleShootClientMessage;
import com.atsuishio.superbwarfare.tools.MinecraftUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;

import java.util.Locale;

/** A guided launch plays its weapon's clip when the projectile exists, not on trigger pull. */
public final class LauncherFireAnimation {
    private LauncherFireAnimation() {}

    public static boolean usesSpawnTiming(VehicleEntity vehicle, String weapon, GunData gun) {
        if (gun == null || weapon == null
                || !EntityType.getKey(vehicle.getType()).getNamespace().equals("dragonrise_reforge")) return false;
        String key = weapon.toLowerCase(Locale.ROOT);
        if (!key.contains("missile") && !key.contains("cannon")) return false;
        var engine = vehicle.computed().getEngineType();
        if (engine != EngineType.TRACK && engine != EngineType.WHEEL && engine != EngineType.FIXED) return false;
        var projectile = gun.get(GunProp.PROJECTILE).itemId;
        return projectile.endsWith(":wire_guide_missile") || projectile.endsWith(":anti_top_wire_guide_missile")
                || projectile.endsWith(":javelin_missile");
    }

    public static void spawned(ShootParameters shot, Entity projectile) {
        if (!(projectile instanceof MissileProjectile) || !(shot.ammoSupplier instanceof VehicleEntity vehicle)
                || shot.shooter == null) return;
        GunData gun = shot.data;
        for (var entry : vehicle.getGunDataMap().entrySet()) {
            if (entry.getValue() != gun || !usesSpawnTiming(vehicle, entry.getKey(), gun)) continue;
            var shootPos = gun.get(GunProp.SHOOT_POS);
            int count = shootPos.getPositions().size();
            int index = count <= 1 ? 0 : shootPos.getBoundUpWithAmmoAmount()
                    ? Mth.clamp(gun.ammo.get() - 1, 0, count - 1)
                    : Math.floorMod(gun.fireIndex.get(), count);
            MinecraftUtil.sendPacketToTrackingEntity(vehicle,
                    new VehicleShootClientMessage(shot.shooter.getUUID(), vehicle.getUUID(), index, entry.getKey(), false, null));
            return;
        }
    }
}
