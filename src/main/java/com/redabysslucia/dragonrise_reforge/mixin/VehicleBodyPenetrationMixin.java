package com.redabysslucia.dragonrise_reforge.mixin;

import cn.solarmoon.spark_core.physics.articulation.MultiBodyQueries;
import com.atsuishio.superbwarfare.physics.CollisionPart;
import com.atsuishio.superbwarfare.physics.VehicleBody;
import com.atsuishio.superbwarfare.physics.VehiclePhysicsRenderState;
import com.atsuishio.superbwarfare.physics.VehiclePhysicsSpec;
import com.atsuishio.superbwarfare.physics.VehicleTreeRuntime;
import com.atsuishio.superbwarfare.physics.tracked.CompiledTrackSide;
import com.atsuishio.superbwarfare.physics.tracked.CompiledWheel;
import com.atsuishio.superbwarfare.physics.tracked.TrackWheelRole;
import com.atsuishio.superbwarfare.physics.tracked.TrackedLocalTerrainController;
import com.atsuishio.superbwarfare.physics.tracked.TrackedRenderState;
import com.atsuishio.superbwarfare.physics.tracked.TrackedSide;
import com.atsuishio.superbwarfare.physics.tracked.TrackedSideRenderState;
import com.atsuishio.superbwarfare.physics.tracked.TrackedTerrainSurface;
import com.atsuishio.superbwarfare.physics.tracked.TrackedVehicleSpec;
import com.atsuishio.superbwarfare.physics.tracked.TrackedWheelRenderPose;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.events.ObbTerrainFilter;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 本模组地面载具的「软侵入」：导轮（IdlerGuide）与 OBB 车体碰撞体已由 {@link ObbTerrainFilter}
 * 从 Bullet 的地形碰撞里摘掉，这里在每个 60 Hz 物理步解算后，用已安装地形面（含斜坡）检查
 * 它们的侵入深度：
 * <ul>
 *   <li>侵入深度 &lt;= 0.5 格：几乎不回推；</li>
 *   <li>0.5 ~ 1.0 格：按平方曲线逐步加大回推（0.5 时趋近 0，1.0 时达到上限）；</li>
 *   <li>&gt;= 1.0 格：保持最大回推力度；向载具质心施加一次反向冲量（移动中沿速度反向，
 *       静止时沿车体后方），并带 3 个物理步冷却防止累积过冲。</li>
 * </ul>
 *
 * <p>检查点：OBB 复合体每个 {@link CollisionPart} 的 8 个角点与中心；导轮取 render state
 * 里对应骨骼的轮心，向下减去半径取轮底点。地形高度用 {@link TrackedTerrainSurface#supportHeightAt}
 * 查询，因此 1~2 格台阶被 ramp 三角面替代后不会误判为侵入。
 */
@Mixin(value = VehicleBody.class, remap = false)
public abstract class VehicleBodyPenetrationMixin {

    /** 最大允许侵入深度，格（米）。 */
    @Unique
    private static final double dr$PENETRATION_LIMIT = 1.0;
    /** 开始回推的侵入深度：0.5 格以下几乎不推。 */
    @Unique
    private static final double dr$PUSH_START = 0.5;
    /** 侵入达到 PENETRATION_LIMIT 时单次回推的 Δv 上限（m/s，每 3 物理步一次）。 */
    @Unique
    private static final double dr$MAX_PUSH_DV = 0.6;
    /** 采样点上方查找地形上表面的范围。 */
    @Unique
    private static final double dr$SURFACE_SEARCH_UP = 2.5;
    /** 一次回推后的冷却物理步数。 */
    @Unique
    private static final int dr$PUSH_COOLDOWN_STEPS = 3;

    @Unique
    private int dr$pushCooldown;
    @Unique
    private boolean dr$penErrorLogged;

    /**
     * onArticulationSolved 是 VehicleBody 每物理步解算后的回调（Spark 物理线程），
     * 此时 runtime 的最新位姿、renderState 的导轮位置与 localTerrain 的已安装地形面都是本步结果。
     */
    @Inject(method = "onArticulationSolved", at = @At("TAIL"), require = 0)
    private void dr$limitPenetration(VehicleTreeRuntime runtime, TrackedLocalTerrainController localTerrain,
                                     CallbackInfo ci) {
        try {
            dr$limitPenetrationInner(runtime, localTerrain);
        } catch (Throwable error) {
            // 物理线程里的异常会打断 Spark 步进；这里只报一次，避免每步刷屏。
            if (!dr$penErrorLogged) {
                dr$penErrorLogged = true;
                Dragonrise_reforge.LOGGER.error("OBB penetration push-back failed", error);
            }
        }
    }

    @Unique
    private void dr$limitPenetrationInner(VehicleTreeRuntime runtime, TrackedLocalTerrainController localTerrain) {
        if (dr$pushCooldown > 0) {
            dr$pushCooldown--;
        }
        if (localTerrain == null) return;
        VehicleBody self = (VehicleBody) (Object) this;
        VehiclePhysicsSpec spec = self.getSpec();
        if (!ObbTerrainFilter.isOwnedGroundSpec(spec)) return;
        TrackedTerrainSurface surface = localTerrain.installedSurface();
        if (surface == null) return;

        MultiBodyQueries.PointState motion = runtime.baseMotion();
        Quaternionf rot = runtime.rotation();
        double px = motion.position().x();
        double py = motion.position().y();
        double pz = motion.position().z();

        double maxDepth = 0.0;

        // 1) OBB 车体碰撞盒：8 个角点 + 中心
        for (CollisionPart part : spec.getCollisionParts()) {
            Vec3 half = part.getHalf();
            Vec3 center = part.getCenter();
            Quaternionf partRot = part.getRotation();
            for (int cx = -1; cx <= 1; cx += 2) {
                for (int cy = -1; cy <= 1; cy += 2) {
                    for (int cz = -1; cz <= 1; cz += 2) {
                        Vector3f p = new Vector3f((float) (cx * half.x), (float) (cy * half.y),
                                (float) (cz * half.z));
                        partRot.transform(p);
                        p.add((float) center.x, (float) center.y, (float) center.z);
                        rot.transform(p);
                        maxDepth = Math.max(maxDepth,
                                dr$depthAt(surface, px + p.x, py + p.y, pz + p.z));
                    }
                }
            }
            Vector3f c = new Vector3f((float) center.x, (float) center.y, (float) center.z);
            rot.transform(c);
            maxDepth = Math.max(maxDepth, dr$depthAt(surface, px + c.x, py + c.y, pz + c.z));
        }

        // 2) 导轮（IdlerGuide）：取 render state 的轮心与半径，用轮底点
        TrackedVehicleSpec tracked = spec.getTrackedSpec();
        VehiclePhysicsRenderState render = self.getRenderState();
        TrackedRenderState tr = render != null ? render.getTracked() : null;
        if (tracked != null && tr != null) {
            for (CompiledTrackSide side : tracked.getSides().values()) {
                TrackedSide sideEnum = side.getSide();
                TrackedSideRenderState rs = sideEnum == TrackedSide.LEFT ? tr.getLeft() : tr.getRight();
                if (rs == null) continue;
                for (CompiledWheel wheel : side.getWheels()) {
                    if (wheel.getRole() != TrackWheelRole.IDLER_GUIDE) continue;
                    for (TrackedWheelRenderPose pose : rs.getWheels()) {
                        if (!pose.getBone().equals(wheel.getBone())) continue;
                        Vector3f p = new Vector3f((float) pose.getX(),
                                (float) (pose.getY() - pose.getRadius()), (float) pose.getZ());
                        rot.transform(p);
                        maxDepth = Math.max(maxDepth,
                                dr$depthAt(surface, px + p.x, py + p.y, pz + p.z));
                        break;
                    }
                }
            }
        }

        if (maxDepth <= dr$PUSH_START || dr$pushCooldown > 0) return;

        // 0.5 格 → 几乎不推；越接近 1.0 格推得越狠（平方曲线）；超过 1.0 保持最大力度
        double t = Math.min(1.0, (maxDepth - dr$PUSH_START) / (dr$PENETRATION_LIMIT - dr$PUSH_START));
        double strength = t * t;
        double dv = dr$MAX_PUSH_DV * strength;
        double vx = motion.velocity().x();
        double vy = motion.velocity().y();
        double vz = motion.velocity().z();
        double speed = Math.sqrt(vx * vx + vy * vy + vz * vz);
        double dx, dy, dz;
        if (speed > 0.15) {
            // 朝运动反方向推回：撞墙→往后，下坠→往上
            dx = -vx / speed;
            dy = -vy / speed;
            dz = -vz / speed;
        } else {
            // 静止时沿车体后方（本地 -Z）
            Vector3f back = new Vector3f(0f, 0f, -1f);
            rot.transform(back);
            dx = back.x;
            dy = back.y;
            dz = back.z;
        }
        double mass = spec.getMassKg();
        Vec3 impulse = new Vec3(dx * mass * dv, dy * mass * dv, dz * mass * dv);
        self.impulse(impulse, null);
        dr$pushCooldown = dr$PUSH_COOLDOWN_STEPS;
    }

    /** 采样点被地形上表面覆盖的深度（米）；不在任何上表面下方时返回 0。 */
    @Unique
    private static double dr$depthAt(TrackedTerrainSurface surface, double x, double y, double z) {
        Double h = surface.supportHeightAt(x, z, y + dr$PUSH_START, y + dr$SURFACE_SEARCH_UP);
        return h == null ? 0.0 : h - y;
    }
}
