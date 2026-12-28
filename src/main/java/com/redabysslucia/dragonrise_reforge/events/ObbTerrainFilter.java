package com.redabysslucia.dragonrise_reforge.events;

import cn.solarmoon.spark_core.event.NeedsCollisionEvent;
import cn.solarmoon.spark_core.physics.body.CollisionGroups;
import cn.solarmoon.spark_core.physics.level.PhysicsLevel;
import cn.solarmoon.spark_core.physics.terrain.climb.LocalHeightField;
import com.atsuishio.superbwarfare.physics.NativeHullBox;
import com.atsuishio.superbwarfare.physics.NativeHullPlan;
import com.atsuishio.superbwarfare.physics.NativeRootSample;
import com.atsuishio.superbwarfare.physics.TrackedDriveModule;
import com.atsuishio.superbwarfare.physics.terrain.VehicleTerrainKt;
import com.atsuishio.superbwarfare.physics.tracked.TrackWheelRole;
import com.google.common.collect.MapMaker;
import com.jme3.bullet.collision.PhysicsCollisionObject;
import com.jme3.bullet.objects.PhysicsRigidBody;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/** DR 地面载具的车体、炮塔和导轮跳过硬地形碰撞，由悬挂支撑，侵入过深时软回推。 */
@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ObbTerrainFilter {
    // Spark 2 将车体和车轮都归到 PHYSICS_BODY。按刚体实例登记，重装时新旧两代互不影响。
    private static final Set<PhysicsCollisionObject> FILTERED =
            Collections.newSetFromMap(new MapMaker().weakKeys().makeMap());

    private static final double PUSH_START = 0.5;
    private static final double PENETRATION_LIMIT = 1.0;
    private static final double SURFACE_SEARCH_UP = 3.0;
    private static final double MAX_PUSH_DV = 0.3;
    private static final int PUSH_COOLDOWN_STEPS = 3;

    private final PhysicsLevel physics;
    private final PhysicsRigidBody hull;
    private final List<Vector3f> probes = new ArrayList<>();
    private final Vector3f offset = new Vector3f();
    private final LocalHeightField terrain;
    private int cellX, cellZ, refreshIn, cooldown;
    private double baseY;

    /** 车体盒和无悬挂的导轮都在实体根坐标系下固定。只在装配时计算一次探针。 */
    public ObbTerrainFilter(PhysicsLevel physics, PhysicsRigidBody hull, NativeHullPlan plan,
                            TrackedDriveModule tracked, List<PhysicsRigidBody> wheels) {
        this.physics = physics;
        this.hull = hull;
        for (NativeHullBox box : plan.getBoxes()) {
            Vector3d half = box.getHalfExtents();
            probes.add(box.getCenter().get(new Vector3f()));
            for (int i = 0; i < 8; i++) {
                Vector3d p = new Vector3d((i & 1) == 0 ? -half.x : half.x,
                        (i & 2) == 0 ? -half.y : half.y, (i & 4) == 0 ? -half.z : half.z);
                box.getRotation().transform(p).add(box.getCenter());
                probes.add(p.get(new Vector3f()));
            }
        }
        ignoreTerrain(hull);
        if (tracked != null) {
            // TrackedDriveModule.constructOnServerThread 按 allWheels 顺序构建原生刚体。
            var plans = tracked.getPlan().getAllWheels();
            for (int i = 0; i < plans.size(); i++) {
                var wheel = plans.get(i);
                if (wheel.getRole() != TrackWheelRole.IDLER_GUIDE) continue;
                ignoreTerrain(wheels.get(i));
                probes.add(wheel.getHubLocal().get(new Vector3f()).sub(0f, wheel.getVisualRadiusM(), 0f));
            }
        }
        double reach = probes.stream().mapToDouble(Vector3f::length).max().orElse(0);
        terrain = new LocalHeightField(Math.min(32, (int) Math.ceil(reach) + 2));
    }

    public static void ignoreTerrain(PhysicsRigidBody body) {
        body.removeCollideWithGroup(CollisionGroups.TERRAIN);
        FILTERED.add(body);
    }

    /** Spark 的自定义重叠测试也要排除这些配对，保留车车碰撞与移动平台支撑。 */
    @SubscribeEvent
    public static void onNeedsCollision(NeedsCollisionEvent event) {
        if (!event.getShouldCollide()) return;
        var a = event.getPcoA();
        var b = event.getPcoB();
        if ((a.getCollisionGroup() == CollisionGroups.TERRAIN && FILTERED.contains(b))
                || (b.getCollisionGroup() == CollisionGroups.TERRAIN && FILTERED.contains(a))) {
            event.setShouldCollide(false);
        }
    }

    /** 仅在物理线程使用 Spark 的地形快照，与 SBW 的爬坡接触使用相同的平滑高度场。 */
    public void afterSolve(NativeRootSample pose, float massKg) {
        if (cooldown > 0 && --cooldown > 0) return;
        if (!pose.getActive()) return;
        Vec3 origin = pose.getPosition();
        int x = (int) Math.floor(origin.x);
        int z = (int) Math.floor(origin.z);
        if (--refreshIn <= 0 || x != cellX || z != cellZ || Math.abs(origin.y - baseY) >= 0.75) {
            cellX = x;
            cellZ = z;
            baseY = origin.y;
            // 与 SBW 轮组共用载具采样规则，避免可穿透的方块触发车体回推。
            terrain.rebuild(VehicleTerrainKt.vehicleTerrainSamples(physics), x, z, (float) baseY);
            refreshIn = 20;
        }
        double depth = 0.0;
        for (var probe : probes) {
            pose.getRotation().transform(probe, offset);
            double top = terrain.getHeight(origin.x + offset.x, origin.z + offset.z);
            double d = top - (origin.y + offset.y);
            if (d > depth && d <= SURFACE_SEARCH_UP) depth = d;
            if (depth >= PENETRATION_LIMIT) break;
        }
        if (depth <= PUSH_START) return;

        // 0.5 格开始二次增力，1 格达到上限。运动时逆速度方向，静止时沿车体后方。
        double t = Math.min(1.0, (depth - PUSH_START) / (PENETRATION_LIMIT - PUSH_START));
        float impulse = (float) (massKg * MAX_PUSH_DV * t * t);
        Vec3 v = pose.getLinearVelocity();
        if (v.lengthSqr() > 0.15 * 0.15) {
            offset.set((float) v.x, (float) v.y, (float) v.z).normalize().negate();
        } else {
            pose.getRotation().transform(offset.set(0f, 0f, -1f));
        }
        hull.applyCentralImpulse(new com.jme3.math.Vector3f(
                offset.x * impulse, offset.y * impulse, offset.z * impulse));
        cooldown = PUSH_COOLDOWN_STEPS;
    }
}
