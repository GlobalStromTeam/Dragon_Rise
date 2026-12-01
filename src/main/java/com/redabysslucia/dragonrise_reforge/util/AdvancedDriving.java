package com.redabysslucia.dragonrise_reforge.util;

import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineType;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.client.audio.VehicleAudioSpec;
import com.redabysslucia.dragonrise_reforge.config.DragonriseConfig;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 「载具操作高级模式」的纯逻辑层（两端共用，**零客户端依赖**）。
 *
 * <p>开启后前进不再自动换挡 —— Shift 升一挡、Ctrl 降一挡，并且覆盖：
 * <ul>
 *   <li>SBW 原版的 <b>Ctrl 加力</b>（sprint 输入位 256）；</li>
 *   <li>sbw_addition 的 <b>Shift 慢速模式</b>（它读的是 down 输入位 32，见 {@code SlowDriveBridge.apply}）。</li>
 * </ul>
 * 位屏蔽在客户端做（{@code AdvancedDrivingClient#filterKeys}），这里只负责判定与挡位表。
 *
 * <p><b>生效判定</b>：服务端 FORCE_ON → 开；FORCE_OFF → 关；AUTO → 看客户端配置。
 *
 * <p><b>挡位同步</b>：客户端改挡后发 {@code ManualGearMessage}，服务端把 entityId → gear 存下来。
 * 两端都从这张表读，所以换挡顿挫（服务端）与音效（客户端）看到的是同一个挡位。
 */
public final class AdvancedDriving {

    /** 倒挡槽位 */
    public static final int SLOT_REVERSE = -2;
    /** 空挡槽位 */
    public static final int SLOT_NEUTRAL = -1;
    /** 没有任何记录（仍走自动挡） */
    public static final int SLOT_NONE = -999;

    /**
     * entityId → 挡位槽位。序列是 {@code ... 3 2 1 N R}：
     * <pre>
     *   slot = 0..maxGear  → 前进挡
     *   slot = -1          → N（空挡：油门只拉转速，不推车）
     *   slot = -2          → R（倒挡：W 会被当成倒车输入）
     * </pre>
     */
    private static final Map<Integer, Integer> MANUAL_SLOT = new ConcurrentHashMap<>();

    private AdvancedDriving() {
    }

    // ------------------------------------------------------------------ 开关

    /**
     * 高速转向限制是否生效：由客户端开关独立控制，**不依赖**高级 / 进阶模式。
     *
     * <p>它会改 {@code rudderRot} 与 {@code yRot}，属于物理量；单机下客户端与服务端共用一个配置实例，
     * 联机时服务端读不到客户端 toml（会走 catch 分支返回 false），需要在服务端侧另行放开。
     */
    public static boolean isHighSpeedSteerLimit() {
        DragonriseConfig.SteerModePolicy policy = steerPolicy();
        if (policy == DragonriseConfig.SteerModePolicy.FORCE_ADVANCED) {
            return true;
        }
        if (policy == DragonriseConfig.SteerModePolicy.FORCE_NORMAL) {
            return false;
        }
        try {
            return DragonriseConfig.CLIENT.highSpeedSteerLimit.get();
        } catch (Exception ignored) {
            return false;
        }
    }

    /** 服务端转向策略。 */
    public static DragonriseConfig.SteerModePolicy steerPolicy() {
        try {
            return DragonriseConfig.SERVER.steerModePolicy.get();
        } catch (Exception ignored) {
            return DragonriseConfig.SteerModePolicy.CLIENT;
        }
    }

    /** 转向设置是否被服务端锁定（锁定时客户端开关置灰）。 */
    public static boolean steerForcedByServer() {
        return steerPolicy() != DragonriseConfig.SteerModePolicy.CLIENT;
    }

    /** 服务端策略是否覆盖客户端。 */
    public static boolean forcedByServer() {
        return policy() != DragonriseConfig.AdvancedModePolicy.AUTO;
    }

    public static boolean forcedHardcore() {
        return policy() == DragonriseConfig.AdvancedModePolicy.FORCE_HARDCORE;
    }

    private static DragonriseConfig.AdvancedModePolicy policy() {
        try {
            return DragonriseConfig.SERVER.advancedModePolicy.get();
        } catch (Exception ignored) {
            return DragonriseConfig.AdvancedModePolicy.AUTO;
        }
    }

    /** 高级模式当前是否生效（进阶模式也算生效）。 */
    public static boolean isActive() {
        DragonriseConfig.AdvancedModePolicy policy = policy();
        if (policy == DragonriseConfig.AdvancedModePolicy.FORCE_ON
                || policy == DragonriseConfig.AdvancedModePolicy.FORCE_HARDCORE) {
            return true;
        }
        if (policy == DragonriseConfig.AdvancedModePolicy.FORCE_OFF) {
            return false;
        }
        try {
            return DragonriseConfig.CLIENT.advancedDriving.get();
        } catch (Exception ignored) {
            return false;
        }
    }

    /**
     * 进阶模式：手动换挡更严格、更容易熄火，熄火与高转都会磨损发动机。
     *
     * <p>判定优先级：服务端 {@code FORCE_HARDCORE} → 开；{@code FORCE_ON}/{@code FORCE_OFF} → 关；
     * {@code AUTO} → 客户端「高级模式」+「进阶模式」两个开关同时打开。
     */
    public static boolean isHardcore() {
        DragonriseConfig.AdvancedModePolicy policy = policy();
        if (policy == DragonriseConfig.AdvancedModePolicy.FORCE_HARDCORE) {
            return true;
        }
        if (policy == DragonriseConfig.AdvancedModePolicy.FORCE_ON
                || policy == DragonriseConfig.AdvancedModePolicy.FORCE_OFF) {
            return false;
        }
        try {
            return DragonriseConfig.CLIENT.advancedDriving.get()
                    && DragonriseConfig.CLIENT.hardcoreDriving.get();
        } catch (Exception ignored) {
            return false;
        }
    }

    // ------------------------------------------------------------------ 挡位

    /** 前进挡上限（0 起）。 */
    public static int maxGear(VehicleEntity vehicle) {
        VehicleAudioSpec spec = VehiclePowertrain.specFor(vehicle);
        return Math.max(0, spec.forwardGears() - 1);
    }

    /** 记录的挡位槽位；{@link #SLOT_NONE} 表示没有记录（交给自动挡）。 */
    public static int rawSlot(int entityId) {
        Integer slot = MANUAL_SLOT.get(entityId);
        return slot == null ? SLOT_NONE : slot;
    }

    /**
     * 有效手动挡位：高级模式生效 + 地面载具 + 有记录时返回挡位，否则 -1（走自动挡）。
     */
    /**
     * 有效槽位：高级模式生效 + 地面载具 + 有记录时返回 {@code -2..maxGear}，
     * 否则返回 {@link #SLOT_NONE}（交给自动挡）。
     */
    public static int manualSlot(VehicleEntity vehicle) {
        if (!isActive()) {
            return SLOT_NONE;
        }
        EngineType type = vehicle.computed().getEngineType();
        if (type != EngineType.TRACK && type != EngineType.WHEEL) {
            return SLOT_NONE;
        }
        int slot = rawSlot(vehicle.getId());
        if (slot == SLOT_NONE) {
            return SLOT_NONE;
        }
        return Math.max(SLOT_REVERSE, Math.min(maxGear(vehicle), slot));
    }

    public static void setSlot(int entityId, int slot) {
        MANUAL_SLOT.put(entityId, Math.max(SLOT_REVERSE, slot));
    }

    /** 客户端按键改挡后调用：本地立即生效 + 通知服务端。 */
    public static void applyShift(VehicleEntity vehicle, int nextSlot) {
        int clamped = Math.max(SLOT_REVERSE, Math.min(maxGear(vehicle), nextSlot));
        MANUAL_SLOT.put(vehicle.getId(), clamped);
        com.redabysslucia.dragonrise_reforge.network.message.ManualGearMessage.send(vehicle.getId(), clamped);
    }

    public static void forget(int entityId) {
        MANUAL_SLOT.remove(entityId);
    }
}
