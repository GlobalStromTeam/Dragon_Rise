package com.redabysslucia.dragonrise_reforge.entities;

import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** First unloaded chunk along a segment, including short diagonal crossings at chunk corners. */
public final class LoadedFlight {
    private LoadedFlight() {}

    public static double limit(Level level, Vec3 start, Vec3 delta) {
        return limit(level, start, delta, false);
    }

    public static double projectileLimit(Level level, Vec3 start, Vec3 delta) {
        // Both vanilla clip and SBW performRayTrace extend the ray slightly at both ends.
        // Include exact negative-direction endpoints and starts right on a chunk edge.
        double epsilon = 1.0e-7;
        double fraction = limit(level, start.subtract(delta.scale(epsilon)),
                delta.scale(1 + 2 * epsilon), true);
        return fraction == 1 ? 1 : Math.max(0, fraction * (1 + 2 * epsilon) - epsilon);
    }

    // hasChunk may already be true while the FULL future is still pending.
    private static boolean ready(Level level, int x, int z, boolean requireFull) {
        return level.hasChunk(x, z) && (!requireFull || level.getChunkSource().getChunkNow(x, z) != null);
    }

    private static double limit(Level level, Vec3 start, Vec3 delta, boolean requireFull) {
        int x = Mth.floor(start.x) >> 4, z = Mth.floor(start.z) >> 4;
        int endX = Mth.floor(start.x + delta.x) >> 4, endZ = Mth.floor(start.z + delta.z) >> 4;
        if (!ready(level, x, z, requireFull)) return 0;
        if (x == endX && z == endZ) return 1;
        int dx = Integer.compare(endX, x), dz = Integer.compare(endZ, z);
        double sx = dx == 0 ? Double.POSITIVE_INFINITY : 16 / Math.abs(delta.x);
        double sz = dz == 0 ? Double.POSITIVE_INFINITY : 16 / Math.abs(delta.z);
        double tx = dx == 0 ? sx : ((x + (dx > 0 ? 1 : 0))*16.0 - start.x) / delta.x;
        double tz = dz == 0 ? sz : ((z + (dz > 0 ? 1 : 0))*16.0 - start.z) / delta.z;
        while (x != endX || z != endZ) {
            double t;
            if (z == endZ || x != endX && tx < tz) {
                x += dx;
                t = tx;
                tx += sx;
            } else {
                z += dz;
                t = tz;
                tz += sz;
            }
            if (!ready(level, x, z, requireFull)) return Math.max(0, Math.min(1, t) - 1.0e-6);
        }
        return 1;
    }
}
