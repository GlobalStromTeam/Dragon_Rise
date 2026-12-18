package com.redabysslucia.dragonrise_reforge.entities.utils;

import com.atsuishio.superbwarfare.data.gun.GunData;
import com.atsuishio.superbwarfare.data.gun.GunProp;
import com.atsuishio.superbwarfare.data.gun.ShootParameters;
import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineType;
import com.atsuishio.superbwarfare.entity.projectile.CannonShellEntity;
import com.atsuishio.superbwarfare.entity.projectile.GrapeshotEntity;
import com.atsuishio.superbwarfare.entity.projectile.MissileProjectile;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.tools.ParticleTool;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;

import java.util.WeakHashMap;

/** Main guns share SBW's cannon particles; automatic weapons keep their short bone flashes. */
public final class MainGunMuzzleEffects {
    private static final WeakHashMap<GunData, Long> LAST_SHOT = new WeakHashMap<>();

    private MainGunMuzzleEffects() {}

    public static void spawned(ShootParameters shot, Entity projectile) {
        if (!(projectile instanceof CannonShellEntity || projectile instanceof MissileProjectile
                || projectile instanceof GrapeshotEntity)
                || !(shot.ammoSupplier instanceof VehicleEntity vehicle)
                || !EntityType.getKey(vehicle.getType()).getNamespace().equals("dragonrise_reforge")) return;
        var engine = vehicle.computed().getEngineType();
        if (engine != EngineType.TRACK && engine != EngineType.WHEEL && engine != EngineType.FIXED) return;

        // Test all selectable ammo, not just the active round: a gun-launched missile is still a cannon shot.
        var ammo = shot.data.get(GunProp.AMMO_CONSUMER);
        if (ammo == null || ammo.stream().noneMatch(a ->
                a.getAmmo().list.stream().anyMatch(id -> id.startsWith("superbwarfare:large_shell_")))) return;

        // One burst of muzzle particles, even when the ammo spawns multiple pellets.
        long tick = shot.level.getGameTime();
        if (Long.valueOf(tick).equals(LAST_SHOT.put(shot.data, tick))) return;
        boolean lowPressure = vehicle.getGunDataMap().get("100MM_Cannon") == shot.data;
        if (lowPressure) {
            ParticleTool.spawnMediumCannonMuzzleParticles(shot.shootDirection, shot.shootPosition, shot.level, vehicle);
        } else {
            ParticleTool.spawnBigCannonMuzzleParticles(shot.shootDirection, shot.shootPosition, shot.level, vehicle);
        }
    }
}
