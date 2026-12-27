package com.redabysslucia.dragonrise_reforge.client.driving;

import com.redabysslucia.dragonrise_reforge.powertrain.Transmission;

import static com.redabysslucia.dragonrise_reforge.powertrain.Transmission.NEUTRAL;

/** 直接显示物理解算挡位。换挡期间继续显示当前接合挡，只有真实空挡显示 N。 */
final class VehicleGearDisplay {
    static String label(int slot) {
        if (slot == NEUTRAL || slot == Transmission.NONE) return "N";
        return Transmission.reverse(slot) ? "R" + (Transmission.index(slot) + 1) : String.valueOf(slot + 1);
    }

    private VehicleGearDisplay() {}
}
