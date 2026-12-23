package com.redabysslucia.dragonrise_reforge.powertrain;

import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineType;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;

/** 0.8.10 的转向通过物理驱动命令传入，不直接写实体偏航或舵角。 */
public final class Steering {
    private Steering() {}

    /**
     * 地面载具的转向指令（入口 -1~1）。在 SBW 的 {@code computeGroundSteer} 出口统一处理：
     * 熄火/手动空挡切断、轮式高速限舵，以及转速→转向速度倍率。
     */
    public static double demand(VehicleEntity vehicle, double input) {
        if (input == 0 || !AdvancedDriving.ground(vehicle)) return input;
        if (VehiclePowertrain.isStalled(vehicle)) return 0;
        EngineType type = vehicle.computed().getEngineType();
        if (type == EngineType.TRACK
                && DrivingState.manualSlot(vehicle) == Transmission.NEUTRAL) return 0;
        double value = input;
        if (type == EngineType.WHEEL && AdvancedDriving.isHighSpeedSteerLimit()) {
            // 上游已有随速度变化的转向响应。仅启用高速转向限制时再收紧轮式车的输入上限。
            double speed = Math.min(1.0, vehicle.getDeltaMovement().horizontalDistance());
            double limit = Math.min(1.0, 1.5 - 1.3 * speed);
            value = Math.max(-limit, Math.min(limit, value));
        }
        // 转速→转向速度：怠速时按 steer_speed_floor 缩小，转速拉起后很快回到 1（原速）。
        double factor = steerSpeedFactor(vehicle);
        if (type == EngineType.TRACK && vehicle.getActiveDriver() instanceof net.minecraft.world.entity.player.Player) {
            factor = trackedFactor(VehiclePowertrain.signedMps(vehicle) * 3.6,
                    VehiclePowertrain.specFor(vehicle).steerSpeedFloor(), factor);
        }
        return value * factor;
    }

    /**
     * 转向倍率到达 1.0 所需的转速归一化位置（占 idle~redline 区间的比例）。
     * SBW 0.8.10 的 GroundTransmission 原地全油门失速转速约为区间的 21.6%
     * （peakTorqueRpm = idle + 0.48×span，stallFloorRpm = idle + 0.45×(peak-idle)），
     * 旧版线性到红线的曲线在新物理下永远到不了 1，所以满速点前移到 0.20。
     */
    private static final float FULL_SPEED_NORM = 0.20f;

    /** 当前转速对应的转向速度倍率，由同步状态算出，服务端与客户端一致。 */
    public static double steerSpeedFactor(VehicleEntity vehicle) {
        PowertrainSpec spec = VehiclePowertrain.specFor(vehicle);
        return steerSpeedFactor(spec, VehiclePowertrain.instantRpm(vehicle));
    }

    // 履带原地升转不能直接解锁满舵。使用前向速度，忽略侧滑和坡面小幅往返漂移。
    static double trackedFactor(double kmh, double floor, double original) {
        double t = Math.max(0, Math.min(1, (Math.abs(kmh) - 2.5) / 9.5));
        return floor + (original - floor) * t * t * (3 - 2 * t);
    }

    public static float steerSpeedFactor(PowertrainSpec spec, float rpm) {
        float span = spec.maxRpm() - spec.idleRpm();
        float norm = span > 1f
                ? Math.max(0f, Math.min(1f, (rpm - spec.idleRpm()) / span))
                : 1f;
        float t = Math.min(1f, norm / FULL_SPEED_NORM);
        return spec.steerSpeedFloor() + (1f - spec.steerSpeedFloor()) * t;
    }
}
