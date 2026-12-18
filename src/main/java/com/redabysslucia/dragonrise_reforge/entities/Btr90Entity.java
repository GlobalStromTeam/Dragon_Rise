package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.entities.utils.Btr90ModelTransforms;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4d;
import org.joml.Quaterniond;
import org.joml.Vector3d;

public class Btr90Entity extends VehicleEntity {
    public Btr90Entity(EntityType<Btr90Entity> type, Level level) {
        super(type, level);
        getPositionTransform().put("MissileRack", this::getMissileRackTransform);
        getVectorTransform().put("MissileRack", this::getMissileRackVector);
        getRotationTransform().put("MissileRack", partialTicks ->
                getMissileRackTransform(partialTicks).getNormalizedRotation(new Quaterniond()));
        getRotationTransform().put("WeaponStation", partialTicks ->
                getTurretTransform(1, partialTicks).getNormalizedRotation(new Quaterniond()));
        getRotationTransform().put("WeaponStationBarrel", partialTicks ->
                getBarrelTransform(1, partialTicks).getNormalizedRotation(new Quaterniond()));
    }

    public float getMissileRackElevation(float partialTicks) {
        return Btr90ModelTransforms.missileElevation(getTurretPitchO(0), getTurretPitch(0), partialTicks);
    }

    public Matrix4d getMissileRackTransform(float partialTicks) {
        return Btr90ModelTransforms.missileRackTransform(
                getTurretTransform(0, partialTicks), getMissileRackElevation(partialTicks));
    }

    public Vec3 getMissileRackVector(float partialTicks) {
        Vector3d direction = getMissileRackTransform(partialTicks)
                .transformDirection(new Vector3d(0, 0, 1)).normalize();
        return new Vec3(direction.x, direction.y, direction.z);
    }
}
