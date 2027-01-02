package com.redabysslucia.dragonrise_reforge.powertrain;

import com.atsuishio.superbwarfare.physics.ground.GroundDriveConfig;
import com.atsuishio.superbwarfare.physics.ground.GroundDriveController;
import com.atsuishio.superbwarfare.physics.ground.GroundDriveInput;
import com.atsuishio.superbwarfare.physics.ground.GroundWaterState;
import com.redabysslucia.dragonrise_reforge.util.AdvancedDrivingHooks;
import com.redabysslucia.dragonrise_reforge.client.driving.DrivingDisplayTest;
import com.redabysslucia.dragonrise_reforge.network.message.DrivingSyncMessage;
import com.redabysslucia.dragonrise_reforge.network.message.ManualGearMessage;

import static com.redabysslucia.dragonrise_reforge.powertrain.Transmission.*;
import static com.redabysslucia.dragonrise_reforge.powertrain.DrivingState.Mode.*;

public final class PowertrainTest {
    public static void main(String[] args) throws java.io.IOException {
        transmissionTypes();
        gradeResponse();
        distinctSlotsAndLimits();
        sbwNativeGearbox();
        manualInputBits();
        fallbackShiftHysteresis();
        clutchAndDirection();
        steerSpeedRamp();
        engineResponseAndGearLimits();
        DrivingDisplayTest.run();
        unloadedNeutralAndReverseNeverDamage();
        stallImmediateAndRecovery();
        heatAndOverspeedAreExclusiveAndModeSpecific();
        networkRoundTrip();
        PowertrainProfilesTest.run();
        com.redabysslucia.dragonrise_reforge.toolgun.ToolGunTest.run();
        System.out.println("Gearbox regression passed (powertrain, display, driving packets, vehicle data, tool gun)");
    }

    private static void gradeResponse() {
        var control = new GradeControl();
        var climb = input(1, 0, false, true, 7, 0.42, 1, 1.0 / 60);
        for (int i = 0; i < 5; i++) control.sample(climb);
        assert control.fadeStart(0.48) == 0.48 && control.loss(0.28) == 0.28;
        assert control.selectionGrade(0.42) < 0.11;
        for (int i = 0; i < 90; i++) control.sample(climb);
        assert control.fadeStart(0.48) < 0.11 && control.loss(0.28) >= 0.45;
        assert control.resistance(0.42, 10000, 252) > 1900;
        assert control.selectionGrade(0.42) > 0.40 && control.selectionGrade(-0.42) < -0.40;
        assert control.selectionGrade(0) == 0;
        assert control.allowAutomaticShift(3, 2, 11);
        for (int i = 0; i < 24; i++) control.sample(climb);
        assert !control.allowAutomaticShift(2, 3, 8);
        assert control.allowAutomaticShift(2, 3, 6.9);
        assert control.allowAutomaticShift(-2, -1, 8);
        assert control.allowAutomaticShift(3, 2, 11);
        for (int i = 0; i < 60; i++) control.sample(climb);
        assert !control.allowAutomaticShift(2, 3, 8);
        var config = new GroundDriveConfig();
        var controller = new GroundDriveController(config);
        for (int i = 0; i < 90; i++) controller.step(climb);
        var stock = controller.step(climb);
        var tuned = control.apply(config, climb, stock, null);
        assert tuned.getDriveForceN() > 0 && tuned.getDriveForceN() < stock.getDriveForceN();
        assert tuned.getClimb() == stock.getClimb() && tuned.getWaterForceN() == stock.getWaterForceN();
        var flat = input(1, 0, false, true, 7, 0, 1, 1.0 / 60);
        for (int i = 0; i < 60; i++) control.sample(flat);
        assert control.allowAutomaticShift(2, 3, 8);
        assert control.resistance(0.03, 10000, 18) == 18;
        var coast = input(0, 0, false, true, 7, -0.35, 1, 1.0 / 60);
        for (int i = 0; i < 90; i++) control.sample(coast);
        double first = control.coastBrake(coast, 1, 10000, 0.85, 500);
        double second = control.coastBrake(coast, 2, 10000, 0.85, 500);
        double third = control.coastBrake(coast, 3, 10000, 0.85, 500);
        assert 2300 >= first && first > second && second > third && third > 500;
        for (int gear : new int[]{-1, 0, 4, 6}) {
            assert control.coastBrake(coast, gear, 10000, 1, 500) == 500;
        }
        for (var skip : new GroundDriveInput[]{
                input(0, 0, false, true, 0.1, -0.35, 1, 0.05),
                input(0, 0, true, true, 7, -0.35, 1, 0.05),
                input(1, 0, false, true, 7, -0.35, 1, 0.05),
                input(0, 0, false, true, 7, -0.35, 0, 0.05),
                input(0, 0, false, false, 7, -0.35, 1, 0.05)}) {
            assert control.coastBrake(skip, 1, 10000, 1, 500) == 500;
        }
        var coastFlat = input(0, 0, false, true, 7, 0, 1, 0.05);
        control.sample(coastFlat);
        assert control.coastBrake(coastFlat, 1, 10000, 1, 500) == 500;
        for (int i = 0; i < 30; i++) control.sample(coastFlat, -0.4);
        assert control.coastBrake(coastFlat, 2, 10000, 1, 500) > 1400;
        control.sample(coastFlat, 0);
        assert control.coastBrake(coastFlat, 2, 10000, 1, 500) == 500;
    }

