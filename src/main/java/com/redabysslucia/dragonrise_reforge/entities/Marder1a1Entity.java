package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.util.Mth;
import org.joml.Matrix4d;
import org.joml.Quaterniond;

public class Marder1a1Entity extends VehicleEntity {
    public static final float REAR_STATION_REST_YAW = 180f;

    public Marder1a1Entity(EntityType<Marder1a1Entity> type, Level level) {
        super(type, level);
        getRotationTransform().put("WeaponStation", tick ->
                getGunTransform(tick).getNormalizedRotation(new Quaterniond()));
        getRotationTransform().put("WeaponStationBarrel", tick ->
                getPassengerWeaponStationBarrelTransform(tick).getNormalizedRotation(new Quaterniond()));
    }

    @Override
    public Matrix4d getGunTransform(float partialTicks) {
        var station = getPassengerWeaponStationPosition();
        Matrix4d hull = getVehicleTransform(partialTicks);
        if (station != null) hull.translate(station.x, station.y, station.z);
        return hull.rotateY(Math.toRadians(getRearStationYaw(partialTicks)));
    }

    public float getRearStationYaw(float partialTicks) {
        return REAR_STATION_REST_YAW + Mth.rotLerp(partialTicks, getGunYRotO(), getGunYRot());
    }

    @Override
    public void adjustWeaponControllerAngle() {
        // SBW otherwise adds turretYRotLock when the gunner's seat is empty.
        if (getNthEntity(getPassengerWeaponStationControllerIndex()) != null) {
            super.adjustWeaponControllerAngle();
        }
    }
}
