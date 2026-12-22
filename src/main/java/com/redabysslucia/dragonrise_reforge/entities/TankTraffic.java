package com.redabysslucia.dragonrise_reforge.entities;

import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Local traffic signals between NPC drivers. All distances refer to the hull centre. */
final class TankTraffic {
    record Lane(Vec3 from, Vec3 to) {
        boolean contains(double x, double y, double z) {
            double dx = to.x - from.x, dz = to.z - from.z;
            double length = dx * dx + dz * dz;
            if (length < 1) return false;
            double t = ((x - from.x) * dx + (z - from.z) * dz) / length;
            if (t < 0 || t > 1) return false;
            double height = from.y + (to.y - from.y) * t;
            if (height < y - .5 || height > y + 3.8) return false;
            double across = (x - from.x) * dz - (z - from.z) * dx;
            return across * across < 4.5 * 4.5 * length;
        }
    }

    private List<PatrolTankEntity> neighbours = List.of();
    private final List<Lane> lanes = new ArrayList<>();
    private int refresh, clearUntil, givingWayTo = -1;
    private Vec3 exit;

    void reset() {
        neighbours = List.of();
        lanes.clear();
        refresh = clearUntil = 0;
        givingWayTo = -1;
        exit = null;
    }

    List<Lane> lanes() { return lanes; }

    private static boolean friendly(PatrolTankEntity other, PathfinderMob driver) {
        return other.isAlive() && !other.isWreck() && other.getActiveDriver() instanceof PathfinderMob crew
                && BattleOrders.allies(driver, crew) && crew.isAlive() && ArmoredCarGoal.isDriving(crew, other);
    }

    /** Give a reversing lead tank priority even when it cannot yet engage reverse. */
    Vec3 update(PatrolTankEntity tank, PathfinderMob driver, Vec3 post, boolean withdrawing) {
        int now = driver.tickCount;
        if (now >= refresh) {
            refresh = now + 10;
            neighbours = tank.level().getEntitiesOfClass(PatrolTankEntity.class,
                    tank.getBoundingBox().inflate(CombatSenses.TANK_FIRE, 48, CombatSenses.TANK_FIRE),
                    other -> other != tank && friendly(other, driver));
        }
        lanes.clear();
        Vec3 here = tank.position();
        PatrolTankEntity lead = null;
        Lane crossing = null;
        double nearest = 18;
        for (var other : neighbours) {
            if (!friendly(other, driver)) continue;
            Vec3 delta = here.subtract(other.position());
            if (Math.abs(delta.y) < 4 && delta.horizontalDistanceSqr() < 20 * 20 && other.reversing()) {
                var f = other.getForwardDirection();
                double behind = -(delta.x * f.x + delta.z * f.z);
                double side = delta.x * f.z - delta.z * f.x;
                if (behind > 1 && behind < nearest && Math.abs(side) < 5.6) {
                    nearest = behind;
                    lead = other;
                }
            }
            Vec3 point = other.firingPoint();
            if (point == null) continue;
            var lane = new Lane(other.getShootPos("Cannon", 1f), point);
            // A vehicle already crossing the line must be able to drive out of it.
            if (lane.contains(here.x, here.y, here.z)) {
                if (crossing == null) crossing = lane;
            } else lanes.add(lane);
        }
        if (lead == null && withdrawing) {
            exit = null;
            return null;
        }
        int source = lead == null ? -1 : lead.getId();
        if (exit != null && (source == givingWayTo || lead == null) && now < clearUntil
                && exit.subtract(here).horizontalDistanceSqr() > 2.25) return exit;
        exit = null;
        if (lead == null && crossing == null) return null;

        Vec3 axis, origin;
        if (lead != null) {
            var f = lead.getForwardDirection();
            axis = new Vec3(f.x, 0, f.z);
            origin = lead.position();
        } else {
            origin = crossing.from;
            axis = crossing.to.subtract(origin).multiply(1, 0, 1).normalize();
        }
        Vec3 side = new Vec3(axis.z, 0, -axis.x);
        double lateral = here.subtract(origin).dot(side);
        double preference = Math.abs(lateral) > 1 ? lateral : post == null ? 0 : post.subtract(origin).dot(side);
        int sign = preference == 0 ? ((tank.getId() & 1) == 0 ? 1 : -1) : (preference > 0 ? 1 : -1);
        var terrain = new TankRoute(tank, 16, lanes);
        // Try a diagonal retreat, a straight retreat, then a lateral exit in tight columns.
        for (int back : lead != null ? new int[]{10, 0} : new int[]{0, 4}) {
            for (int flank : new int[]{sign, -sign, 0}) {
                if (flank == 0 && (lead == null || back == 0)) continue;
                double offset = flank == 0 ? 0 : flank * 8 - lateral;
                Vec3 end = here.add(side.scale(offset)).subtract(axis.scale(back));
                if (!terrain.straight(here, end)) continue;
                givingWayTo = source;
                clearUntil = now + 32;
                exit = end;
                return end;
            }
        }
        // A third vehicle may be blocking our own exit. Propagate the request down the column.
        if (lead != null && axis.dot(Vec3.directionFromRotation(0, tank.getYRot())) > .65) tank.requestReverse();
        return here;
    }
}
