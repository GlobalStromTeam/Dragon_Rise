package com.redabysslucia.dragonrise_reforge.client.driving;

import com.redabysslucia.dragonrise_reforge.powertrain.PowertrainSpec;

/** 只影响表现。低转、高负载、已接合三者同时持续才产生拖挡反馈。 */
final class EngineFeedback {
    private int previousSlot = Integer.MIN_VALUE;
    private int engaged;
    private int strained;
    private float load;
    private float lug;

    void tick(PowertrainSpec spec, int slot, float rpm, float demand, boolean pulling, boolean shifting) {
        if (slot != previousSlot || shifting || !pulling || slot < 1) {
            engaged = strained = 0;
            lug = 0;
        }
        previousSlot = slot;
        load += (Math.max(0, Math.min(1, demand)) - load) * 0.28f;
        if (!pulling || shifting || slot < 1 || ++engaged <= 4) return;
        float low = Math.max(spec.idleRpm() * 1.65f, spec.maxRpm() * 0.52f);
        // 液力变矩器可托住怠速。用进入和退出两条线避免临界区反复闪烁。
        boolean underLoad = load > (strained > 0 ? 0.47f : 0.60f);
        if (rpm > 0 && rpm < low * (strained > 0 ? 1.08f : 1f) && underLoad) {
            strained = Math.min(6, strained + 1);
        } else {
            strained = Math.max(0, strained - 3);
        }
        float depth = Math.max(0, Math.min(1, (low - rpm) / (low - spec.idleRpm())));
        float target = (strained / 6f) * (0.42f + 0.58f * depth);
        lug += (target - lug) * 0.4f;
    }

    float load() { return load; }
    float lug() { return lug; }
}
