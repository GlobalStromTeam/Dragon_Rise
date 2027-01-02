package com.redabysslucia.dragonrise_reforge.powertrain;

import com.redabysslucia.dragonrise_reforge.toolgun.Tuning;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.powertrain.DrivingState.Mode;

/** 发动机的手动转速、熄火和磨损状态。每个驾驶会话持有一个实例。 */
public final class Engine {
    private static final int RESTART_TICKS = 10;
    /** 高级模式熄火线占怠速的比例，再除以本挡扭矩系数（低挡扭矩大，更能拖）。 */
    private static final float MANUAL_STALL_RATIO = 1.0f;
    /** 进阶模式低转更易熄火。 */
    private static final float HARDCORE_STALL_RATIO = 1.4f;

    private final EngineWear wear = new EngineWear();
    private int restartTicks;
    private int stallSlot = Transmission.NEUTRAL;
    private boolean stalled;

    public boolean stalled() { return stalled; }

    static float rpm(PowertrainSpec spec, VehicleGearTable.Entry[] table, int slot, Mode mode,
                     float kmh, float throttle) {
        float idle = spec.idleRpm();
        if (slot == Transmission.NEUTRAL) {
            return Math.min(spec.maxRpm(), idle + throttle * (spec.maxRpm() - idle));
        }
        if (kmh < 1.5f && throttle < 0.05f) return idle;
        int gear = Transmission.index(slot);
        float ratioRpm = kmh * VehicleGearTable.at(table, gear).rpmPerKmh();
        float slip = Clutch.slip(gear, table.length, mode);
        float throttleHelp = throttle * spec.throttleRpmBoost() * slip * 0.5f;
        // 单挡换挡点允许被惯性超过，全局红线始终有效。
        return Math.min(spec.maxRpm(), Math.max(ratioRpm, idle * slip) + throttleHelp);
    }

    void tickVehicle(VehicleEntity vehicle, Mode mode, int slot) {
        if (mode == Mode.AUTO || slot < 0 || vehicle.isWreck() || vehicle.getMainEngineDamaged()
                || (vehicle.getMainEngineMaxHealth() > 0.1f && vehicle.getMainEngineHealth() <= 0f)) {
            tick(Mode.AUTO, slot, false, false, false, false);
            return;
        }

        boolean loaded = VehiclePowertrain.engineRunning(vehicle) && VehiclePowertrain.throttle(vehicle) > 0f;
        var spec = VehiclePowertrain.specFor(vehicle);
        var table = VehicleGearTable.of(vehicle);
        var entry = VehicleGearTable.at(table, slot);
        // 使用本 tick 刚选好的挡位，不能读取上一帧发布的快照。
        float rpm = VehiclePowertrain.rpm(vehicle, spec, table, slot, mode);
        float stallRatio = mode == Mode.HARDCORE ? HARDCORE_STALL_RATIO : MANUAL_STALL_RATIO;
        float line = spec.idleRpm() * stallRatio / Math.max(0.5f, entry.torque());
        float loss = tick(mode, slot, loaded, rpm < line,
                slot < table.length - 1 && rpm > spec.maxRpm() * EngineWear.HOT_RATIO,
                rpm > entry.shiftRpm() * EngineWear.OVERSPEED_RATIO);
        if (loss > 0) {
            float scaled = loss * (float) Tuning.read(vehicle, "wear", 1);
            if (scaled > 0) EngineWear.damageEngine(vehicle, scaled);
        }
    }

    /** 每个世界 tick 结算一次，返回应扣除的最大耐久比例。 */
    float tick(Mode mode, int slot, boolean loaded, boolean tooLow, boolean hot, boolean over) {
        boolean wasStalled = stalled;
        if (mode == Mode.AUTO || slot < 0) {
            stalled = false;
            restartTicks = 0;
        } else if (stalled) {
            if (loaded) {
                // 带载恢复只认降到转速足够的其它挡位；同挡位不自动点火，避免熄火/点火来回抖。
                restartTicks = 0;
                if (!tooLow && slot != stallSlot) stalled = false;
            } else if (++restartTicks >= RESTART_TICKS) {
                stalled = false;
                restartTicks = 0;
            }
        } else if (loaded && tooLow) {
            // 带载时瞬时转速一旦跌破熄火线，本 tick 立即熄火，不做多 tick 确认。
            stalled = true;
            stallSlot = slot;
            restartTicks = 0;
        }
        boolean running = !wasStalled && !stalled && slot >= 0 && loaded && !tooLow;
        return wear.tick(mode == Mode.HARDCORE, !wasStalled && stalled, running, hot, over);
    }
}
