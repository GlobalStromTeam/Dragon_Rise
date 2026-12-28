package com.redabysslucia.dragonrise_reforge.powertrain;

import com.atsuishio.superbwarfare.entity.vehicle.model.VehicleSkeleton.BindCube;
import com.atsuishio.superbwarfare.physics.NativeTrackedBeltVisualPlan;
import com.atsuishio.superbwarfare.physics.NativeTrackedPlan;
import com.atsuishio.superbwarfare.physics.NativeTrackedWheelPlan;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;

import java.util.List;
import java.util.function.Function;

/** 用负重轮的实际接触半径校准可见履带的下行段，保留物理轮组和悬挂。 */
public final class TrackGrounding {
    private TrackGrounding() {}

    public static NativeTrackedPlan align(NativeTrackedPlan plan, Function<String, Vec3> pivot,
                                         Function<String, Vector3d> rotation, Function<String, List<BindCube>> cubes) {
        var left = plan.getLeftVisual();
        var right = plan.getRightVisual();
        String l = left.getTemplateBone(), r = right.getTemplateBone();
        var alignedL = alignSide(left, plan.getLeftWheels(), pivot.apply(l), rotation.apply(l), cubes.apply(l));
        var alignedR = alignSide(right, plan.getRightWheels(), pivot.apply(r), rotation.apply(r), cubes.apply(r));
        if (alignedL == left && alignedR == right) return plan;
        return plan.copy(plan.getHull(), plan.getLeftWheels(), plan.getRightWheels(), alignedL, alignedR,
                plan.getDriveConfig(), plan.getHullFriction(), plan.getTrackFriction(), plan.getGravity(), plan.getRenderScale());
    }

    private static NativeTrackedBeltVisualPlan alignSide(NativeTrackedBeltVisualPlan belt,
            List<NativeTrackedWheelPlan> wheels, Vec3 pivot, Vector3d bind, List<BindCube> cubes) {
        if (pivot == null || bind == null || cubes == null || cubes.isEmpty()) return belt;

        // 渲染时 rotationX(seatAngle) 会替换链节的绑定旋转。把平地向上轴转回绑定姿态下的
        // 车体坐标系（模型 X/Z 反号），兼容取自上行段的模板和自身旋转了 90° 的板。
        var up = new Quaterniond().rotationZYX(-bind.z, bind.y, -bind.x)
                .rotateX(belt.getSeatAngle()).transform(new Vector3d(0, 1, 0));
        double bottom = Double.POSITIVE_INFINITY, top = Double.NEGATIVE_INFINITY;
        for (var cube : cubes) {
            var offset = new Vector3d(cube.getCenter()).sub(pivot.x, pivot.y, pivot.z);
            var localUp = cube.getRotation().transformInverse(up, new Vector3d()).absolute();
            double center = offset.dot(up);
            double half = localUp.dot(cube.getHalfExtents());
            bottom = Math.min(bottom, center - half);
            top = Math.max(top, center + half);
        }

        // SBW 的下行路径在轮缘外半个板厚处，轮体接触半径增加的厚度可能小于整块板厚。
        double normal = Double.NEGATIVE_INFINITY;
        for (var wheel : wheels) {
            if (!wheel.isSprung()) continue;
            double pad = wheel.getContactRadiusM() - wheel.getVisualRadiusM();
            normal = Math.max(normal, belt.getThicknessM() * 0.5 - pad - bottom);
        }
        if (!Double.isFinite(normal) || Math.abs(normal - belt.getSeatNormal()) < 0.001) return belt;
        // 虎式等交错轮的接触补偿比可见板厚大。只把多出的距离加在下行段，
        // 避免整圈向外扩张后，履带脱离主动轮和诱导轮。
        var anchors = belt.getAnchorOffsetY();
        double guideNormal = belt.getThicknessM() * 0.5 - top;
        if (normal < guideNormal - 0.001) {
            double lower = normal - guideNormal;
            anchors = anchors.stream().map(y -> y + lower).toList();
            normal = guideNormal;
        }
        return belt.copy(belt.getPlaneX(), belt.getVisibleCount(), belt.getRestPitchM(), belt.getTemplateBone(),
                belt.getThicknessM(), belt.getWidthM(), belt.getSeatAlong(), normal, belt.getSeatAngle(),
                belt.getBeltLengthM(), belt.getRestSagM(), belt.getMaxSagM(), belt.getCrestContactMarginM(),
                anchors, belt.getAnchorOffsetZ(), belt.getSupportYZ(), belt.getHiddenBones());
    }
}
