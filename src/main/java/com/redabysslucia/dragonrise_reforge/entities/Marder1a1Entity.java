package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

public class Marder1a1Entity extends VehicleEntity {
    public static final float REAR_STATION_REST_YAW = 180f;

    public Marder1a1Entity(EntityType<Marder1a1Entity> type, Level level) {
        super(type, level);
    }

    public float getRearStationYaw(float partialTicks) { return getTurretYaw(1, partialTicks); }
}
