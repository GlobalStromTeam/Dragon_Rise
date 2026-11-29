package com.redabysslucia.dragonrise_reforge.util;

import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineInfo;
import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineType;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.client.audio.VehicleAudioSpec;
import com.redabysslucia.dragonrise_reforge.client.audio.VehicleAudioSpecLoader;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;

/**
 * 载具「虚拟动力总成」的纯计算层：转速、挡位、转向速度倍率、换挡顿挫参数。
 *
 * <p>**必须保持零客户端依赖**：这个类会被物理 mixin 在**专用服务器**上调用，
 * 一旦它（或它引用的类）碰到 {@code net.minecraft.client.*}，服务端就会
 * {@code NoClassDefFoundError}。所以它只依赖 SBW 的数据类、原版实体/向量，
 * 以及纯数据的 {@link VehicleAudioSpec}。
 *
 * <p>全部输入都是两端同步的量（{@code POWER}、{@code DeltaMovement}、{@code EngineInfo}、
 * {@code YRot}），所以服务端与客户端算出来的值完全一致，不会两侧预测打架。
 */
public final class VehiclePowertrain {

    /** 判定倒车的速度阈值（m/s） */
    private static final double REVERSE_THRESHOLD_MPS = 0.4;

    private VehiclePowertrain() {
    }

    /**
     * 该车生效的 {@link VehicleAudioSpec}，优先级：
     * <ol>
     *   <li>载具 JSON 的 {@code EngineAudio} 块（可只写 {@code sound}，其余沿用传动类型默认）；</li>
     *   <li>传动类型默认值（Track / Wheel）。</li>
     * </ol>
     *
     * <p>燃气轮机、特殊车型一律走第 1 条：在载具 JSON 里写
     * {@code "EngineAudio": { "sound": "dragonrise_reforge:gas_turbine_engine" }} 即可，
     * 代码里不维护任何车型名单。
     */
    public static VehicleAudioSpec specFor(VehicleEntity vehicle) {
        VehicleAudioSpec custom = VehicleAudioSpecLoader.find(EntityType.getKey(vehicle.getType()));
        if (custom != null) {
            return custom;
        }
        boolean tracked = vehicle.computed().getEngineType() == EngineType.TRACK;
        return tracked ? VehicleAudioSpec.TRACK : VehicleAudioSpec.WHEEL;
    }

    /** 载具数据里的 {@code EngineInfo.MaxForwardSpeedRate}（格/tick）——整条曲线的速度基准。 */
    public static float maxForwardSpeedRate(VehicleEntity vehicle) {
        EngineInfo info = vehicle.getEngineInfo();
        return info instanceof EngineInfo.Wheel wheel ? wheel.getMaxForwardSpeedRate() : 0f;
    }

    /** 顶速（km/h）。 */
    public static double topKmh(VehicleEntity vehicle) {
        return VehicleAudioSpec.topKmh(maxForwardSpeedRate(vehicle));
    }

    /** 带符号车速（米/秒）：速度投影到车体朝向的水平方向，倒车为负。 */
    public static double signedMps(VehicleEntity vehicle) {
        Vec3 motion = vehicle.getDeltaMovement();
        Vec3 look = vehicle.getLookAngle();
        double len = Math.sqrt(look.x * look.x + look.z * look.z);
        if (len < 1.0e-4) {
            return motion.horizontalDistance() * 20.0;
        }
        return (motion.x * look.x + motion.z * look.z) / len * 20.0;
    }

    /**
     * 是否在倒车：行进中看速度方向，静止时看油门意图（这样原地挂 R 也能被识别）。
     * 用「1.5 km/h」作静止阈值，与音效层的判定保持一致。
     */
    public static boolean isReverse(VehicleEntity vehicle) {
        double kmh = signedMps(vehicle) * 3.6;
        if (Math.abs(kmh) >= 1.5) {
            return kmh < 0;
        }
        return vehicle.getPower() < -0.01f;
    }

    /**
     * 当前坡度：垂直速度 / 水平速度（0.25 = 25% 的坡，下坡为负）。
     * 水平速度太小时返回 0，避免静止在斜坡上读出巨大值。
     */
    public static double slope(VehicleEntity vehicle) {
        Vec3 motion = vehicle.getDeltaMovement();
        double horiz = Math.sqrt(motion.x * motion.x + motion.z * motion.z);
        if (horiz < 0.02) {
            return 0.0;
        }
        return motion.y / horiz;
    }

    /**
     * 当前挡位序号（0 起）。上坡按坡度往下压最多 {@link VehicleAudioSpec#CLIMB_MAX_DOWN_SHIFT} 挡，
     * 同一车速下挡位低 → {@link #instantRpm} 算出来的转速就高，形成"爬坡降挡拉高转"。
     */
    public static int instantGear(VehicleEntity vehicle) {
        VehicleAudioSpec spec = specFor(vehicle);
        double mps = signedMps(vehicle);
        float absKmh = (float) Math.abs(mps * 3.6);
        boolean reverse = isReverse(vehicle);
        int gear = spec.gearFor(absKmh, topKmh(vehicle), reverse);
        if (!reverse) {
            int drop = VehicleAudioSpec.climbDownShift(slope(vehicle));
            gear = Math.max(0, gear - drop);
        }
        return gear;
    }

    /**
     * 换挡检测用的挡位编码：前进挡返回 {@code gear}（0 起），倒挡返回 {@code -1 - gear}，
     * 这样 "R1 → 1 挡" 与 "1 挡 → 2 挡" 都能被识别成换挡。
     */
    public static int gearKey(VehicleEntity vehicle) {
        int gear = instantGear(vehicle);
        return isReverse(vehicle) ? (-1 - gear) : gear;
    }

    /** 由当前状态直接算出的转速（不等插值），已包含爬坡降挡带来的高转。 */
    public static float instantRpm(VehicleEntity vehicle) {
        VehicleAudioSpec spec = specFor(vehicle);
        double mps = signedMps(vehicle);
        float absKmh = (float) Math.abs(mps * 3.6);
        boolean reverse = isReverse(vehicle);
        int gear = instantGear(vehicle);
        return spec.rpmFor(absKmh, topKmh(vehicle), gear, reverse, Math.abs(vehicle.getPower()));
    }

    /** 转速决定的转向速度倍率（怠速 ~ 红线）；非地面载具恒为 1。 */
    public static float steerSpeedFactor(VehicleEntity vehicle) {
        EngineType type = vehicle.computed().getEngineType();
        if (type != EngineType.TRACK && type != EngineType.WHEEL) {
            return 1f;
        }
        return specFor(vehicle).steerSpeedFactor(instantRpm(vehicle));
    }
}
