package com.redabysslucia.dragonrise_reforge.client.hud;

import com.redabysslucia.dragonrise_reforge.powertrain.EngineWear;
import com.redabysslucia.dragonrise_reforge.powertrain.Transmission;

/** 以当前物理挡的最佳换挡转速为基准。空挡轰油不报警。 */
public final class RpmWarning {
    private static final int NORMAL = 0xFFFFFFFF;
    private static final int WARNING = 0xFFFFE04D;
    private static final int DANGER = 0xFFFF4D4D;

    private RpmWarning() {}

    public static int color(int slot, float rpm, float shiftRpm) {
        if (slot == Transmission.NEUTRAL || slot == Transmission.NONE || shiftRpm <= 1f) return NORMAL;
        if (rpm > shiftRpm * EngineWear.OVERSPEED_RATIO) return DANGER;
        return rpm > shiftRpm * 0.90f ? WARNING : NORMAL;
    }
}
