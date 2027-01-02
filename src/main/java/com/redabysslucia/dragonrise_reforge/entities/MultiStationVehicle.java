package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4d;
import org.joml.Quaterniond;
import org.joml.Vector3d;

import java.util.function.Function;

/** Adapt two SBW 0.8.9.1 controllers to independent hull mounts or a turret-mounted launcher. */
public class MultiStationVehicle extends VehicleEntity {
    private final float mainRestYaw;
    private final float secondaryRestYaw;
    private final boolean linked;

    public MultiStationVehicle(EntityType<?> type, Level level) {
        super(type, level);
        mainRestYaw = type == ModEntities.MI8.get() ? 90 : type == ModEntities.M106.get() ? 180 : 0;
        secondaryRestYaw = type == ModEntities.MI8.get() ? -90 : 0;
        linked = type == ModEntities.BMD_2.get() || type == ModEntities.BMD_3.get();
        if (mainRestYaw != 0) {
            bind("Turret", this::getTurretTransform);
            bind("Barrel", this::getBarrelTransform);
        }
        if (linked || mainRestYaw != 0 || type == ModEntities.WIESEL_TOW.get()) {
            bind("WeaponStation", this::getGunTransform);
            bind("WeaponStationBarrel", this::getPassengerWeaponStationBarrelTransform);
        }
    }

    private void bind(String name, Function<Float, Matrix4d> pose) {
        getPositionTransform().put(name, pose);
        getRotationTransform().put(name, tick -> pose.apply(tick).getNormalizedRotation(new Quaterniond()));
        getVectorTransform().put(name, tick -> {
            var d = pose.apply(tick).transformDirection(new Vector3d(0, 0, 1)).normalize();
            return new Vec3(d.x, d.y, d.z);
        });
    }

    public float mainYaw(float tick) {
        return mainRestYaw + getTurretYaw(tick);
    }

    public float stationYaw(float tick) {
        return linked ? 0 : secondaryRestYaw + Mth.rotLerp(tick, getGunYRotO(), getGunYRot());
    }

    public float stationPitch(float tick) {
        return Mth.lerp(tick, getGunXRotO(), getGunXRot());
    }

    private static Matrix4d move(Matrix4d frame, Vec3 pivot) {
        return pivot == null ? frame : frame.translate(pivot.x, pivot.y, pivot.z);
    }

    @Override
    public Matrix4d getTurretTransform(float tick) {
        return super.getTurretTransform(tick).rotateY(Math.toRadians(mainRestYaw));
    }

    @Override
    public Matrix4d getBarrelTransform(float tick) {
        return move(getTurretTransform(tick), getBarrelPosition()).rotateX(Math.toRadians(getTurretPitch(tick)));
    }

    @Override
    public Matrix4d getGunTransform(float tick) {
        var parent = linked ? getTurretTransform(tick) : getVehicleTransform(tick);
        return move(parent, getPassengerWeaponStationPosition()).rotateY(Math.toRadians(stationYaw(tick)));
    }

    @Override
    public Matrix4d getPassengerWeaponStationBarrelTransform(float tick) {
        return move(getGunTransform(tick), getPassengerWeaponStationBarrelPosition())
                .rotateX(Math.toRadians(stationPitch(tick)));
    }
}
