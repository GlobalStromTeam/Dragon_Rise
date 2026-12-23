package com.redabysslucia.dragonrise_reforge.client.driving;

/** Run with java -ea. Input speeds are signed km/h sampled at client tick rate. */
public final class PivotRpmTest {
    public static void main(String[] args) {
        for (boolean advanced : new boolean[]{false, true}) {
            var pivot = new PivotRpm();
            float previous = 1000;
            for (int t = 0; t < 80; t++) {
                double speed = t < 20 ? 0 : new double[]{1.49, 1.51, -2.1, 3.1, -.3}[t % 5];
                float shown = pivot.tick(t % 2 == 0 ? 1000 : 1400, 1000, t % 2 == 0 ? 2500 : 2100,
                        true, speed, advanced);
                assert advanced ? shown <= previous : shown >= previous;
                if (t > 30) assert Math.abs(shown - previous) < 1;
                previous = shown;
            }
            assert Math.abs(previous - (advanced ? 920 : 2500)) < 1;
            System.out.println("advanced=" + advanced + " slope=" + previous);
            float gap = pivot.tick(1000, 1000, 2500, false, 0, advanced);
            float reversed = pivot.tick(1000, 1000, 2500, true, 0, advanced);
            assert Math.abs(reversed - previous) < Math.abs(gap - previous);
            for (int i = 0; i < 7; i++) previous = pivot.tick(1000, 1000, 2500, false, 0, advanced);
            assert previous == 1000;
            for (int i = 0; i < 20; i++) pivot.tick(1000, 1000, 2500, true, 0, advanced);
            for (int i = 0; i < 7; i++) previous = pivot.tick(1600, 1000, 2500, true, -5, advanced);
            assert previous == 1600;
            assert pivot.tick(0, 1000, 2500, true, 0, advanced) == 0;
            assert pivot.tick(1800, 1000, 2500, false, 0, advanced) == 1800;
        }
    }
}
