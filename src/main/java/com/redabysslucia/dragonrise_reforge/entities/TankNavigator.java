package com.redabysslucia.dragonrise_reforge.entities;


import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.phys.Vec3;

import static com.redabysslucia.dragonrise_reforge.entities.ArmoredCarGoal.*;

/** NPC orders go through SBW's tracked drive inputs, including neutral steering. */
final class TankNavigator {
    private static final int BACK_OFF = 60, CLEAR = 80, STOP = 110, CLOSE_IN = 130;
    private enum Spacing { RETREAT, HOLD, APPROACH }
    private Spacing spacing = Spacing.HOLD;
    private Vec3 escapeHeading;
    private int recheckEscape;
    private final PathfinderMob driver;
    private final TankTraffic traffic = new TankTraffic();
    private Vec3 home, patrol, waypoint, plannedGoal, lastProgress;
    private int nextPlan, nextPatrol, progressAt, reverseUntil;
    private boolean advancing;

    TankNavigator(PathfinderMob driver) { this.driver = driver; }

    void stop() { traffic.reset(); }

    void clearWaypoint() {
        waypoint = plannedGoal = lastProgress = null;
        nextPlan = reverseUntil = 0;
        advancing = false;
    }

    void start(PatrolTankEntity tank) {
        endDuel();
        traffic.reset();
        home = tank.position();
        patrol = waypoint = plannedGoal = lastProgress = null;
        nextPatrol = driver.tickCount + 40;
        nextPlan = reverseUntil = 0;
        advancing = false;
    }

    short makeRoom(PatrolTankEntity tank, LivingEntity visible) {
        var senses = ((ArmedNpc)driver).combat().senses;
        boolean danger = visible != null && CombatSenses.tank(visible.getRootVehicle())
                && distance(tank, visible.getRootVehicle().position()) < BACK_OFF;
        Vec3 exit = traffic.update(tank, driver, senses.supportPost(visible), danger || spacing == Spacing.RETREAT);
        if (exit == null) return 0;
        waypoint = lastProgress = null;
        nextPlan = reverseUntil = 0;
        if (distance(tank, exit) < 1) return BRAKE;
        double turn = error(tank, exit);
        boolean reverse = Math.abs(turn) > 90;
        if (reverse) {
            turn = Mth.wrapDegrees(turn + 180);
            if (Math.abs(turn) < 45) tank.requestReverse();
        }
        short steer = steering(turn);
        if (Math.abs(turn) > 42) return tank.getDeltaMovement().horizontalDistance() > .13 ? BRAKE : steer;
        if (!safe(tank, reverse ? -1 : 1)) return steer == 0 ? BRAKE : steer;
        return (short)((reverse ? REVERSE : FORWARD) | steer);
    }

    short support(PatrolTankEntity tank, Vec3 enemy, boolean armor, Vec3 post) {
        patrol = null;
        nextPatrol = driver.tickCount + 40;
        if (armor) {
            double range = distance(tank, enemy);
            if (range < BACK_OFF || spacing == Spacing.RETREAT && range < CLEAR) return duel(tank, enemy, false);
            // Travel around the enemy's stand-off circle instead of cutting straight across it.
            Vec3 radial = tank.position().subtract(enemy).multiply(1, 0, 1).normalize();
            Vec3 target = post.subtract(enemy).multiply(1, 0, 1);
            double angle = Math.atan2(radial.z * target.x - radial.x * target.z, radial.dot(target));
            double step = Math.toRadians(26);
            if (Math.abs(angle) > step) {
                Vec3 next = radial.yRot((float)Math.copySign(step, angle));
                post = enemy.add(next.scale(Math.max(target.length(), range - 45)));
            }
        }
        endDuel();
        if (distance(tank, post) <= 5) return hold(tank, enemy);
        return drive(tank, post, false);
    }

