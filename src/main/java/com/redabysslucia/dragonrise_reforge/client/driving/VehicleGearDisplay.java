package com.redabysslucia.dragonrise_reforge.client.driving;

import com.redabysslucia.dragonrise_reforge.powertrain.Transmission;

import static com.redabysslucia.dragonrise_reforge.powertrain.Transmission.NEUTRAL;

/** 每辆车一份显示状态。自动挡切换时短暂显示 N，手动挡始终显示实际挡位。 */
final class VehicleGearDisplay {
    private static final int CONFIRM_TICKS = 2;
    private static final int NEUTRAL_TICKS = 12;
    private static final int DOWNSHIFT_NEUTRAL_TICKS = 4;
    private static final int HOLD_TICKS = 30;
    private static final int DOWNSHIFT_HOLD_TICKS = 8;

    private int display = NEUTRAL;
    private int candidate = NEUTRAL;
    private int candidateTicks;
    private int timer;
    private int hold;
    private boolean upshift;

    void tick(int target, boolean manual, double kmh, float throttle) {
        if (manual || (kmh < 1.5 && throttle < 0.03f)) {
            // 手动模式显示实际挡位；自动挡停稳时 SBW 回空挡（target=N）显示 N，
            // 原地转向时 SBW 挂在 1 挡（target=0），照实际挡位显示为 1。
            display = manual ? target : (target == Transmission.NONE ? NEUTRAL : target);
            candidateTicks = timer = hold = 0;
            upshift = false;
            return;
        }

        if (target != display && display != NEUTRAL) {
            candidateTicks = target == candidate ? candidateTicks + 1 : 1;
            candidate = target;
            boolean downshift = Transmission.downshift(display, target);
            // 过滤换挡顿挫导致的短时回落。
            if (candidateTicks >= CONFIRM_TICKS && !(downshift && hold > 0)) {
                display = NEUTRAL;
                upshift = !downshift;
                timer = downshift ? DOWNSHIFT_NEUTRAL_TICKS : NEUTRAL_TICKS;
                candidateTicks = 0;
            }
        } else {
            candidateTicks = 0;
        }
        if (timer > 0) {
            if (--timer == 0) {
                display = target;
                hold = upshift ? HOLD_TICKS : DOWNSHIFT_HOLD_TICKS;
            }
        } else if (display == NEUTRAL) {
            display = target;
        }
        if (hold > 0) hold--;
    }

    boolean neutral() { return display == NEUTRAL; }
    boolean isUpshiftNeutral() { return neutral() && upshift; }

    String label() {
        if (neutral()) return "N";
        return Transmission.reverse(display) ? "R" + (Transmission.index(display) + 1)
                : String.valueOf(display + 1);
    }
}
