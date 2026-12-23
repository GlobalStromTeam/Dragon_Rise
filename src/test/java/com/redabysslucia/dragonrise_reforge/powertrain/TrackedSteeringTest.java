package com.redabysslucia.dragonrise_reforge.powertrain;

public final class TrackedSteeringTest {
    public static void main(String[] args) {
        for (double speed : new double[]{0, 1.49, -1.51, -2.4, 2.5})
            for (double raw : new double[]{.25, .45, 1})
                assert Steering.trackedFactor(speed, .25, raw) == .25;
        double last = .25;
        for (int i = 0; i <= 1500; i++) {
            double speed = i / 100.0;
            double value = Steering.trackedFactor(speed, .25, 1);
            assert value >= last && value - last < .0012;
            assert value == Steering.trackedFactor(-speed, .25, 1);
            last = value;
        }
        assert Steering.trackedFactor(7.25, .25, 1) == .625;
        assert Steering.trackedFactor(12, .25, 1) == 1;
        assert Steering.trackedFactor(60, .25, .5) == .5;
    }
}