    private static void transmissionTypes() {
        assert Type.parse(null) == Type.MT;
        assert Type.parse("unknown") == Type.MT;
        assert Type.parse("MT") == Type.MT;
        assert Type.parse("at") == Type.AT;
        for (var driving : DrivingState.Mode.values()) {
            assert Type.MT.shiftMode(driving) == driving;
            assert Type.AT.shiftMode(driving) == AUTO;
        }
    }

    private static void networkRoundTrip() {
        var buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        try {
            var request = new ManualGearMessage(42, HARDCORE, -1);
            ManualGearMessage.encode(request, buf);
            // 直接按协议 2 的字段顺序读取，避免编解码一起改错时回环测试仍然通过。
            buf.markReaderIndex();
            assert buf.readVarInt() == 42 && buf.readVarInt() == 2 && buf.readByte() == -1;
            assert !buf.isReadable();
            buf.resetReaderIndex();
            assert request.equals(ManualGearMessage.decode(buf));
            var update = new DrivingSyncMessage(42, java.util.UUID.randomUUID(), new DrivingState(13, HARDCORE, -3, false));
            DrivingSyncMessage.encode(update, buf);
            buf.markReaderIndex();
            assert buf.readVarInt() == 42 && buf.readUUID().equals(update.uuid());
            assert buf.readVarInt() == 13 && buf.readVarInt() == 2;
            assert buf.readVarInt() == -3 && !buf.readBoolean() && !buf.isReadable();
            buf.resetReaderIndex();
            assert update.equals(DrivingSyncMessage.decode(buf));
            assert !buf.isReadable();
            for (int load = 0; load <= DrivingState.MAX_LOAD; ++load) {
                var telemetry = new DrivingSyncMessage(42, update.uuid(),
                        new DrivingState(13, HARDCORE, 3, false, load, load % 2 == 0));
                DrivingSyncMessage.encode(telemetry, buf);
                assert telemetry.equals(DrivingSyncMessage.decode(buf));
                assert !buf.isReadable();
            }
        } finally {
            buf.release();
        }
    }

    private static void distinctSlotsAndLimits() {
        assert !reverse(NONE);
        assert !reverse(NEUTRAL);
        assert 0 != NEUTRAL;
        assert 6 == clamp(7, 7, 1);
        assert NEUTRAL == clamp(REVERSE, 5, 0);
        assert -4 == clamp(-5, 5, 3);
        assert 2 == index(-4);
        assert reverse(-4);
    }

