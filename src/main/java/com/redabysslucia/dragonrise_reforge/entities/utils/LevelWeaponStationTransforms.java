package com.redabysslucia.dragonrise_reforge.entities.utils;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4d;

/**
 * Legacy helper retained for binary/source compatibility; SBW 0.8.10 handles nested
 * weapon-station turrets natively via the {@code Turrets} array with {@code Parent}.
 */
public final class LevelWeaponStationTransforms {
    private LevelWeaponStationTransforms() {
    }

    public static Matrix4d getGunTransform(VehicleEntity entity, float partialTicks) {
        return entity.getTurretTransform(1, partialTicks);
    }

    public static Matrix4d getBarrelTransform(VehicleEntity entity, float partialTicks) {
        return entity.getBarrelTransform(1, partialTicks);
    }

    public static Vec3 getDirection(VehicleEntity entity, float partialTicks) {
        return entity.getTurretVector(1, partialTicks);
    }
}
