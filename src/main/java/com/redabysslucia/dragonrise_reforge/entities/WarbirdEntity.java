package com.redabysslucia.dragonrise_reforge.entities;

import com.redabysslucia.dragonrise_reforge.entities.utils.DragonriseVehicleBase;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4d;

import java.util.List;

/** Each airframe has its own registry key, vehicle data, seat layout and model. */
public final class WarbirdEntity extends DragonriseVehicleBase {
    private double previousWheelOffset;
    private double wheelOffset;

    public WarbirdEntity(EntityType<WarbirdEntity> type, Level level) {
        super(type, level);
    }

    @Override
    public void baseTick() {
        previousWheelOffset = wheelOffset;
        // Ease out of the parked pose after takeoff or when the gear retracts.
        if (!onGround() || getSynchedGearRot() > 0.01f || isInFluidType() || isWreck()) {
            wheelOffset *= 0.75;
            if (Math.abs(wheelOffset) < 1.0e-5) wheelOffset = 0;
        }
        super.baseTick();
    }

    @Override
    public void terrainCompact(List<Vec3> wheels) {
        if (wheels.size() != 3 || !onGround() || getSynchedGearRot() > 0.01f || isInFluidType()) {
            super.terrainCompact(wheels);
            return;
        }

        // TerrainCompat lists the tail contact first, then the two main tire contacts.
        Vec3 tail = wheels.get(0);
        Vec3 main = wheels.get(1); // The left and right contacts share the same Y and Z.
        if (getDeltaMovement().horizontalDistanceSqr() < 0.01 && onLevelSurface(wheels)) {
            setXRot((float) Math.toDegrees(Math.atan2(main.y - tail.y, main.z - tail.z)));
            setZRot(0);
        } else {
            super.terrainCompact(wheels);
        }

        // SBW rotates around the fuselage but the vanilla AABB remains on the runway.
        // Translate the whole vehicle by the height gained by its main wheels.
        double pitch = Math.toRadians(getXRot());
        double pivot = getRotateOffsetHeight();
        wheelOffset = -(pivot + (main.y - pivot) * Math.cos(pitch) - main.z * Math.sin(pitch));
    }

    private boolean onLevelSurface(List<Vec3> wheels) {
        float yaw = getYRot() * Mth.DEG_TO_RAD;
        float cos = Mth.cos(yaw);
        float sin = Mth.sin(yaw);
        for (Vec3 wheel : wheels) {
            double x = getX() + wheel.x * cos - wheel.z * sin;
            double z = getZ() + wheel.z * cos + wheel.x * sin;
            BlockPos floor = BlockPos.containing(x, getY() - 0.01, z);
            var shape = level().getBlockState(floor).getCollisionShape(level(), floor);
            double top = shape.max(Direction.Axis.Y, z - floor.getZ(), x - floor.getX());
            if (Math.abs(floor.getY() + top - getY()) > 0.01) return false;
        }
        return true;
    }

    public double wheelGroundOffset(float partialTick) {
        return Mth.lerp(partialTick, previousWheelOffset, wheelOffset);
    }

    @Override
    public Matrix4d getVehicleYOffsetTransform(float partialTick) {
        var transform = super.getVehicleYOffsetTransform(partialTick);
        return transform.m31(transform.m31() + wheelGroundOffset(partialTick));
    }

    @Override
    public Matrix4d getClientVehicleTransform(float partialTick) {
        var transform = super.getClientVehicleTransform(partialTick);
        return transform.m31(transform.m31() + wheelGroundOffset(partialTick));
    }
}
