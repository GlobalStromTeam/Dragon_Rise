package com.redabysslucia.dragonrise_reforge.powertrain;

import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineType;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;

/** 0.8.10 的转向通过物理驱动命令传入，不直接写实体偏航或舵角。 */
public final class Steering {
    private Steering() {}

    public static double demand(VehicleEntity vehicle, double input) {
        if (input == 0 || !AdvancedDriving.ground(vehicle)) return input;
        if (VehiclePowertrain.isStalled(vehicle)) return 0;
        if (vehicle.computed().getEngineType() == EngineType.TRACK
                && DrivingState.manualSlot(vehicle) == Transmission.NEUTRAL) return 0;
        if (vehicle.computed().getEngineType() != EngineType.WHEEL
                || !AdvancedDriving.isHighSpeedSteerLimit()) return input;
        // 上游已有随速度变化的转向响应。仅启用高速转向限制时再收紧轮式车的输入上限。
        double speed = Math.min(1.0, vehicle.getDeltaMovement().horizontalDistance());
        double limit = Math.min(1.0, 1.5 - 1.3 * speed);
        return Math.max(-limit, Math.min(limit, input));
    }

    public static float steerSpeedFactor(PowertrainSpec spec, float rpm) {
        float norm = Math.max(0f, Math.min(1f, (rpm - spec.idleRpm()) / (spec.maxRpm() - spec.idleRpm())));
        return spec.steerSpeedFloor() + (1f - spec.steerSpeedFloor()) * norm;
    }
}