    private static void fallbackShiftHysteresis() {
        assert 0 == automatic(NEUTRAL, 0, 2f, 8, 1, false);
        assert NEUTRAL == automatic(0, NEUTRAL, 0f, 8, 1, false);
        assert 1 == automatic(0, 1, 8.01f, 8, 60, false);
        assert 1 == automatic(1, 0, 7.84f, 8, 1, false);
        assert 1 == automatic(1, 0, 8.01f * 0.84f, 8, 30, false);
        assert 0 == automatic(1, 0, 6.3f, 8, 30, false);
        assert 0 == automatic(1, 0, 7, 8, 30, true);
        assert REVERSE == automatic(1, REVERSE, 5, 8, 1, false);
        assert -3 == automatic(-3, -2, 7, 8, 15, false);
    }

    private static void clutchAndDirection() {
        for (var mode : DrivingState.Mode.values()) {
            for (boolean backward : new boolean[]{false, true}) {
                assert Clutch.drive(NEUTRAL, mode, false, backward) == Clutch.Drive.DISCONNECTED;
                assert Clutch.drive(0, mode, true, backward) == Clutch.Drive.DISCONNECTED;
                int engaged = backward ? REVERSE : 0;
                assert Clutch.drive(engaged, mode, false, backward) == Clutch.Drive.ENGAGED;
                assert Clutch.drive(engaged, mode, false, !backward)
                        == (mode == AUTO ? Clutch.Drive.BRAKING : Clutch.Drive.DISCONNECTED);
            }
        }
        assert downshift(1, 0) && !downshift(0, 1);
        assert downshift(-4, -3) && !downshift(-3, -4);
        assert climbDownShift(0.10) == 0 && climbDownShift(0.25) == 1 && climbDownShift(0.40) == 2;
    }

    private static void steerSpeedRamp() {
        // 履带默认 1000~3000 转，floor 0.25；到达区间 20%（1400 转）即满倍率
        assert close(0.25f, Steering.steerSpeedFactor(PowertrainSpec.TRACK, 1000f));
        assert close(0.625f, Steering.steerSpeedFactor(PowertrainSpec.TRACK, 1200f));
        assert close(1f, Steering.steerSpeedFactor(PowertrainSpec.TRACK, 1400f));
        assert close(1f, Steering.steerSpeedFactor(PowertrainSpec.TRACK, 2000f));
        assert close(1f, Steering.steerSpeedFactor(PowertrainSpec.TRACK, 3000f));
        // 低于怠速 / 高于红线夹紧
        assert close(0.25f, Steering.steerSpeedFactor(PowertrainSpec.TRACK, 500f));
        assert close(1f, Steering.steerSpeedFactor(PowertrainSpec.TRACK, 4000f));
        // 轮式默认 800~7000 转，floor 0.30；到达区间 20%（2040 转）即满倍率
        assert close(0.30f, Steering.steerSpeedFactor(PowertrainSpec.WHEEL, 800f));
        assert close(0.65f, Steering.steerSpeedFactor(PowertrainSpec.WHEEL, 1420f));
        assert close(1f, Steering.steerSpeedFactor(PowertrainSpec.WHEEL, 2040f));
        assert close(1f, Steering.steerSpeedFactor(PowertrainSpec.WHEEL, 7000f));
        // steer_speed_floor = 1：关闭转速→转向速度联动
        var off = new PowertrainSpec(1000f, 3000f, 6, 1, 0.7f, 1.2f, 600f, 1500f, 225f, 0.35f, 1f, "test:engine");
        assert close(1f, Steering.steerSpeedFactor(off, 1000f));
        // 转向掉转幅度已下调（履带 0.15 / 轮式 0.12）
        assert close(0.15f, PowertrainSpec.TRACK.steerDroop());
        assert close(0.12f, PowertrainSpec.WHEEL.steerDroop());
    }

    private static boolean close(float a, float b) {
        return Math.abs(a - b) < 1.0e-4f;
    }

