package com.redabysslucia.dragonrise_reforge.powertrain;

import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineType;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.powertrain.DrivingState.Mode;

/** 离合滑摩与动力通断。自动模式允许反向输入抵消惯性，手动模式只能沿挂入的方向驱动。 */
public final class Clutch {
    private Clutch() {}

    /** 只过滤发给物理车身的牵引请求，发动机仍能读取真实油门用于空挡轰油和熄火恢复。 */
    public static boolean connected(VehicleEntity vehicle, boolean backward) {
        DrivingState state = DrivingState.get(vehicle);
        if (state == null) return true;
        if (backward && VehiclePowertrain.specFor(vehicle).reverseGears() == 0) return false;
        if (state.mode() == Mode.AUTO) return true;
        return drive(state.slot(), state.mode(), state.stalled(), backward) == Drive.ENGAGED;
    }

    public static boolean canSteer(VehicleEntity vehicle) {
        DrivingState state = DrivingState.get(vehicle);
        if (state == null || state.mode() == Mode.AUTO) return true;
        return !state.stalled() && (state.slot() != Transmission.NEUTRAL
                || vehicle.computed().getEngineType() != EngineType.TRACK);
    }

    enum Drive { DISCONNECTED, BRAKING, ENGAGED }

    static Drive drive(int slot, Mode mode, boolean stalled, boolean backward) {
        if (stalled || slot == Transmission.NEUTRAL || slot == Transmission.NONE) return Drive.DISCONNECTED;
        if (Transmission.reverse(slot) == backward) return Drive.ENGAGED;
        return mode == Mode.AUTO ? Drive.BRAKING : Drive.DISCONNECTED;
    }

    /** 低挡允许滑摩托住怠速。进阶模式下托底随挡位按三次方衰减。 */
    static float slip(int gear, int count, Mode mode) {
        float norm = count <= 1 ? 0f : (float) gear / (count - 1);
        float remaining = 1f - norm;
        return mode == Mode.HARDCORE ? remaining * remaining * remaining : remaining * remaining;
    }
}
