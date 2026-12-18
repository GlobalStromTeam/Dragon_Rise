package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.util.Mth;
import org.joml.Quaterniond;

public class Marder1a1Entity extends VehicleEntity {
    public static final float REAR_STATION_REST_YAW = 180f;

    public Marder1a1Entity(EntityType<Marder1a1Entity> type, Level level) {
        super(type, level);
        getRotationTransform().put("WeaponStation", tick ->
                getTurretTransform(1, tick).getNormalizedRotation(new Quaterniond()));
        getRotationTransform().put("WeaponStationBarrel", tick ->
                getBarrelTransform(1, tick).getNormalizedRotation(new Quaterniond()));
    }

    public float getRearStationYaw(float partialTicks) {
        return REAR_STATION_REST_YAW + Mth.rotLerp(partialTicks, getTurretYawO(1), getTurretYaw(1));
    }
}
