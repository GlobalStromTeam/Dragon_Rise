package com.redabysslucia.dragonrise_reforge.util;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.physics.ArticulationSpec;
import com.atsuishio.superbwarfare.physics.CollisionPart;
import com.atsuishio.superbwarfare.physics.SideSuspensionSpec;
import com.atsuishio.superbwarfare.physics.VehiclePhysicsSpec;
import com.atsuishio.superbwarfare.physics.WheelStationSpec;
import com.atsuishio.superbwarfare.physics.water.AmphibiousWaterSpec;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.events.ObbTerrainFilter;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

/**
 * 强制本模组地面载具（非履带）的重心落在全部轮胎/轮站的中心：
 * 即把 Bullet 底座刚体原点移动到所有 {@link WheelStationSpec} 的中心平均值（X/Y/Z 中点）处，
 * 同时保持几何世界位置不变——把碰撞盒、轮站、悬挂侧面、炮塔枢轴、两栖浮力点全部反向平移相同向量。
 *
 * <p>履带载具不走这里：它们的底盘坐标系由 JSON `Physics.Tracked.ChassisOrigin` 决定，
 * 数据里已统一改成所有负重轮（Support 轮）的质心。
 */
public final class GroundComEnforcer {

    private static boolean errorLogged;

    private GroundComEnforcer() {
    }

    /** 由 {@code VehicleEnginePhysicsMixin} 在 {@code VehiclePhysics.buildSpec} 返回时于游戏线程调用。 */
    public static void enforce(VehicleEntity vehicle, VehiclePhysicsSpec spec) {
        if (vehicle == null || spec == null) return;
        if (!ObbTerrainFilter.isOwnedGroundSpec(spec)) return;
        // 履带载具的底盘原点来自编译期 ChassisOrigin（数据已按负重轮质心改写）
        if (spec.getTrackedVehicle()) return;
        List<WheelStationSpec> stations = spec.getWheelStations();
        if (stations == null || stations.isEmpty()) return;

        double sumX = 0.0, sumY = 0.0, sumZ = 0.0;
        for (WheelStationSpec station : stations) {
            Vec3 center = station.getCenter();
            if (!isFinite(center.x) || !isFinite(center.y) || !isFinite(center.z)) return;
            sumX += center.x;
            sumY += center.y;
            sumZ += center.z;
        }
        int count = stations.size();
        Vec3 delta = new Vec3(sumX / count, sumY / count, sumZ / count);
        if (!isFinite(delta.x) || !isFinite(delta.y) || !isFinite(delta.z)) return;
        if (delta.lengthSqr() < 1.0e-10) return;

        try {
            apply(spec, delta);
        } catch (Throwable error) {
            if (!errorLogged) {
                errorLogged = true;
                Dragonrise_reforge.LOGGER.error("Ground COM enforcement failed for {}", spec.getDiagnosticName(), error);
            }
        }
    }

    private static void apply(VehiclePhysicsSpec spec, Vec3 delta) throws Exception {
        // 1) 车体碰撞盒：中心整体 -delta，保持世界位置不变
        List<CollisionPart> newParts = new ArrayList<>();
        Vec3 newHalf = Vec3.ZERO;
        for (CollisionPart part : spec.getCollisionParts()) {
            Vec3 center = part.getCenter().subtract(delta);
            newParts.add(new CollisionPart(
                    part.getHalf(), center, part.getRotation(),
                    part.getObbIndex(), part.getCubeIndex(), part.getHeightFraction()
            ));
            Vec3 ext = new Vec3(
                    Math.abs(center.x) + part.getHalf().x,
                    Math.abs(center.y) + part.getHalf().y,
                    Math.abs(center.z) + part.getHalf().z
            );
            newHalf = new Vec3(
                    Math.max(newHalf.x, ext.x),
                    Math.max(newHalf.y, ext.y),
                    Math.max(newHalf.z, ext.z)
            );
        }
        if (newHalf == Vec3.ZERO || newHalf.lengthSqr() == 0.0) newHalf = spec.getHalf();

        // 2) 轮站：中心 -delta（新原点就是轮站中心平均值，平移后平均值恰为 0）
        List<WheelStationSpec> newStations = new ArrayList<>();
        for (WheelStationSpec station : spec.getWheelStations()) {
            newStations.add(new WheelStationSpec(
                    station.getIndex(), station.getSide(), station.getRole(),
                    station.getCenter().subtract(delta),
                    station.getRadius(), station.getHalfWidth(), station.getHalfLength(),
                    station.getSteerable(), station.getContactRadius(), station.getName(),
                    station.getRigidSuspension(), station.getSuspensionOverride(), station.getDriven()
            ));
        }

        // 3) 侧面支撑面（轮式悬挂探针）
        List<SideSuspensionSpec> newSides = new ArrayList<>();
        for (SideSuspensionSpec side : spec.getSuspensionSides()) {
            newSides.add(new SideSuspensionSpec(
                    side.getSide(),
                    side.getAnchorX() - delta.x,
                    side.getBottomY() - delta.y,
                    side.getCenterZ() - delta.z,
                    side.getHalfWidth(), side.getHalfLength()
            ));
        }

        // 4) 炮塔枢轴（相对底盘原点）；炮管枢轴相对炮塔，无需改动
        ArticulationSpec oldTurret = spec.getTurret();
        ArticulationSpec newTurret = oldTurret == null ? null : new ArticulationSpec(
                oldTurret.getPivot().subtract(delta), oldTurret.getParts(), oldTurret.getAxis(),
                oldTurret.getLowerLimit(), oldTurret.getUpperLimit(), oldTurret.getContinuous(),
                oldTurret.getMaxRateRadPerS(), oldTurret.getMaxAccelRadPerS2(), oldTurret.getMaxTorqueNm(),
                oldTurret.getMountPitchRad(), oldTurret.getMountRollRad()
        );

        // 5) 两栖浮力采样点（相对底盘原点）
        AmphibiousWaterSpec oldAmphibious = spec.getAmphibiousSpec();
        AmphibiousWaterSpec newAmphibious = null;
        if (oldAmphibious != null) {
            List<Vec3> points = new ArrayList<>();
            for (Vec3 point : oldAmphibious.getBuoyancyPointsLocal()) {
                points.add(point.subtract(delta));
            }
            newAmphibious = new AmphibiousWaterSpec(
                    oldAmphibious.getVehicleId(), points, oldAmphibious.getDesignDraftM(),
                    oldAmphibious.getMaxForwardSpeedMps(), oldAmphibious.getMaxBackwardSpeedMps(),
                    oldAmphibious.getMaxYawRateRadPerS(), oldAmphibious.getTracked()
            );
        }

        // 6) 新重心 = 旧重心 + delta
        setField(spec, "localCenter", spec.getLocalCenter().add(delta));
        setField(spec, "collisionParts", newParts);
        setField(spec, "half", newHalf);
        setField(spec, "wheelStations", newStations);
        setField(spec, "suspensionSides", newSides);
        setField(spec, "turret", newTurret);
        setField(spec, "amphibiousSpec", newAmphibious);
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Field field = VehiclePhysicsSpec.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    private static boolean isFinite(double value) {
        return Double.isFinite(value);
    }
}
