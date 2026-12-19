package com.redabysslucia.dragonrise_reforge.events;

import cn.solarmoon.spark_core.event.NeedsCollisionEvent;
import cn.solarmoon.spark_core.physics.PhysicsBodies;
import cn.solarmoon.spark_core.physics.PhysicsHost;
import cn.solarmoon.spark_core.physics.body.CollisionGroups;
import com.atsuishio.superbwarfare.api.event.VehiclePhysicsEvent;
import com.atsuishio.superbwarfare.data.vehicle.VehicleData;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.physics.VehiclePhysicsSpec;
import com.atsuishio.superbwarfare.physics.tracked.CompiledTrackSide;
import com.atsuishio.superbwarfare.physics.tracked.CompiledWheel;
import com.atsuishio.superbwarfare.physics.tracked.TrackWheelRole;
import com.atsuishio.superbwarfare.physics.tracked.TrackedVehicleSpec;
import com.jme3.bullet.collision.PhysicsCollisionObject;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 让本模组地面载具（Track / Wheel / WheelChair）由 OBB 编译出来的碰撞体不再与地形碰撞。
 *
 * <p>SBW 的物理载具把 OBB 编译为 Bullet 复合碰撞体，挂在 {@code collisionGroup = CHASSIS} 的
 * 刚体 / 多体碰撞体上（sbw_chassis、炮塔/炮管、炮架 link 碰撞盒等）；轮子和履带链节使用
 * {@code WHEEL} / {@code TRACK_LINK} / 支撑组，不受这里影响，继续提供地面支撑与驱动。
 *
 * <p>Spark Core 在 Bullet 分相过滤回调里（{@code WorldContactEvents.needsCollision}）先做
 * 组掩码与 owner 过滤，再在 Forge 总线派发 {@link NeedsCollisionEvent}；把本车 OBB 碰撞体
 * 与地形组（方块地形 {@code TERRAIN=1}、履带/轮式私有三角网格 {@code TERRAIN_MESH=1<<7}）
 * 之间的 shouldCollide 清掉即可。
 *
 * <p>说明：履带/轮式的 {@code TERRAIN_MESH} 组是 SBW 内部常量
 * （{@code TrackedTerrainCollision.TERRAIN_MESH}，Kotlin internal 会改 JVM 名），这里按位值
 * {@code 1 << 7} 复用。
 */
@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ObbTerrainFilter {

    /** Spark 方块地形组（CollisionGroups.TERRAIN，与 DRIVABLE 同值 1）。 */
    private static final int TERRAIN_GROUP = CollisionGroups.TERRAIN;
    /** SBW 履带/轮式私有地形三角网格组（TrackedTerrainCollision.TERRAIN_MESH）。 */
    private static final int TERRAIN_MESH_GROUP = 1 << 7;

    /** 已启用“OBB 不撞地形”的载具实例 UUID（由 buildSpec 注入标记）。 */
    private static final Set<UUID> MARKED = ConcurrentHashMap.newKeySet();

    /**
     * 本模组履带载具的 IdlerGuide（导轮）碰撞体名。
     * 与 AnimatedBeltRuntime 的命名一致：{@code sbw_anim_<vehicleId>_<left|right>_wheel_<index>}。
     * 导轮不参与 Bullet 地形碰撞，改由 VehicleBodyPenetrationMixin 的 0.75 格软侵入 + 回推处理。
     */
    private static final Set<String> IDLER_COLLIDERS = ConcurrentHashMap.newKeySet();

    private ObbTerrainFilter() {
    }

    /**
     * 由 {@code VehicleEnginePhysicsMixin} 在 {@code VehiclePhysics.buildSpec} 返回时于游戏线程调用。
     * 只标记本模组注册名空间下的地面载具（{@code groundVehicle}/{@code trackedVehicle}），
     * 固定炮台、舰船、空中载具不在此列。
     */
    public static void markIfApplicable(VehicleEntity vehicle, VehiclePhysicsSpec spec) {
        if (vehicle == null || spec == null) return;
        String id = VehicleData.getRegistryId(vehicle.getType());
        if (id == null || !id.startsWith(Dragonrise_reforge.MODID + ":")) return;
        if (!spec.getGroundVehicle() && !spec.getTrackedVehicle()) return;
        MARKED.add(vehicle.getUUID());
        TrackedVehicleSpec tracked = spec.getTrackedSpec();
        if (tracked != null) {
            String vehicleId = tracked.getVehicleId();
            for (CompiledTrackSide side : tracked.getSides().values()) {
                String sideName = side.getSide().name().toLowerCase(Locale.ROOT);
                for (CompiledWheel wheel : side.getWheels()) {
                    if (wheel.getRole() == TrackWheelRole.IDLER_GUIDE) {
                        IDLER_COLLIDERS.add("sbw_anim_" + vehicleId + "_" + sideName + "_wheel_" + wheel.getIndex());
                    }
                }
            }
        }
    }

    /** 供 VehicleBodyPenetrationMixin 判断是否为本模组地面载具的物理规格。 */
    public static boolean isOwnedGroundSpec(VehiclePhysicsSpec spec) {
        if (spec == null) return false;
        String name = spec.getDiagnosticName();
        if (name == null || !name.contains(Dragonrise_reforge.MODID)) return false;
        return spec.getGroundVehicle() || spec.getTrackedVehicle();
    }

    @SubscribeEvent
    public static void onNeedsCollision(NeedsCollisionEvent event) {
        if (!event.getShouldCollide()) return;
        PhysicsCollisionObject a = event.getBodyA();
        PhysicsCollisionObject b = event.getBodyB();
        if ((isOurObb(a) && isTerrain(b)) || (isOurObb(b) && isTerrain(a))
                || (isOurIdlerWheel(a) && isTerrain(b)) || (isOurIdlerWheel(b) && isTerrain(a))) {
            event.setShouldCollide(false);
        }
    }

    /** 本模组已标记地面载具的 IdlerGuide（导轮）碰撞体；它同样不直接撞地形。 */
    private static boolean isOurIdlerWheel(PhysicsCollisionObject body) {
        if (body == null || body.getCollisionGroup() != CollisionGroups.WHEEL) return false;
        String name = PhysicsBodies.getName(body);
        if (name == null || !IDLER_COLLIDERS.contains(name)) return false;
        PhysicsHost owner = PhysicsBodies.getOwner(body);
        return owner instanceof VehicleEntity vehicle && MARKED.contains(vehicle.getUUID());
    }

    /** 物理体移除时清理标记，避免 UUID 集合无限增长。 */
    @SubscribeEvent
    public static void onRemoveBody(VehiclePhysicsEvent.RemoveBody event) {
        MARKED.remove(event.getEntity().getUUID());
    }

    /** 是否为本模组已标记地面载具的 OBB 派生碰撞体（SBW 把 OBB 碰撞体统一放在 CHASSIS 组）。 */
    private static boolean isOurObb(PhysicsCollisionObject body) {
        if (body == null || body.getCollisionGroup() != CollisionGroups.CHASSIS) return false;
        PhysicsHost owner = PhysicsBodies.getOwner(body);
        return owner instanceof VehicleEntity vehicle && MARKED.contains(vehicle.getUUID());
    }

    /** 是否为世界地形碰撞体（Spark 方块地形盒或 SBW 履带/轮式私有地形三角网格）。 */
    private static boolean isTerrain(PhysicsCollisionObject body) {
        if (body == null) return false;
        int group = body.getCollisionGroup();
        return group == TERRAIN_GROUP || group == TERRAIN_MESH_GROUP;
    }
}
