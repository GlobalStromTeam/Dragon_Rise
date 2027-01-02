package com.redabysslucia.dragonrise_reforge.entities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Temporary driver intent. Movement still passes through TankNavigator, traffic and escort guards. */
final class TankShelter {
    private Vec3 goal;
    private int checkAt, planAt, progressAt;
    private double best;
    private boolean threatened;

    void reset() {
        goal = null;
        checkAt = planAt = 0;
        threatened = false;
    }

    Vec3 destination(TerroristEntity driver, PatrolTankEntity tank) {
        if (!driver.avoidsAircraft() || tank.isWreck() || tank.getEnergy() <= 0 || BattleOrders.standGround(driver)
                || BattleOrders.tagged(driver, "dr_passive")) {
            reset();
            return null;
        }
        int now = driver.tickCount;
        if (now >= checkAt) {
            checkAt = now + 10;
            threatened = AirThreat.nearby(driver);
            if (!threatened || goal != null && !covered(tank.level(), BlockPos.containing(goal))) {
                goal = null;
                planAt = 0;
            }
        }
        if (!threatened) return null;
        if (goal == null) {
            if (now < planAt || !CombatWork.of(tank.level()).shelterSearch()) return null;
            goal = find(tank);
            planAt = now + 80 + Math.floorMod(driver.getId(), 21);
            if (goal == null) return null;
            progressAt = now;
            best = Double.POSITIVE_INFINITY;
        }
        double d = goal.subtract(tank.position()).horizontalDistance();
        if (d < 1.4 || d < best - .6) {
            best = d;
            progressAt = now;
        } else if (now - progressAt > 95) {
            // A door closed or another vehicle blocked the final approach. Resume normal orders.
            goal = null;
            planAt = now + 120;
        }
        return goal;
    }

    static Vec3 find(PatrolTankEntity tank) {
        var level = tank.level();
        var route = new TankRoute(tank, TankRoute.HORIZON + 5, List.of());
        var origin = BlockPos.containing(tank.getX(), Math.round(tank.getY()), tank.getZ());
        var claimed = new ArrayList<Vec3>();
        for (var other : level.getEntitiesOfClass(TerroristEntity.class, tank.getBoundingBox().inflate(55, 8, 55),
                n -> n.shelter != null && n.shelter.goal != null && n.getVehicle() instanceof PatrolTankEntity
                        && n.getVehicle() != tank && n.isAlive())) claimed.add(other.shelter.goal);
        var candidates = new ArrayList<Vec3>();
        int radius = TankRoute.HORIZON - 1;
        for (int dx = -22; dx <= 22; dx += 2) for (int dz = -22; dz <= 22; dz += 2) {
            if (dx*dx + dz*dz > radius*radius) continue;
            var p = origin.offset(dx, 0, dz);
            if (!level.getWorldBorder().isWithinBounds(p) || !roof(level, p)) continue;
            boolean alongZ = dx == 0 && dz == 0 ? Math.abs(tank.getForwardDirection().z) > .7 : Math.abs(dz) >= Math.abs(dx);
            var spot = route.parkingSpot(p.getX(), p.getY(), p.getZ(), alongZ);
            if (spot == null || !covered(level, BlockPos.containing(spot))) continue;
            if (claimed.stream().noneMatch(c -> c.distanceToSqr(spot) < 8*8)) candidates.add(spot);
        }
        candidates.sort(Comparator.comparingDouble(tank::distanceToSqr));
        // Bound A* work when an attractive roof is completely walled off.
        var rejected = new ArrayList<Vec3>();
        for (var spot : candidates) {
            if (rejected.stream().anyMatch(c -> c.distanceToSqr(spot) < 36)) continue;
            if (route.reaches(tank.position(), spot)) return spot;
            rejected.add(spot);
            if (rejected.size() >= 3) break;
        }
        return null;
    }

    static boolean covered(Level level, BlockPos pos) {
        return roof(level, pos) && roof(level, pos.offset(2, 0, 2)) && roof(level, pos.offset(-2, 0, 2))
                && roof(level, pos.offset(2, 0, -2)) && roof(level, pos.offset(-2, 0, -2));
    }

    private static boolean roof(Level level, BlockPos pos) {
        var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null || chunk.getHeight(Heightmap.Types.WORLD_SURFACE, pos.getX() & 15, pos.getZ() & 15)
                < pos.getY() + 4) return false;
        for (int h = 4; h <= 12; h++) {
            var at = pos.above(h);
            var state = chunk.getBlockState(at);
            if (!state.isAir() && !state.is(BlockTags.LEAVES) && !state.is(BlockTags.LOGS)
                    && state.isFaceSturdy(level, at, Direction.DOWN)) return true;
        }
        return false;
    }
}
