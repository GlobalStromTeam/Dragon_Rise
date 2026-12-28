package com.redabysslucia.dragonrise_reforge.powertrain;

import com.atsuishio.superbwarfare.physics.ground.GroundDriveConfig;
import com.atsuishio.superbwarfare.physics.ground.GroundDriveInput;
import com.atsuishio.superbwarfare.physics.ground.GroundDriveOutput;

/** 一台物理变速箱的坡道状态。时间单位为秒，坡度为前向坡角的正弦值。 */
public final class GradeControl {
    private double incline;
    private double descent;
    private boolean descending;
    private double speed;
    private double recoverySpeed;
    private double holdSeconds;
    private int previousGear;

    private static double unit(double value) {
        return Math.max(0, Math.min(1, value));
    }

    public void sample(GroundDriveInput input) {
        sample(input, 0);
    }

    public void sample(GroundDriveInput input, double motionSlope) {
        double slope = input.getForwardSlopeSin();
        if (!input.getPowered() || !Double.isFinite(slope) || !Double.isFinite(input.getDt())
                || !Double.isFinite(input.getForwardSpeedMps())) {
            incline = descent = speed = holdSeconds = 0;
            descending = false;
            return;
        }
        speed += (input.getForwardSpeedMps() - speed) * unit(input.getDt() / 0.15);
        if (input.getThrottle() <= 0 || input.getBrake()) holdSeconds = 0;
        else if (incline < 0.18) holdSeconds = Math.max(0, holdSeconds - input.getDt());
        // 一个方块或车轮短暂悬空不改变坡道标定。出坡和换向时迅速卸掉旧状态。
        double target = input.getGroundedFraction() > 0.1 ? slope : 0;
        double tau = target * incline >= 0 && Math.abs(target) >= Math.abs(incline) ? 0.34 : 0.11;
        incline += (target - incline) * unit(input.getDt() / tau);
        // 滑行只关心下坡。单独滤波，避免越坑、落地和悬挂回弹改变上坡牵引或选挡。
        double drop = input.getGroundedFraction() > 0.1 && input.getForwardSpeedMps() > 0.4
                ? Math.max(-slope, Double.isFinite(motionSlope) ? -motionSlope : 0) : 0;
        descending = drop > 0.035;
        descent += (unit(drop) - descent) * unit(input.getDt() / (descending ? 0.30 : 0.09));
    }

    private double sustained() {
        double x = unit((Math.abs(incline) - 0.11) / 0.18);
        return x * x * (3 - 2 * x);
    }

    /** 选挡参考持续坡度，过滤坑沿的短时坡角。保留上游对倒车和松油的方向处理。 */
    public double selectionGrade(double active) {
        if (active == 0) return 0;
        return Math.copySign(Math.min(Math.abs(active), Math.abs(incline)), active);
    }

    /** 上坡降挡后，短暂的轮速尖峰不能立即触发回升挡。车速恢复或接近超转就提前放行。 */
    public boolean allowAutomaticShift(int current, int target, double redlineSpeed) {
        if (current <= 0 || target <= 0) return true;
        if (target < current) {
            holdSeconds = incline > 0.06 ? 0.55 : 0;
            recoverySpeed = speed * 1.06;
            return true;
        }
        if (speed >= Math.min(recoverySpeed, redlineSpeed * 1.01)) holdSeconds = 0;
        return holdSeconds <= 0;
    }

    // 只修改连续爬坡的重力补偿，不削减新控制器额外提供的台阶牵引力。
    public double fadeStart(double original) {
        return original + (0.10 - original) * sustained();
    }

    public double loss(double original) {
        return original + (0.50 - original) * sustained();
    }

    public double resistance(double uphill, double weight, double original) {
        if (uphill <= 0 || sustained() == 0) return original;
        double unaided = loss(0.28) * unit((uphill - fadeStart(0.48)) / 0.24);
        return Math.max(original, weight * uphill * unaided);
    }

    double coastBrake(GroundDriveInput input, int gear, double weight, double rpmRatio, double base) {
        if (!input.getPowered() || input.getBrake() || Math.abs(input.getThrottle()) > 0.001
                || gear < 1 || gear > 3 || input.getForwardSpeedMps() <= 0.4
                || input.getGroundedFraction() <= 0.1 || !descending) return base;
        // 只对顺坡前进且确实松油的车辆提供阻力。接近停车时退回原有滑行制动。
        double grade = unit((descent - 0.035) / 0.25);
        double rolling = unit((input.getForwardSpeedMps() - 0.4) / 1.6);
        double gearFactor = gear == 1 ? 1 : gear == 2 ? 0.68 : 0.32;
        double extra = weight * 0.145 * grade * rolling * gearFactor * (0.30 + 0.70 * unit(rpmRatio));
        return Math.max(base, Math.min(weight * 0.23, base + extra));
    }

    public boolean holdUpshift(GroundDrive.Command command) {
        if (command == null || command.manual() || command.slot() < 0) {
            previousGear = 0;
            holdSeconds = 0;
            return false;
        }
        int gear = Transmission.toSbw(command.slot());
        if (previousGear > gear) allowAutomaticShift(previousGear, gear, command.speedLimit());
        previousGear = gear;
        return !allowAutomaticShift(gear, gear + 1, command.speedLimit());
    }

    public GroundDriveOutput apply(GroundDriveConfig spec, GroundDriveInput input, GroundDriveOutput tx,
                                   GroundDrive.Command command) {
        if (tx.getReversingBrake() || tx.getFlooded() || input.getParkingBrake()) return tx;
        double weight = spec.getMassKg() * spec.getGravity();
        double traction = tx.getDriveForceN();
        double brake = tx.getEngineBrakeForceN();
        if (command != null && command.disconnected()) {
            brake = 0;
        } else {
            double grade = selectionGrade(input.getForwardSlopeSin()) * Math.signum(tx.getEffectiveThrottle());
            double loss = resistance(grade, weight, 0) * Math.abs(tx.getEffectiveThrottle());
            traction = Math.max(0, traction - loss * unit(input.getGroundSupport()));
            if (command != null) brake = coastBrake(input, Transmission.toSbw(command.slot()), weight,
                    tx.getEngineRev(), brake);
        }
        if (brake == tx.getEngineBrakeForceN() && traction == tx.getDriveForceN()) return tx;
        return tx.copy(tx.getTargetSpeedMps(), traction, tx.getPivotSpeedMps(), tx.getBrakeDecelMps2(),
                tx.getEffectiveThrottle(), tx.getSteering(), tx.getReversingBrake(), brake,
                tx.getSteerAgilityScale(), tx.getEngineLoad(), tx.getEngineRev(), tx.getFlooding(), tx.getFlooded(),
                tx.getWaterForceN(), tx.getWaterSteer(), tx.getClimb(), tx.getBrakeStrength());
    }
}
