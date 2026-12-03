package com.redabysslucia.dragonrise_reforge.client.event;

import com.atsuishio.superbwarfare.api.event.ClientVehicleFireEvent;
import com.atsuishio.superbwarfare.data.gun.GunData;
import com.atsuishio.superbwarfare.data.gun.GunProp;
import com.atsuishio.superbwarfare.data.gun.ProjectileInfo;
import com.atsuishio.superbwarfare.data.vehicle.subdata.VehicleType;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.github.mcmodderanchor.simplebedrockmodel.v1.particle.data.ParticleEffectDefinition;
import com.github.mcmodderanchor.simplebedrockmodel.v1.particle.resource.ParticleDefinitionLoader;
import com.github.mcmodderanchor.simplebedrockmodel.v1.particle.world.WorldEmitterManager;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * 坦克主炮开火时在地面上扬起的雪暴（Snowstorm）粒子。
 *
 * <p>链路：服务端 {@code VehicleEntity#vehicleShoot} → 广播 {@code VehicleShootClientMessage}
 * → 每个客户端 {@code MinecraftUtil.postEvent} 抛 {@link ClientVehicleFireEvent}。
 * 也就是说这个事件在<b>所有</b>客户端上都会为每一发载具开火抛一次，与是不是自己开炮无关，
 * 所以扬尘只需要挂在客户端事件上，不用自己发包、也不用碰服务端。
 *
 * <p>粒子本体是 {@code assets/dragonrise_reforge/particle_definitions/smoker.json}
 * （基岩版粒子定义，SBM 自带的雪暴解析器加载），这里只负责把发射器丢到世界里：
 * <ul>
 *   <li>位置：载具中心正下方的方块表面（射线向下找地面），不是炮口；</li>
 *   <li>速度：0（发射器本身不移动，粒子自己按 disc 形状向外扩散）。</li>
 * </ul>
 *
 * <p><b>主炮判定</b>（三个条件同时满足，避免机枪/导弹乱扬尘）：
 * <ol>
 *   <li>载具是地面载具（飞机/直升机/飞艇/无人机/船 直接跳过，扬在水里天上没意义）；</li>
 *   <li>弹种是炮弹（{@code superbwarfare:cannon_shell} / {@code small_cannon_shell}），
 *       导弹、火箭、榴弹的弹种名里没有 {@code cannon_shell}；</li>
 *   <li>单发伤害 ≥ {@link #MAIN_CANNON_MIN_DAMAGE}，把同轴/车顶机枪（10 上下）与
 *       小口径机炮（65 上下）排除掉。</li>
 * </ol>
 */
@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID, value = Dist.CLIENT)
public final class TankCannonGroundSmokeHandler {

    /** 粒子定义：assets/dragonrise_reforge/particle_definitions/smoker.json */
    private static final ResourceLocation SMOKE_EFFECT = new ResourceLocation(Dragonrise_reforge.MODID, "smoker");

    /** 弹种 ID 里出现这个片段才算"炮弹"（含 small_cannon_shell） */
    private static final String SHELL_PROJECTILE_KEYWORD = "cannon_shell";

    /** 主炮伤害下限：坦克炮 100~1500，机炮 18~65，机枪 5~40 */
    private static final double MAIN_CANNON_MIN_DAMAGE = 100.0D;

    /**
     * 距离裁剪：SBW 的开火包是 {@code PacketDistributor.ALL} 全服广播，不按距离过滤，
     * 所以远处队友开炮也会在本机收到事件。超过这个距离就不生成，省掉全图的粒子。
     */
    private static final double MAX_DISTANCE_SQR = 128.0D * 128.0D;

    /** 从炮口往下找地面时的射线长度（格）。炮口离地通常 2~3 格，留足余量给俯仰角 */
    private static final double GROUND_RAY_DEPTH = 32.0D;

    /** 同一辆车的重复触发冷却（tick）。主炮装填远大于它，只用来兜住高射速的极端情况 */
    private static final long COOLDOWN_TICKS = 6L;

    /** 冷却表：载具 entityId → 上次扬尘的客户端 gameTime */
    private static final Map<Integer, Long> LAST_SPAWN = new HashMap<>();

    private TankCannonGroundSmokeHandler() {
    }

    @SubscribeEvent
    public static void onClientVehicleFire(ClientVehicleFireEvent event) {
        VehicleEntity vehicle = event.getVehicle();
        if (vehicle == null || vehicle.isWreck()) {
            return;
        }
        if (!(vehicle.level() instanceof ClientLevel level)) {
            return;
        }
        if (!isGroundVehicle(vehicle)) {
            return;
        }

        GunData gun = resolveGunData(vehicle, event);
        if (gun == null || !isMainCannon(gun)) {
            return;
        }

        if (!isNearby(vehicle)) {
            return;
        }

        long now = level.getGameTime();
        if (!tryConsumeCooldown(vehicle.getId(), now)) {
            return;
        }

        ParticleEffectDefinition definition = ParticleDefinitionLoader.getInstance().getDefinition(SMOKE_EFFECT);
        if (definition == null) {
            // 资源重载中/资源包缺文件：这一发就不扬尘，不要在战斗里刷日志
            return;
        }

        Vec3 muzzle = muzzlePosition(vehicle, event);
        if (muzzle == null) {
            return;
        }

        // 只要炮口的 X/Z，Y 换成炮口正下方的地面：扬尘贴着地，不会跟着炮口一起抬到半空
        double groundSurface = groundYUnder(level, muzzle);
        if (Double.isNaN(groundSurface)) {
            // 炮口下方 GROUND_RAY_DEPTH 格内没有方块（仰射打高空 / 悬在深水上）：这一发不扬尘
            return;
        }
        WorldEmitterManager.getInstance()
                .addEmitter(level, new Vec3(muzzle.x, groundSurface, muzzle.z), Vec3.ZERO, definition);
    }

    /**
     * 取本次开火对应的 {@link GunData}。
     *
     * <p>SBW 广播时优先带武器名（{@code "Cannon"} / {@code "Main"} / …），空串时才用 index；
     * index 在部分分支里是炮口序号而不是座位序号，所以最后才用座位兜底。
     */
    @Nullable
    private static GunData resolveGunData(VehicleEntity vehicle, ClientVehicleFireEvent event) {
        String weaponName = event.getWeaponName();
        if (weaponName != null && !weaponName.isEmpty()) {
            GunData byName = vehicle.getGunData(weaponName);
            if (byName != null) {
                return byName;
            }
        }

        Entity shooter = event.getShooter();
        if (shooter != null) {
            GunData bySeat = vehicle.getGunData(shooter);
            if (bySeat != null) {
                return bySeat;
            }
        }

        return vehicle.getGunData(event.getIndex());
    }

    /**
     * 炮口世界坐标（就是 SBW 自己算 shootPos 的那套）。
     *
     * <p>优先按武器名取：服务端 {@code vehicleShoot} 广播时带的就是武器名，按名字取到的
     * {@code GunProp.SHOOT_POS} 与真正开炮那门炮一致；遥控/非骑乘的射手按座位取会取错炮。
     */
    @Nullable
    private static Vec3 muzzlePosition(VehicleEntity vehicle, ClientVehicleFireEvent event) {
        String weaponName = event.getWeaponName();
        if (weaponName != null && !weaponName.isEmpty()) {
            Vec3 byName = vehicle.getShootPos(weaponName, 1.0F);
            if (byName != null) {
                return byName;
            }
        }

        Entity shooter = event.getShooter();
        if (shooter != null) {
            Vec3 byEntity = vehicle.getShootPos(shooter, 1.0F);
            if (byEntity != null) {
                return byEntity;
            }
        }

        return vehicle.getShootPos(event.getIndex(), 1.0F);
    }

    /** 只在本机玩家附近生成（全服广播会收到很远的开火事件）。 */
    private static boolean isNearby(VehicleEntity vehicle) {
        var player = Minecraft.getInstance().player;
        return player != null && player.distanceToSqr(vehicle) <= MAX_DISTANCE_SQR;
    }

    /** 只有地面载具才在地面扬尘。 */
    private static boolean isGroundVehicle(VehicleEntity vehicle) {
        VehicleType type = vehicle.getVehicleType();
        if (type == null) {
            return true;
        }
        return switch (type) {
            case AIRPLANE, HELICOPTER, AIRSHIP, DRONE, BOAT -> false;
            default -> true;
        };
    }

    /** 主炮：炮弹弹种 + 够大的单发伤害。 */
    private static boolean isMainCannon(GunData gun) {
        Double damage = gun.get(GunProp.DAMAGE);
        if (damage == null || damage < MAIN_CANNON_MIN_DAMAGE) {
            return false;
        }

        ProjectileInfo projectile = gun.get(GunProp.PROJECTILE);
        if (projectile == null) {
            return false;
        }
        String projectileId = projectile.getItemId();
        return projectileId != null && projectileId.contains(SHELL_PROJECTILE_KEYWORD);
    }

    /**
     * 求某个点正下方的地面高度（点本身的 Y 只作为射线起点，不参与结果）。
     *
     * <p>射线从 {@code from.y + 0.5} 往下打 {@link #GROUND_RAY_DEPTH} 格，所以炮口抬得再高也能落到地上；
     * 打不到方块（悬空 / 深水）返回 {@link Double#NaN}，调用方跳过这一发。
     */
    private static double groundYUnder(ClientLevel level, Vec3 from) {
        Vec3 start = new Vec3(from.x, from.y + 0.5D, from.z);
        Vec3 end = new Vec3(from.x, from.y - GROUND_RAY_DEPTH, from.z);
        BlockHitResult hit = level.clip(new ClipContext(
                start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, null));
        if (hit.getType() == HitResult.Type.BLOCK) {
            return hit.getLocation().y + 0.02D;
        }
        return Double.NaN;
    }

    /**
     * 同一辆车的冷却判定，顺手清掉过期条目（防止长时间游戏后 map 变大）。
     */
    private static boolean tryConsumeCooldown(int entityId, long now) {
        Iterator<Map.Entry<Integer, Long>> iterator = LAST_SPAWN.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Integer, Long> entry = iterator.next();
            long last = entry.getValue();
            if (now < last || now - last > 400L) {
                iterator.remove();
            }
        }

        Long last = LAST_SPAWN.get(entityId);
        if (last != null && now >= last && now - last < COOLDOWN_TICKS) {
            return false;
        }
        LAST_SPAWN.put(entityId, now);
        return true;
    }
}