    private static void engineResponseAndGearLimits() {
        var spec = new PowertrainSpec(1000f, 3000f, 3, 3, 0.7f, 1.2f, 600f,
                1500f, 225f, 0.35f, 0.25f, "test:engine");
        var table = new VehicleGearTable.Entry[]{
                new VehicleGearTable.Entry(10f, 2000f, 1.5f, 1f),
                new VehicleGearTable.Entry(20f, 2500f, 1f, 1f),
                new VehicleGearTable.Entry(30f, 3000f, 1f, 1f)};
        assert Engine.rpm(spec, table, NEUTRAL, MANUAL, 60f, .5f) == 2000f;
        assert Engine.rpm(spec, table, 2, MANUAL, 0f, 0f) == spec.idleRpm();
        assert Engine.rpm(spec, table, 0, MANUAL, 0f, 1f) == 1300f;
        assert Engine.rpm(spec, table, 1, MANUAL, 0f, 1f) == 325f;
        assert Engine.rpm(spec, table, 1, HARDCORE, 0f, 1f) == 162.5f;
        assert Engine.rpm(spec, table, -3, HARDCORE, 10f, 0f) == 1250f;
        assert Engine.rpm(spec, table, 0, AUTO, 12f, 0f) == 2400f;
        assert Engine.rpm(spec, table, 0, AUTO, 50f, 0f) == spec.maxRpm();
    }

    private static void manualInputBits() {
        // 保留转向、开火、诱饵及 SBW 额外轴数据。Shift 和 Ctrl 只发换挡包。
        short keep = (short) 0xFEC3;
        assert AdvancedDrivingHooks.manualKeys((short) (keep | 32 | 256), 0, false) == keep;
        assert AdvancedDrivingHooks.manualKeys((short) 4, REVERSE, false) == 8;
        assert AdvancedDrivingHooks.manualKeys((short) 4, NEUTRAL, false) == 4;
        assert AdvancedDrivingHooks.manualKeys((short) 8, REVERSE, false) == 16;
        assert AdvancedDrivingHooks.manualKeys((short) 8, 0, true) == 32;
        assert AdvancedDrivingHooks.manualKeys((short) (4 | 8), REVERSE, true) == (8 | 32);
    }

    private static void sbwNativeGearbox() {
        assert toSbw(NONE) == 0 && toSbw(NEUTRAL) == 0;
        assert fromSbw(-1) == REVERSE && fromSbw(1) == 0;
        for (int slot = -8; slot <= 15; slot++) assert fromSbw(toSbw(slot)) == slot;
        for (boolean tracked : new boolean[]{false, true}) {
            var spec = new GroundDriveConfig(8000, 9.81, tracked, 20, 6, 3.5, 7.5, .2, 2.5, 1, .3, 1, 0, 0);
            var tx = new GroundDriveController(spec);
            var stale = input(1, 1, false, true, 3, .2, 1, 1.0 / 60);
            assert GroundDrive.filter(stale, null, tracked) == stale;
            assert GroundDrive.filter(stale, command(0, false), tracked) == stale;
            var neutral = GroundDrive.filter(stale, command(NEUTRAL, false), tracked);
            assert neutral.getThrottle() == 0 && neutral.getSteer() == (tracked ? 0 : 1);
            assert neutral.getPowered() && neutral.getForwardSpeedMps() == 3 && neutral.getForwardSlopeSin() == .2;
            assert GroundDrive.filter(stale, command(0, true), tracked).getSteer() == 0;
            assert GroundDrive.filter(stale, command(REVERSE, false), tracked).getThrottle() == 0;
            assert GroundDrive.filter(input(-1, 0), command(REVERSE, false), tracked).getThrottle() == -1;
            var auto = new GroundDrive.Command(0, false, false, false, 12, .3, 0);
            var wet = new GroundDriveInput(-1, 1, true, true, 4, .1, .5, .02,
                    new GroundWaterState(), .3, 1234, .4, true);
            var filtered = GroundDrive.filter(wet, auto, tracked);
            assert filtered.getSteer() == .3 && filtered.getThrottle() == 0;
            assert filtered.getBrake() && filtered.getParkingBrake() && filtered.getWater() == wet.getWater();
            assert filtered.getGroundSupport() == .3 && filtered.getGripLimitN() == 1234 && filtered.getStepContact() == .4;
            var forward = tx.step(input(1, 0));
            assert forward.getTargetSpeedMps() > 0 && forward.getDriveForceN() > 0;
            var reversing = tx.step(input(-1, 8));
            assert reversing.getReversingBrake() && reversing.getEffectiveThrottle() == 0;
            var reverse = tx.step(input(-1, 0));
            assert reverse.getTargetSpeedMps() < 0 && reverse.getDriveForceN() > 0;
            assert tx.step(input(0, 0)).getTargetSpeedMps() == 0;
        }
    }

