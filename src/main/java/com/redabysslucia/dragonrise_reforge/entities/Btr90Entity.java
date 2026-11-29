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
                getGunTransform(partialTicks).getNormalizedRotation(new Quaterniond()));
        getRotationTransform().put("WeaponStationBarrel", partialTicks ->
                getPassengerWeaponStationBarrelTransform(partialTicks).getNormalizedRotation(new Quaterniond()));
    }

    public float getMissileRackElevation(float partialTicks) {
        return Btr90ModelTransforms.missileElevation(getTurretXRotO(), getTurretXRot(), partialTicks);
    }

    public Matrix4d getMissileRackTransform(float partialTicks) {
        return Btr90ModelTransforms.missileRackTransform(
                getTurretTransform(partialTicks), getMissileRackElevation(partialTicks));
    }

    public Vec3 getMissileRackVector(float partialTicks) {
        Vector3d direction = getMissileRackTransform(partialTicks)
                .transformDirection(new Vector3d(0, 0, 1)).normalize();
        return new Vec3(direction.x, direction.y, direction.z);
    }

    // Link the transforms, since SBW's angle normalization reads and writes its own gun yaw.
    @Override
    public Matrix4d getGunTransform(float partialTicks) {
        Matrix4d transform = getTurretTransform(partialTicks);
        Vec3 pivot = getPassengerWeaponStationPosition();
        return pivot == null ? transform : transform.translate(pivot.x, pivot.y, pivot.z);
    }

    @Override
    public Matrix4d getPassengerWeaponStationBarrelTransform(float partialTicks) {
        Vec3 pivot = getPassengerWeaponStationBarrelPosition();
        return getGunTransform(partialTicks).translate(pivot.x, pivot.y, pivot.z)
                .rotateX(Math.toRadians(Mth.lerp(partialTicks, getTurretXRotO(), getTurretXRot())));
    }

    @Override
    public Vec3 getPassengerWeaponStationVector(float partialTicks) {
        Vector3d direction = getPassengerWeaponStationBarrelTransform(partialTicks)
                .transformDirection(new Vector3d(0, 0, 1));
        return new Vec3(direction.x, direction.y, direction.z);
    }
}
