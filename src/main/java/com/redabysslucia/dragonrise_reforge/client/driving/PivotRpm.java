package com.redabysslucia.dragonrise_reforge.client.driving;

/** 原地转向的仪表和音高反馈，不回写物理变速箱。每车每客户端 tick 采样一次。 */
final class PivotRpm {
    private static final int RELEASE_TICKS = 7;
    private float shown, target;
    private boolean turning;
    private int release;

    float tick(float rpm, float idle, float limit, boolean requested, double kmh, boolean advanced) {
        if (rpm <= 0) {
            reset();
            return rpm;
        }
        // 坡面微滑在车体前向的投影会反复变号。进入和退出采用不同速度，容忍短时漂移。
        if (requested && Math.abs(kmh) < (turning ? 4.0 : 2.5)) {
            if (!turning && release == 0) shown = rpm;
            // 锁定起转时的挡位上限，避免 N/1 挡快照交替造成音高颤动。
            if (!turning) target = Math.max(idle, limit);
            turning = true;
            release = RELEASE_TICKS;
            float goal = advanced ? idle * .92f : target;
            shown += (goal - shown) * .24f;
        } else {
            turning = false;
            if (release == 0) return rpm;
            // 在有限时间内完全交还实时物理读数。左右换向中间空一帧也不会跌回怠速。
            shown += (rpm - shown) / release--;
        }
        return shown;
    }

    void reset() {
        turning = false;
        release = 0;
    }
}
