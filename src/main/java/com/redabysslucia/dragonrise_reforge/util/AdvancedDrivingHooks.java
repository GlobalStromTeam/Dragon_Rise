package com.redabysslucia.dragonrise_reforge.util;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.powertrain.DrivingState;
import com.redabysslucia.dragonrise_reforge.powertrain.Transmission;

/** 在 SBW 本地预测和服务端共同的 processInput 入口转换按键。不引用客户端类。 */
public final class AdvancedDrivingHooks {
    private static final int FORWARD = 4;
    private static final int BACK = 8;
    private static final int UP = 16;
    private static final int DOWN = 32;
    private static final int SPRINT = 256;

    private AdvancedDrivingHooks() {}

    public static short filterKeys(VehicleEntity vehicle, short keys) {
        DrivingState state = DrivingState.get(vehicle);
        if (state == null || state.mode() == DrivingState.Mode.AUTO) return keys;
        var driver = vehicle.getActiveDriver();
        if (driver == null || driver.getId() != state.driverId()) return keys;
        return manualKeys(keys, state.slot(), vehicle.canGroundJump());
    }

    public static short manualKeys(short keys, int slot, boolean jumpWheeled) {
        // Shift / Ctrl 用于升降挡。可跳跃的轮车使用 down 刹车，其余车辆使用 up。
        int bits = keys & ~SPRINT & ~DOWN;
        if ((bits & BACK) != 0) bits = (bits & ~BACK) | (jumpWheeled ? DOWN : UP);
        if (Transmission.reverse(slot) && (bits & FORWARD) != 0) bits = (bits & ~FORWARD) | BACK;
        return (short) bits;
    }
}
