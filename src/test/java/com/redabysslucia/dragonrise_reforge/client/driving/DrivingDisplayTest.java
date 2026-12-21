package com.redabysslucia.dragonrise_reforge.client.driving;

import com.redabysslucia.dragonrise_reforge.client.hud.RpmWarning;
import com.redabysslucia.dragonrise_reforge.powertrain.Transmission;

public final class DrivingDisplayTest {
    public static void run() {
        var display = new VehicleGearDisplay();
        display.tick(Transmission.NEUTRAL, false, 0, 0);
        assert display.neutral() && !display.isUpshiftNeutral();
        // 自动挡原地转向：SBW 已挂 1 挡，停稳无油门时也应显示 1 而不是 N
        display.tick(0, false, 0, 0);
        assert display.label().equals("1");
        display.tick(0, false, 0, 1);
        assert display.label().equals("1");
        display.tick(1, false, 10, 1);
        assert display.label().equals("1");
        display.tick(1, false, 10, 1);
        assert display.isUpshiftNeutral();
        for (int i = 0; i < 11; i++) display.tick(1, false, 10, 1);
        assert display.label().equals("2");
        for (int i = 0; i < 29; i++) display.tick(0, false, 6, 0);
        assert display.label().equals("2");
        display.tick(0, false, 6, 0);
        assert display.neutral() && !display.isUpshiftNeutral();
        for (int i = 0; i < 3; i++) display.tick(0, false, 6, 0);
        assert display.label().equals("1");
        display.tick(6, true, 0, 0);
        assert display.label().equals("7");
        display.tick(Transmission.NEUTRAL, true, 0, 1);
        assert display.neutral() && !display.isUpshiftNeutral();
        display.tick(-4, true, 0, 0);
        assert display.label().equals("R3");

        assert RpmWarning.color(0, 1800f, 2000f) == 0xFFFFFFFF;
        assert RpmWarning.color(0, 1801f, 2000f) == 0xFFFFE04D;
        assert RpmWarning.color(-3, 2101f, 2000f) == 0xFFFF4D4D;
        assert RpmWarning.color(Transmission.NEUTRAL, 3000f, 2000f) == 0xFFFFFFFF;
    }
}
