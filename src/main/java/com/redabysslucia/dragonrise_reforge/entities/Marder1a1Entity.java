package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import org.joml.Quaterniond;

public class Marder1a1Entity extends VehicleEntity {
    public Marder1a1Entity(EntityType<Marder1a1Entity> type, Level level) {
        super(type, level);
        getRotationTransform().put("WeaponStation", tick ->
                getTurretTransform(1, tick).getNormalizedRotation(new Quaterniond()));
        getRotationTransform().put("WeaponStationBarrel", tick ->
                getBarrelTransform(1, tick).getNormalizedRotation(new Quaterniond()));
    }
}
