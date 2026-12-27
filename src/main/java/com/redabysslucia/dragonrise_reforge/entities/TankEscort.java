package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.init.ModDamageTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.EnumSet;

import static com.redabysslucia.dragonrise_reforge.entities.ArmoredCarGoal.*;

/** One foot soldier's place in a moving patrol. All offsets are relative to the hull, not its turret. */
final class TankEscort extends Goal {
    private static final int PLACES = 8;
    private static final AABB HULL = new AABB(-1.85, .15, -3.45, 1.85, 2.05, 3.45);
    private static final AABB TRACKS = new AABB(-2.75, -2, -4.8, 2.75, 3, 4.8);
    private final PathfinderMob mob;
    private final SquadMovement movement;
    private PatrolTankEntity vehicle, hazard;
    private boolean deferred;
    private int slot, nextScan, nextMove, dodgeUntil, escapeSide, blockedSince;
    private int withdrawAt, peekEnds;

    TankEscort(PathfinderMob mob, SquadMovement movement) {
        this.mob = mob;
        this.movement = movement;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    private static boolean friendly(PathfinderMob soldier, PatrolTankEntity tank) {
        return tank.isAlive() && !tank.isWreck() && tank.level() == soldier.level()
                && tank.getActiveDriver() instanceof PathfinderMob driver && driver.isAlive()
                && BattleOrders.allies(driver, soldier) && ArmoredCarGoal.isDriving(driver, tank);
    }

    static boolean friendlyImpact(PathfinderMob soldier, DamageSource damage) {
        return !soldier.isPassenger() && damage.getDirectEntity() instanceof PatrolTankEntity tank
                && (damage.is(ModDamageTypes.VEHICLE_STRIKE) || damage.is(ModDamageTypes.VEHICLE_CRUSH))
                && friendly(soldier, tank);
    }

    private static Vec3 forward(PatrolTankEntity tank) {
        var f = tank.getForwardDirection();
        return new Vec3(f.x, 0, f.z);
    }

    private static Vec3 side(Vec3 front) { return new Vec3(front.z, 0, -front.x); }

    private static Vec3 local(PatrolTankEntity tank, Vec3 world) {
        Vec3 delta = world.subtract(tank.position()), front = forward(tank);
        return new Vec3(delta.dot(side(front)), delta.y, delta.dot(front));
    }

    /** Called for every NPC throttle command, including a ram, a stuck recovery and a traffic detour. */
    static short guard(PatrolTankEntity tank, PathfinderMob driver, short keys) {
        boolean reverse = (keys & REVERSE) != 0;
        if (reverse) tank.requestReverse();
        // During a direction change the tracks may still be rolling the other way.
        boolean advancing = (keys & FORWARD) != 0 || tank.getDeltaMovement().dot(forward(tank)) > .035;
        boolean backing = reverse || tank.reversing();
        if (!advancing && !backing) return keys;
        double speed = tank.getDeltaMovement().horizontalDistance();
        double stop = 8 + speed * 14;
        boolean brake = false;
        for (var friend : tank.level().getEntitiesOfClass(PathfinderMob.class, tank.getBoundingBox().inflate(stop + 6, 3, stop + 6),
                a -> a instanceof ArmedNpc && BattleOrders.allies(driver, a))) {
            if (!friend.isAlive() || friend.isPassenger()) continue;
            Vec3 offset = local(tank, friend.position());
            if (Math.abs(offset.y) > 2.6 || Math.abs(offset.x) > 3.15) continue;
            if (offset.z < -1 && !backing || offset.z > 1 && !advancing) continue;
            double along = Math.abs(offset.z);
            if (along > stop + 5) continue;
            var escort = ((ArmedNpc)friend).combat().escort;
            escort.warn(tank, offset.x);
            if (along < stop) brake = true;
        }
        return brake ? BRAKE : keys;
    }

    private void warn(PatrolTankEntity tank, double lateral) {
        if (hazard != tank || mob.tickCount >= dodgeUntil) {
            hazard = tank;
            escapeSide = Math.abs(lateral) > .4 ? (lateral < 0 ? -1 : 1) : sign();
            nextMove = 0;
        }
        dodgeUntil = mob.tickCount + 18;
    }

    private int sign() { return ((vehicle == null ? mob.getId() : slot) & 1) == 0 ? -1 : 1; }

    private boolean attached() {
        return vehicle != null && !mob.isPassenger() && !BattleOrders.directed(mob) && friendly(mob, vehicle)
                && mob.distanceToSqr(vehicle) <= 42 * 42 && Math.abs(mob.getY() - vehicle.getY()) < 6;
    }

    private boolean join() {
        if (attached()) return true;
        vehicle = null;
        if (mob.isPassenger() || BattleOrders.directed(mob) || mob.tickCount < nextScan) return false;
        nextScan = mob.tickCount + 16 + Math.floorMod(mob.getId(), 6);
        var tanks = mob.level().getEntitiesOfClass(PatrolTankEntity.class, mob.getBoundingBox().inflate(28, 5, 28),
                tank -> friendly(mob, tank) && tank.getEnergy() > 0 && mob.distanceToSqr(tank) <= 28 * 28);
        if (tanks.isEmpty()) return false;
        tanks.sort(Comparator.comparingDouble(mob::distanceToSqr));
        for (var tank : tanks) {
            boolean[] used = new boolean[PLACES];
            for (var ally : mob.level().getEntitiesOfClass(PathfinderMob.class, tank.getBoundingBox().inflate(42, 6, 42),
                    a -> a instanceof ArmedNpc && BattleOrders.allies(mob, a))) {
                if (ally == mob || !ally.isAlive()) continue;
                var escort = ((ArmedNpc)ally).combat().escort;
                if (escort.vehicle == tank && escort.attached()) used[escort.slot] = true;
            }
            Vec3 offset = local(tank, mob.position());
            int preferred = offset.x < 0 ? 0 : 1;
            // Claim a place on the nearer side first. Rear ranks stand clear of the tracks.
            int first = Math.abs(offset.x) < 2.5 && offset.z < -3 ? 2 : 0;
            for (int i = 0; i < PLACES; i++) {
                int candidate = (i < 4 ? i ^ first : i) ^ preferred;
                if (used[candidate]) continue;
                slot = candidate;
                vehicle = tank;
                nextMove = blockedSince = 0;
                withdrawAt = peekEnds = 0;
                return true;
            }
        }
        return false;
    }

    @Override public boolean requiresUpdateEveryTick() { return true; }
    @Override public boolean canUse() { return !mob.isPassenger() && (hazard != null || join()); }
    @Override public void start() { movement.reset(); nextMove = 0; }
    @Override public void stop() { movement.reset(); nextMove = 0; }

    @Override public void tick() {
        if (evade()) return;
        follow(null, false, false);
    }

    /** A collision warning overrides firing, sheltering and ordinary advance orders. */
    boolean evade() {
        if (hazard == null && attached() && vehicle.reversing()) {
            Vec3 pos = local(vehicle, mob.position());
            if (pos.z < 1 && pos.z > -16 && Math.abs(pos.x) <= 3.2) warn(vehicle, pos.x);
        }
        if (hazard == null) return false;
        Vec3 offset = local(hazard, mob.position());
        if (!friendly(mob, hazard) || mob.tickCount >= dodgeUntil || Math.abs(offset.x) > 4.4
                || Math.abs(offset.z) > 23) {
            hazard = null;
            nextMove = 0;
            return false;
        }
        if (mob.tickCount < nextMove) return true;
        nextMove = mob.tickCount + 4;
        Vec3 right = side(forward(hazard));
        for (int direction : new int[]{escapeSide, -escapeSide}) {
            for (int dist : new int[]{6, 5, 4}) {
                Vec3 exit = mob.position().add(right.scale(direction * dist - offset.x));
                if (walk(hazard, exit, 1.52, true)) {
                    escapeSide = direction;
                    return true;
                }
            }
        }
        mob.getNavigation().stop();
        return true;
    }

    boolean screened(Vec3 threat) {
        if (!attached()) return false;
        Vec3 body = mob.position().add(0, mob.getBbHeight() * .69, 0);
        if (!vehicle.getOBBs().isEmpty()) return vehicle.clipVehicleParts(body, threat) != null;
        return HULL.clip(local(vehicle, body), local(vehicle, threat)).isPresent();
    }

    private int phase() { return Math.floorMod(mob.tickCount + slot * 17, 100); }

    boolean withdrawing() {
        return mob.tickCount < peekEnds && attached();
    }

    boolean peeking() {
        return vehicle != null && phase() >= 43 && (mob.tickCount < withdrawAt || mob.tickCount >= peekEnds);
    }

    void afterShot() {
        if (!peeking() || mob.tickCount < peekEnds) return;
        peekEnds = mob.tickCount + 100 - phase();
        withdrawAt = Math.min(peekEnds, mob.tickCount + 8);
    }

    boolean follow(Vec3 threat, boolean danger, boolean inRange) {
        if (!join()) return false;
        if (danger && mob.distanceToSqr(vehicle) > 18 * 18) return false;
        if (threat != null && !danger && mob.distanceToSqr(threat) < 10 * 10) return false;
        if (mob.tickCount < nextMove && mob.tickCount != withdrawAt) return blockedSince == 0;
        nextMove = mob.tickCount + 6;
        Vec3 front = forward(vehicle);
        Vec3 center = vehicle.position();
        boolean shelter = threat != null && (danger || inRange);
        if (shelter) {
            Vec3 toward = threat.subtract(center).multiply(1, 0, 1).normalize();
            if (toward.lengthSqr() < .5) return false;
            front = toward;
        }
        int row = slot / 2;
        boolean peek = shelter && !danger && peeking();
        double across = shelter ? (peek ? 5.3 : .8) : (row % 2 == 0 ? 4.5 : 1.2);
        double back = shelter ? (peek ? 1.1 : 6.5) + row * 2.1 : switch (row) {
            case 0 -> 1.7;
            case 1 -> 6.7;
            case 2 -> 5.8;
            default -> 9.2;
        };
        Vec3 goal = center.subtract(front.scale(back)).add(side(front).scale(across * sign()));
        if (!shelter) goal = goal.add(vehicle.getDeltaMovement().multiply(1, 0, 1).scale(5));
        Vec3 relative = local(vehicle, goal);
        if (vehicle.reversing() && relative.z < 0 && Math.abs(relative.x) < 4.5)
            goal = goal.add(side(forward(vehicle)).scale(sign() * 5.4 - relative.x));
        if (danger && goal.distanceToSqr(threat) < mob.distanceToSqr(threat) && !screened(threat)) return false;
        if (mob.distanceToSqr(goal) < 1.8) {
            mob.getNavigation().stop();
            blockedSince = 0;
            return true;
        }

        // Walk around the hull rather than asking vanilla navigation to walk through an entity.
        Vec3 here = local(vehicle, mob.position());
        if (TRACKS.clip(here, local(vehicle, goal)).isPresent()) {
            int flank = Math.abs(here.x) > .8 ? (here.x < 0 ? -1 : 1) : sign();
            double z = here.z > 4.8 ? 5.8 : -5.8;
            if (Math.abs(here.x) > 3.3) z = local(vehicle, goal).z > 0 ? 5.8 : -5.8;
            goal = center.add(side(forward(vehicle)).scale(flank * 4.6)).add(forward(vehicle).scale(z));
        }
        deferred = false;
        if (walk(vehicle, goal, mob.distanceToSqr(goal) > 81 ? 1.36 : 1.13, false)) {
            blockedSince = 0;
            return true;
        }
        if (deferred) {
            nextMove = mob.tickCount + 1 + Math.floorMod(mob.getId(), 3);
            return blockedSince == 0;
        }
        if (blockedSince == 0) blockedSince = mob.tickCount;
        if (mob.tickCount - blockedSince > 40) {
            vehicle = null;
            nextScan = mob.tickCount + 60;
        }
        // A failed path used to run A* again on every tick until the vehicle was dropped.
        nextMove = mob.tickCount + 6 + Math.floorMod(mob.getId(), 4);
        return false;
    }

    private boolean walk(PatrolTankEntity tank, Vec3 goal, double speed, boolean escape) {
        BlockPos pos = movement.floor(BlockPos.containing(goal.add(0, .45, 0)));
        if (pos == null) return false;
        var path = mob.getNavigation().getPath();
        // Keep a path whose endpoint still matches the moving slot. Check every
        // remaining node against the current hull even when the path was reused.
        boolean reuse = !escape && path != null && !path.isDone() && path.canReach()
                && path.getTarget().distSqr(pos) <= 1;
        if (!reuse) {
            if (!escape && !CombatWork.of(mob.level()).path()) {
                deferred = true;
                return false;
            }
            path = movement.localPath(pos, escape);
        }
        if (path == null || !path.canReach()) return false;
        Vec3 here = local(tank, mob.position());
        for (int i = path.getNextNodeIndex(); i < path.getNodeCount(); i++) {
            Vec3 p = local(tank, Vec3.atBottomCenterOf(path.getNodePos(i)));
            if (TRACKS.contains(p) && (!escape || Math.abs(p.x) + .5 < Math.abs(here.x))) {
                if (reuse) mob.getNavigation().stop();
                return false;
            }
        }
        return reuse || mob.getNavigation().moveTo(path, speed);
    }
}