    short search(PatrolTankEntity tank, Vec3 report, boolean armor, Vec3 rally, boolean suppressing) {
        if (home == null) start(tank);
        if (armor && report != null) {
            // Never charge a tank on a gunner's bearing or a squad report.
            if (suppressing || distance(tank, report) <= CLEAR || rally == null || distance(tank, rally) < 16)
                return duel(tank, report, !suppressing);
        }
        endDuel();
        if (suppressing) return hold(tank, report);
        if (rally != null && distance(tank, rally) >= 16) return pursue(tank, rally);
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

    short ordered(PatrolTankEntity tank, Vec3 point) {
        endDuel();
        patrol = null;
        return drive(tank, point, false);
    }

    short pursue(PatrolTankEntity tank, Vec3 point) {
        endDuel();
        patrol = null;
        nextPatrol = driver.tickCount + 40;
        if (distance(tank, point) <= 15) return hold(tank, point);
        return drive(tank, point, false);
    }

    void endDuel() {
        spacing = Spacing.HOLD;
        escapeHeading = null;
    }

    short duel(PatrolTankEntity tank, Vec3 point, boolean canAdvance) {
        patrol = null;
        nextPatrol = driver.tickCount + 40;
        double range = distance(tank, point);
        if (range < BACK_OFF || spacing == Spacing.RETREAT && range < CLEAR) {
            spacing = Spacing.RETREAT;
            waypoint = lastProgress = null;
            nextPlan = reverseUntil = 0;
            return withdraw(tank, point);
        }
        escapeHeading = null;
        if (canAdvance && (range > CLOSE_IN || spacing == Spacing.APPROACH && range > STOP)) {
            spacing = Spacing.APPROACH;
            return drive(tank, point, false);
        }
        spacing = Spacing.HOLD;
        return hold(tank, point);
    }

    private short withdraw(PatrolTankEntity tank, Vec3 point) {
        // Keep the frontal armour towards the threat, pivoting for an angled exit if necessary.
        Vec3 facing = point.subtract(tank.position()).multiply(1, 0, 1).normalize();
        if (Math.abs(error(tank, point)) < 50) tank.requestReverse();
        if (escapeHeading == null || driver.tickCount >= recheckEscape || escapeHeading.dot(facing) < .4) {
            recheckEscape = driver.tickCount + 16;
            escapeHeading = facing;
            var terrain = new TankRoute(tank, 12, traffic.lanes());
            int side = (tank.getId() & 1) == 0 ? 1 : -1;
            for (int angle : new int[]{0, 28, -28, 55, -55}) {
                Vec3 heading = facing.yRot((float)Math.toRadians(side * angle));
                if (terrain.straight(tank.position(), tank.position().subtract(heading.scale(6)))) {
                    escapeHeading = heading;
                    break;
                }
            }
        }
        double turn = error(tank, tank.position().add(escapeHeading));
        short steer = steering(turn);
        if (Math.abs(turn) > 18) return tank.getDeltaMovement().horizontalDistance() > .12 ? BRAKE : steer;
        if (!safe(tank, -1)) return steer == 0 ? BRAKE : steer;
        return (short)(REVERSE | steer);
    }

    short face(PatrolTankEntity tank, Vec3 point) {
        endDuel();
        return hold(tank, point);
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
            if (!CombatWork.of(tank.level()).route()) {
                // Retry on a later tick. Never drive blind when the planning budget is spent.
                nextPlan = now + 1;
                return BRAKE;
            }
            waypoint = new TankRoute(tank, TankRoute.HORIZON + 4, traffic.lanes()).waypoint(tank.position(), goal);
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

    private boolean safe(PatrolTankEntity tank, int sign) {
        var front = tank.getForwardDirection();
        double ahead = sign * (4.5 + 4 * tank.getDeltaMovement().horizontalDistance());
        Vec3 end = tank.position().add(front.x * ahead, 0, front.z * ahead);
        return new TankRoute(tank, 10, traffic.lanes()).straight(tank.position(), end);
    }
}
