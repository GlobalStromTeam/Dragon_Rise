package com.redabysslucia.dragonrise_reforge.util;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.tools.OBB;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * 进阶模式的发动机磨损（服务端权威）。
 *
 * <p>伤害按**百分比**扣，一次 {@link #DAMAGE_FRACTION}（25%）：
 * <ul>
 *   <li><b>熄火停转</b>：只在"刚熄火"的那一下扣**最大血量的 50%**，持续熄火不会连续掉血；</li>
 *   <li><b>转速过高</b>：转速踩在 90% 红线以上且没挂到最高挡，累计 {@link #HOT_INTERVAL_TICKS}（5 秒）扣**最大血量的 25%**。</li>
 * </ul>
 * 满血 50 的发动机：熄火 2 次报废，高转 4 次（约 20 秒）报废。
 *
 * <p>伤害路由：车上有 {@code MAIN_ENGINE} 部位就扣 {@code getEngineMaxHealth() × 比例}，
 * 没有这个部位就扣 {@code getMaxHealth() × 比例}（都按最大值算，不是当前值）。
 *
 * <p>只在服务端跑（{@link #tickOne(VehicleEntity)} 由 {@link VehicleShiftJolt} 的实体遍历调用）。
 */
public final class EngineWear {

    /** 熄火停转：扣**最大**发动机血量的 50% */
    private static final float STALL_FRACTION = 0.50f;
    /** 转速过高：扣**最大**发动机血量的 25% */
    private static final float HOT_FRACTION = 0.25f;

    /** 高转磨损：90% 红线以上、非最高挡，累计 5 秒扣一次 */
    private static final float HOT_RPM_RATIO = 0.90f;
    private static final int HOT_INTERVAL_TICKS = 100;

    /** 上一 tick 是否熄火（用于只扣"刚熄火"那一下） */
    private static final Map<VehicleEntity, Boolean> WAS_STALLED = new WeakHashMap<>();
    /** 连续高转累计 tick */
    private static final Map<VehicleEntity, Integer> HOT_PROGRESS = new WeakHashMap<>();
    /** 诊断计数（印到日志里，方便确认是哪一环没触发） */
    private static final Map<VehicleEntity, Integer> DIAG = new WeakHashMap<>();
    /** 诊断打印周期 */
    private static final int DIAG_INTERVAL = 60;
    /** 前 N 次诊断之后再打（600 tick ≈ 30 秒） */
    private static final int DIAG_LIMIT = 10;

    private EngineWear() {
    }

    /**
     * 单车推进（由 {@link VehicleShiftJolt} 的实体遍历调用，不再自己扫世界）。
     * 普通模式内部直接 return，零开销。
     */
    public static void tickOne(VehicleEntity vehicle) {
        // 超转磨损是通用规则（超过该挡最佳换挡转速太久就伤发动机），不限于进阶模式
        tickOverspeed(vehicle);

        if (!AdvancedDriving.isHardcore()) {
            return;
        }

        boolean stalled = VehiclePowertrain.isStalled(vehicle);
        boolean wasStalled = Boolean.TRUE.equals(WAS_STALLED.put(vehicle, stalled));

        int diag = DIAG.merge(vehicle, 1, Integer::sum);
        if (diag % DIAG_INTERVAL == 0 && diag / DIAG_INTERVAL <= DIAG_LIMIT) {
            Dragonrise_reforge.LOGGER.info(
                    "[DR-WEAR] 诊断 id={} slot={} stalled={} gear={} rpm={} enginePart={} hp={}/{}",
                    vehicle.getId(), AdvancedDriving.rawSlot(vehicle.getId()), stalled,
                    VehiclePowertrain.instantGear(vehicle) + 1,
                    (int) VehiclePowertrain.instantRpm(vehicle),
                    hasMainEnginePart(vehicle),
                    vehicle.getMainEngineHealth(), vehicle.getEngineMaxHealth());
        }

        if (stalled) {
            // 只在"刚熄火"的那一拍扣一次 25%，持续熄火不重复扣
            if (!wasStalled) {
                damageEngine(vehicle, STALL_FRACTION);
                Dragonrise_reforge.LOGGER.info("[DR-WEAR] 熄火磨损 id={} -{}%（当前血量）",
                        vehicle.getId(), (int) (STALL_FRACTION * 100));
            }
            HOT_PROGRESS.put(vehicle, 0);
            return;
        }

        // 进阶模式额外惩罚：非最大挡位 + 高转 → 累计 5 秒烧一次（比通用超转更狠）
        int gear = VehiclePowertrain.instantGear(vehicle);
        var spec = VehiclePowertrain.specFor(vehicle);
        var table = com.redabysslucia.dragonrise_reforge.util.VehicleGearTable.of(vehicle);
        int maxGear = Math.max(0, table.length - 1);
        float rpm = VehiclePowertrain.instantRpm(vehicle);
        boolean hot = gear < maxGear && rpm > spec.maxRpm() * HOT_RPM_RATIO;

        if (!hot) {
            HOT_PROGRESS.put(vehicle, 0);
            return;
        }

        int progress = HOT_PROGRESS.getOrDefault(vehicle, 0) + 1;
        if (progress >= HOT_INTERVAL_TICKS) {
            damageEngine(vehicle, HOT_FRACTION);
            progress = 0;
            Dragonrise_reforge.LOGGER.info("[DR-WEAR] 高转磨损 id={} gear={} rpm={} -{}%（当前血量）",
                    vehicle.getId(), gear + 1, (int) rpm, (int) (HOT_FRACTION * 100));
        }
        HOT_PROGRESS.put(vehicle, progress);
    }

    /**
     * 扣血：有 {@code MAIN_ENGINE} 部位就按引擎最大血量的百分比扣部件，没有就按整车最大血量扣主血。
     */
    /** 超过最佳换挡转速多少算"超转" */
    private static final float OVERSPEED_RATIO = 1.05f;
    /** 超转持续多久扣一次（3 秒） */
    private static final int OVERSPEED_TICKS = 60;
    /** 超转扣当前最大血量的比例 */
    private static final float OVERSPEED_FRACTION = 0.25f;
    /** 每辆车累计的超转 tick */
    private static final Map<VehicleEntity, Integer> OVERSPEED_PROGRESS = new WeakHashMap<>();

    /**
     * 通用超转磨损：转速超过**该挡最佳换挡转速**的 105%，持续 3 秒扣 25% 最大血量。
     * 手动挂低挡长时间拉高转、或下坡惯性带着发动机超转，都会触发。
     */
    private static void tickOverspeed(VehicleEntity vehicle) {
        var table = com.redabysslucia.dragonrise_reforge.util.VehicleGearTable.of(vehicle);
        int gear = VehiclePowertrain.instantGear(vehicle);
        var entry = com.redabysslucia.dragonrise_reforge.util.VehicleGearTable.at(table, gear);
        float rpm = VehiclePowertrain.instantRpm(vehicle);

        boolean over = rpm > entry.shiftRpm() * OVERSPEED_RATIO;
        if (!over) {
            OVERSPEED_PROGRESS.put(vehicle, 0);
            return;
        }
        int progress = OVERSPEED_PROGRESS.getOrDefault(vehicle, 0) + 1;
        if (progress >= OVERSPEED_TICKS) {
            progress = 0;
            damageEngine(vehicle, OVERSPEED_FRACTION);
            Dragonrise_reforge.LOGGER.info("[DR-WEAR] 超转磨损 id={} gear={} rpm={} > shiftRpm={} -{}%",
                    vehicle.getId(), gear + 1, (int) rpm, (int) entry.shiftRpm(),
                    (int) (OVERSPEED_FRACTION * 100));
        }
        OVERSPEED_PROGRESS.put(vehicle, progress);
    }

    /**
     * 掉血时播一次引擎受损音（{@code engine_damage} 事件配了 5 个 sample，游戏自己随机挑）。
     * 用 {@code ServerLevel#playSound} 广播，附近玩家都能听到。
     */
    private static void playDamageSound(VehicleEntity vehicle) {
        if (!(vehicle.level() instanceof net.minecraft.server.level.ServerLevel level)) {
            return;
        }
        var event = net.minecraftforge.registries.ForgeRegistries.SOUND_EVENTS.getValue(
                net.minecraft.resources.ResourceLocation.tryParse("dragonrise_reforge:engine_damage"));
        if (event == null) {
            return;
        }
        level.playSound(null, vehicle.getX(), vehicle.getY() + 0.5, vehicle.getZ(),
                event, net.minecraft.sounds.SoundSource.NEUTRAL, 1.0f,
                0.9f + level.getRandom().nextFloat() * 0.2f);
    }

    private static void damageEngine(VehicleEntity vehicle, float fraction) {
        // 判定"有没有发动机部位"用引擎血量本身，而不是 OBB：
        // OBB 检测在部分载具上拿不到 MAIN_ENGINE（甚至返回空列表），一旦漏判就会退回
        // vehicle.hurt()，而载具伤害要过一遍装甲减伤 —— 25% 被削到 2%，看起来就是"没掉血"。
        float engineMax = vehicle.getEngineMaxHealth();
        if (engineMax > 0.1f) {
            float current = vehicle.getMainEngineHealth();
            // 扣的是**最大血量**的百分比，不是当前值 —— 满血 50 时熄火一次就掉 25，两次报废
            float health = Math.max(0f, current - engineMax * fraction);
            vehicle.setMainEngineHealth(health);
            if (health <= 0f) {
                vehicle.setMainEngineDamaged(true);
            }
            Dragonrise_reforge.LOGGER.info("[DR-WEAR] 扣引擎血 id={} {}->{} /{}",
                    vehicle.getId(), current, health, engineMax);
            playDamageSound(vehicle);
            return;
        }
        // 真·没有发动机部位的载具：转成主血量（同样按最大血量比例）
        float maxHealth = Math.max(1f, vehicle.getMaxHealth());
        vehicle.hurt(vehicle.damageSources().generic(), maxHealth * fraction);
        playDamageSound(vehicle);
    }

    /** 这辆车的碰撞箱里有没有 {@code MAIN_ENGINE} 部位。 */
    private static boolean hasMainEnginePart(VehicleEntity vehicle) {
        try {
            for (OBB obb : vehicle.getOBBs()) {
                if (obb != null && obb.part == OBB.Part.MAIN_ENGINE) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
            // 拿不到 OBB 就当没有部位，退回主血量
        }
        return false;
    }
}
