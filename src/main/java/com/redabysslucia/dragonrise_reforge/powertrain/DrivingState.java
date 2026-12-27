package com.redabysslucia.dragonrise_reforge.powertrain;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.google.common.collect.MapMaker;

import java.util.Map;

/** 已确认的驾驶状态。服务端写入计算结果，客户端仅接收同步快照。 */
public record DrivingState(int driverId, Mode mode, int slot, boolean stalled, int loadStep, boolean shifting) {
    public static final int MAX_LOAD = 31;

    public DrivingState(int driverId, Mode mode, int slot, boolean stalled) {
        this(driverId, mode, slot, stalled, -1, false);
    }

    public float engineLoad() {
        return (float) loadStep / MAX_LOAD;
    }

    // 协议 2 按枚举序号编码。
    public enum Mode { AUTO, MANUAL, HARDCORE }

    static final DrivingState RELEASED = new DrivingState(-1, Mode.AUTO, Transmission.NONE, false);

    // Entity.equals 只比较数字 ID。内置服务器与客户端的同 ID 实体必须按对象身份区分。
    private static final Map<VehicleEntity, DrivingState> STATES = new MapMaker().weakKeys().makeMap();

    public static void accept(VehicleEntity vehicle, DrivingState state) {
        if (state.slot == Transmission.NONE) STATES.remove(vehicle);
        else STATES.put(vehicle, state);
        GroundDrive.command(vehicle, state.slot == Transmission.NONE ? null : state);
    }

    public static DrivingState get(VehicleEntity vehicle) {
        return STATES.get(vehicle);
    }

    public static int manualSlot(VehicleEntity vehicle) {
        var state = get(vehicle);
        return state == null || state.mode == Mode.AUTO ? Transmission.NONE : state.slot;
    }
}
