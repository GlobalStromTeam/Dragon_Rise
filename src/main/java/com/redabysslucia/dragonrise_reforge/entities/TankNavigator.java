package com.redabysslucia.dragonrise_reforge.entities;


import net.minecraft.util.Mth;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.phys.Vec3;

import static com.redabysslucia.dragonrise_reforge.entities.ArmoredCarGoal.*;

/** NPC orders go through SBW's tracked drive inputs, including neutral steering. */
final class TankNavigator {
    private final PathfinderMob driver;
    private Vec3 home, patrol, waypoint, plannedGoal, lastProgress;
    private int nextPlan, nextPatrol, progressAt, reverseUntil;
    private boolean advancing;

    TankNavigator(PathfinderMob driver) { this.driver = driver; }

    void start(PatrolTankEntity tank) {
        home = tank.position();
        patrol = waypoint = plannedGoal = lastProgress = null;
        nextPatrol = driver.tickCount + 40;
        nextPlan = reverseUntil = 0;
        advancing = false;
    }

    short search(PatrolTankEntity tank, Vec3 report, boolean suppressing) {
        if (home == null) start(tank);
        if (suppressing) return hold(tank, report);
        if (report != null) return pursue(tank, report);
        int now = driver.tickCount;
        if (now < nextPatrol) return BRAKE;
        if (patrol == null || distance(tank, patrol) < 4) {
            var random = driver.getRandom();
            float heading = tank.getYRot() + random.nextInt(81) - 40;
            patrol = distance(tank, home) > 64 ? home
                    : tank.position().add(Vec3.directionFromRotation(0, heading).scale(18 + random.nextInt(13)));
            nextPlan = 0;
        }
        return drive(tank, patrol, true);
    }

    short pursue(PatrolTankEntity tank, Vec3 point) {
        patrol = null;
        nextPatrol = driver.tickCount + 40;
        if (distance(tank, point) <= 15) return hold(tank, point);
        return drive(tank, point, false);
    }

    private short hold(PatrolTankEntity tank, Vec3 point) {
        waypoint = lastProgress = null;
        nextPlan = reverseUntil = 0;
        if (point == null || tank.getDeltaMovement().horizontalDistance() > .08) return BRAKE;
        short turn = steering(error(tank, point));
        return turn == 0 ? BRAKE : turn;
    }

    private short drive(PatrolTankEntity tank, Vec3 goal, boolean scouting) {
        int now = driver.tickCount;
        if (now < reverseUntil) return safe(tank, -1) ? REVERSE : BRAKE;
        if (now >= nextPlan || plannedGoal == null || plannedGoal.subtract(goal).horizontalDistanceSqr() > 25
                || waypoint != null && distance(tank, waypoint) < 1.6) {
            waypoint = new TankRoute(tank, TankRoute.HORIZON + 4).waypoint(tank.position(), goal);
            plannedGoal = goal;
            nextPlan = now + 30;
        }
        if (waypoint == null) {
            lastProgress = null;
            if (!scouting) {
                short turn = steering(error(tank, goal));
                return turn == 0 ? BRAKE : turn;
            }
            patrol = tank.position().add(Vec3.directionFromRotation(0,
                    tank.getYRot() + 90 + driver.getRandom().nextInt(181)).scale(22));
            nextPatrol = now + 16;
            nextPlan = 0;
            return BRAKE;
        }

        double error = error(tank, waypoint);
        double speed = tank.getDeltaMovement().horizontalDistance();
        short turn = steering(error);
        // Hysteresis prevents a slow pivot from repeatedly engaging the gearbox.
        advancing = Math.abs(error) < (advancing ? 25 : 14);
        if (!advancing) {
            lastProgress = null;
            return speed > .13 ? BRAKE : turn;
        }
        if (lastProgress == null || distance(tank, lastProgress) > .65) {
            progressAt = now;
            lastProgress = tank.position();
        } else if (now - progressAt > 55) {
            // A dynamic obstacle or a snag on the tracks: back out briefly, then replan.
            lastProgress = null;
            nextPlan = 0;
            if (scouting) patrol = null;
            if (safe(tank, -1)) {
                reverseUntil = now + 14;
                return REVERSE;
            }
        }
        if (!safe(tank, 1)) return turn == 0 ? BRAKE : turn;
        double limit = scouting ? .19 : distance(tank, goal) > 40 ? .34 : .22;
        if (distance(tank, waypoint) < 6) limit = .12;
        if (speed > limit + .06) return BRAKE;
        return (short)(turn | (speed < limit ? FORWARD : 0));
    }

    private static double distance(PatrolTankEntity tank, Vec3 point) {
        return point.subtract(tank.position()).horizontalDistance();
    }

    static double error(PatrolTankEntity tank, Vec3 point) {
        Vec3 delta = point.subtract(tank.position());
        return Mth.wrapDegrees(Math.toDegrees(Math.atan2(-delta.x, delta.z)) - tank.getYRot());
    }

    private static short steering(double error) {
        if (error < -5) return LEFT;
        if (error > 5) return RIGHT;
        return 0;
    }

    private static boolean safe(PatrolTankEntity tank, int sign) {
        var front = tank.getForwardDirection();
        double ahead = sign * (4.5 + 4 * tank.getDeltaMovement().horizontalDistance());
        Vec3 end = tank.position().add(front.x * ahead, 0, front.z * ahead);
        return new TankRoute(tank, 10).straight(tank.position(), end);
    }
}
