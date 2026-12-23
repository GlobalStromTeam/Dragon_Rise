package com.redabysslucia.dragonrise_reforge.client.driving;

/** 原地转向的仪表和音高反馈，不回写物理变速箱。 */
final class PivotRpm {
    private PivotRpm() {}

    static float apply(float rpm, float idle, float limit, float droop, float steer, double kmh, boolean advanced) {
        if (rpm <= 0 || Math.abs(kmh) >= 1.5 || steer <= 0) return rpm;
        float strength = Math.min(1, steer);
        if (!advanced) return rpm + Math.max(0, limit - rpm) * strength;
        if (droop <= 0) return rpm;
        // SBW 也可能在原地给出升转快照。以无油门怠速为基准，避免进阶 AT 反而升转。
        float loss = idle * .08f + Math.max(0, rpm - idle) * droop;
        return Math.max(idle * .92f, Math.min(idle, rpm) - loss * strength);
    }
}