    private static GroundDrive.Command command(int slot, boolean stalled) {
        return new GroundDrive.Command(slot, true, stalled, true, 10, 1, 0);
    }

    private static GroundDriveInput input(double throttle, double speed) {
        return input(throttle, 0, false, true, speed, 0, 1, 1.0 / 60);
    }

    private static GroundDriveInput input(double throttle, double steer, boolean brake, boolean powered,
                                          double speed, double slope, double support, double dt) {
        return new GroundDriveInput(throttle, steer, brake, powered, speed, slope, support, dt,
                new GroundWaterState(), support, Double.POSITIVE_INFINITY, 0, false);
    }

    private static void unloadedNeutralAndReverseNeverDamage() {
        for (var slot : new int[]{0, 5, NEUTRAL, REVERSE, -3}) {
            var engine = new Engine();
            for (int i = 0; i < 240; i++) {
                assert 0f == engine.tick(HARDCORE, slot, slot < 0, i % 2 == 0, true, true);
                assert !engine.stalled();
            }
        }
    }

    private static void stallImmediateAndRecovery() {
        var engine = new Engine();
        // 带载跌破熄火线：当 tick 立即熄火，并在进阶模式结算一次熄火磨损
        assert .5f == engine.tick(HARDCORE, 5, true, true, false, false);
        assert engine.stalled();
        // 同挡位继续带载（即使转速回到线上）不会自动点火
        assert 0f == engine.tick(HARDCORE, 5, true, false, false, false);
        assert engine.stalled();
        // 松油 9 tick 仍熄火，第 10 tick 恢复
        for (int i = 0; i < 9; i++) {
            assert 0f == engine.tick(HARDCORE, 5, false, i % 2 == 0, false, false);
            assert engine.stalled();
        }
        assert 0f == engine.tick(HARDCORE, 5, false, false, false, false);
        assert !engine.stalled();
        // 高级模式同样立即熄火（不磨损）；带载降到合适挡位立即恢复
        assert 0f == engine.tick(MANUAL, 5, true, true, false, false);
        assert engine.stalled();
        assert 0f == engine.tick(MANUAL, 4, true, false, false, false);
        assert !engine.stalled();
        // 回空挡立即恢复（新实例避开熄火磨损保护期）
        var neutral = new Engine();
        neutral.tick(MANUAL, 5, true, true, false, false);
        assert neutral.stalled();
        neutral.tick(MANUAL, NEUTRAL, false, false, false, false);
        assert !neutral.stalled();
        // 未带载时转速再低也不会熄火
        var coasting = new Engine();
        for (int i = 0; i < 30; i++) assert 0f == coasting.tick(MANUAL, 5, false, true, false, false);
        assert !coasting.stalled();
    }

    private static void heatAndOverspeedAreExclusiveAndModeSpecific() {
        for (DrivingState.Mode mode : DrivingState.Mode.values()) {
            var engine = new Engine();
            for (int i = 1; i <= 300; i++) {
                float loss = engine.tick(mode, 0, true, false, true, true);
                assert (mode == HARDCORE && i % 60 == 0 ? .25f : 0f) == loss;
            }
            for (int i = 1; i <= 100; i++) {
                float loss = engine.tick(mode, 0, true, false, true, false);
                assert (mode == HARDCORE && i == 100 ? .25f : 0f) == loss;
            }
        }
    }
}
