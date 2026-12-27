package com.redabysslucia.dragonrise_reforge.client.driving;

import com.redabysslucia.dragonrise_reforge.client.hud.RpmWarning;
import com.redabysslucia.dragonrise_reforge.powertrain.Transmission;
import com.redabysslucia.dragonrise_reforge.powertrain.PowertrainSpec;

public final class DrivingDisplayTest {
    public static void run() {
        // 真实挡位快速往返时不插入 N，也不隐藏降挡。
        for (int slot : new int[]{0, 1, 2, 1, 2, 3, 4, 5, 6}) {
            assert VehicleGearDisplay.label(slot).equals(Integer.toString(slot + 1));
        }
        assert VehicleGearDisplay.label(Transmission.NEUTRAL).equals("N");
        assert VehicleGearDisplay.label(-4).equals("R3");

        var feedback = new EngineFeedback();
        var spec = PowertrainSpec.TRACK;
        for (int i = 0; i < 30; ++i) feedback.tick(spec, 0, 1300, 1, true, false);
        assert feedback.lug() == 0;
        for (int i = 0; i < 30; ++i) feedback.tick(spec, 3, 1300, 0.1f, true, false);
        assert feedback.lug() < 0.01f;
        float light = feedback.load();
        for (int i = 0; i < 10; ++i) feedback.tick(spec, 3, 1400, 1, true, false);
        assert feedback.load() > light && feedback.lug() > 0.1f;
        for (int i = 0; i < 10; ++i) feedback.tick(spec, 3, 1400, 1, true, false);
        assert feedback.lug() > 0.4f;
        feedback.tick(spec, 2, 1400, 1, true, true);
        assert feedback.lug() == 0;
        for (int i = 0; i < 24; ++i) feedback.tick(spec, 2, 1450, 1, true, false);
        assert feedback.lug() > 0.4f;
        feedback.tick(spec, 2, 1450, 0, false, false);
        assert feedback.lug() == 0;
        for (int i = 0; i < 40; ++i) feedback.tick(spec, 3, 2600, 1, true, false);
        assert feedback.lug() == 0;

        assert RpmWarning.color(0, 1800f, 2000f) == 0xFFFFFFFF;
        assert RpmWarning.color(0, 1801f, 2000f) == 0xFFFFE04D;
        assert RpmWarning.color(-3, 2101f, 2000f) == 0xFFFF4D4D;
        assert RpmWarning.color(Transmission.NEUTRAL, 3000f, 2000f) == 0xFFFFFFFF;
    }
}
