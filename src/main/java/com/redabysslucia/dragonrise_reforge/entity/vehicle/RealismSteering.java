package com.redabysslucia.dragonrise_reforge.entity.vehicle;

// Snapshot the synced entity tag before handing a vehicle to the physics thread.
public interface RealismSteering {
    boolean dr$realismSteering();
    void dr$setRealismSteering(boolean enabled);

    static double authority(double speedMps) {
        double speed = Math.abs(speedMps);
        if (speed <= 8) return 0.95;
        if (speed <= 16) return 0.95 - (speed - 8) * (0.05 / 8);
        if (speed < 28) return 0.90 - (speed - 16) * (0.10 / 12);
        return 0.80;
    }
}
