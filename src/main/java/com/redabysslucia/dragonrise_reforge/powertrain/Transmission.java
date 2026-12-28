package com.redabysslucia.dragonrise_reforge.powertrain;

import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineType;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.powertrain.DrivingState.Mode;
import kotlinx.serialization.json.JsonPrimitive;

/** 一次驾驶会话的变速箱。倒挡沿负数方向递增，前进挡从 0 开始。 */
public final class Transmission {
    /** 车辆硬件和驾驶辅助分开。旧数据包未指定变速箱时沿用原有驾驶策略。 */
    public enum Type {
        MT, AT;

        static Type parse(String value) {
            return "AT".equalsIgnoreCase(value) ? AT : MT;
        }

        public Mode shiftMode(Mode drivingMode) {
            return this == AT ? Mode.AUTO : drivingMode;
        }
    }

    public static Type typeOf(VehicleEntity vehicle) {
        var value = vehicle.computed().getEngineInfo().get("TransmissionType");
        return Type.parse(value instanceof JsonPrimitive text ? text.getContent() : null);
    }

    public static final int NONE = Integer.MIN_VALUE;
    public static final int NEUTRAL = -1;
    public static final int REVERSE = -2; // R1 = -2, R2 = -3 ...
    public static final int SHIFT_TICKS = 6;
    private static final int HOLD_TICKS = 12;
    private static final float DOWNSHIFT_RATIO = 0.80f;

    private Mode mode = Mode.AUTO;
    private int slot = NONE;
    private long lastShift = -100;

    int slot() { return slot; }
    Mode mode() { return mode; }
    boolean shifting(long now) { return now - lastShift < SHIFT_TICKS; }

    void select(VehicleEntity vehicle, Mode effective, int step) {
        long now = vehicle.level().getGameTime();
        PowertrainSpec spec = VehiclePowertrain.specFor(vehicle);
        boolean invalid = slot == NONE || clamp(slot, spec.forwardGears(), spec.reverseGears()) != slot;
        // 初次接管、自动转手动或数据重载使挡位越界时，按当前速度接挡。
        if (invalid || effective == Mode.AUTO || mode == Mode.AUTO) {
            int previous = invalid || mode != Mode.AUTO ? NONE : slot;
            slot = clamp(automaticSlot(vehicle, previous, now - lastShift), spec.forwardGears(), spec.reverseGears());
            // 自动挡静止会回 N，手动接管默认从 1 挡起步。
            if (effective != Mode.AUTO && slot == NEUTRAL) slot = 0;
            if (previous != NONE && slot != previous) lastShift = now;
        }
        mode = effective;
        if (mode != Mode.AUTO && step != 0 && now - lastShift >= SHIFT_TICKS) {
            int selected = clamp(slot + step, spec.forwardGears(), spec.reverseGears());
            if (selected != slot) {
                slot = selected;
                lastShift = now;
            }
        }
    }

    /** 挡位序号 R1/N/1 为 -1/0/1，本附属网络协议沿用 -2/-1/0。 */
    public static int fromSbw(int gear) {
        return gear - 1;
    }

    public static int toSbw(int slot) {
        return slot == NONE ? 0 : slot + 1;
    }

    public static boolean downshift(int from, int to) {
        return reverse(from) && reverse(to) ? to > from : to < from;
    }

    public static boolean reverse(int slot) {
        return slot != NONE && slot <= REVERSE;
    }

    public static int index(int slot) {
        return reverse(slot) ? REVERSE - slot : Math.max(0, slot);
    }

    public static int clamp(int slot, int forward, int reverse) {
        return Math.max(NEUTRAL - reverse, Math.min(forward - 1, slot));
    }

    /** 方向变化、停车和表长变化优先。升挡后要跌破上一个边界的 80% 才降挡。 */
    public static int automatic(int previous, int target, float kmh, float lowerBoundary,
                                long sinceShift, boolean climbing) {
        if (previous == NONE || previous == NEUTRAL || reverse(previous) != reverse(target) || kmh < 1.5f) return target;
        if (sinceShift < HOLD_TICKS) return previous;
        if (!climbing && index(target) < index(previous) && kmh >= lowerBoundary * DOWNSHIFT_RATIO) {
            return previous;
        }
        return target;
    }

    static int automaticSlot(VehicleEntity vehicle, int previous, long sinceShift) {
        // SBW 只输出连续的轮端动力。服务器依据实际行驶方向、车速与滤波坡度选挡。
        double signed = VehiclePowertrain.signedMps(vehicle) * 3.6;
        float kmh = (float) Math.abs(signed);
        if (kmh < 1.5f && VehiclePowertrain.throttle(vehicle) == 0) {
            boolean pivot = vehicle.computed().getEngineType() == EngineType.TRACK
                    && !VehiclePowertrain.braking(vehicle) && (vehicle.leftInputDown() != vehicle.rightInputDown());
            return pivot ? 0 : NEUTRAL;
        }
        boolean reverse = (kmh >= 1.5f ? signed < 0 : VehiclePowertrain.throttle(vehicle) < -0.01f)
                && VehiclePowertrain.specFor(vehicle).reverseGears() > 0;
        var table = VehicleGearTable.of(vehicle, reverse);
        int gear = 0;
        while (gear < table.length - 1 && kmh > table[gear].topSpeed()) gear++;
        int drop = reverse ? 0 : climbDownShift(GroundDrive.selectionSlope(vehicle));
        int target = reverse ? REVERSE - gear : Math.max(0, gear - drop);
        if (previous >= 0 && target > previous && GroundDrive.holdUpshift(vehicle)) return previous;
        int before = index(previous);
        float boundary = VehicleGearTable.at(table, before - 1).topSpeed();
        return automatic(previous, target, kmh, boundary, sinceShift, drop > 0);
    }

    /** 爬坡降挡：坡度低于这个值不降挡（10%） */
    private static final double CLIMB_DEADZONE = 0.10;
    /** 爬坡降挡：坡度达到这个值降满档（40%） */
    private static final double CLIMB_FULL = 0.40;
    /** 爬坡降挡：最多降几挡 */
    private static final int CLIMB_MAX_DOWN_SHIFT = 2;

    /**
     * 坡度 → 应该往下压几挡。上坡时压挡位，同一车速下转速自然被顶高。
     *
     * @param slope 坡度（垂直速度 / 水平速度，0.25 = 25% 坡；下坡为负 → 返回 0）
     * @return 0 ~ {@link #CLIMB_MAX_DOWN_SHIFT}
     */
    public static int climbDownShift(double slope) {
        if (!(slope > CLIMB_DEADZONE)) {
            return 0;
        }
        double climb = Math.min(1.0, (slope - CLIMB_DEADZONE) / (CLIMB_FULL - CLIMB_DEADZONE));
        return (int) Math.round(climb * CLIMB_MAX_DOWN_SHIFT);
    }
}
