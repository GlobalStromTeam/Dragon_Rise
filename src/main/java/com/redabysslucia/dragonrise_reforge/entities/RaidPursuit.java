package com.redabysslucia.dragonrise_reforge.entities;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;

import java.util.UUID;

/** Movement hints only. CombatSenses must independently see an opponent before the weapons can engage. */
final class RaidPursuit {
    private final TerroristEntity mob;
    private UUID player;
    private Path pursuitPath;
    private BlockPos defense, waypoint;
    private int selectAt, planAt, progressAt, attempts, detourUntil, pathNode = -1;
    private int markerSearchAt, lastWalk = -1;
    private Vec3 detour;
    private double best;

    RaidPursuit(TerroristEntity mob) { this.mob = mob; }

    private boolean valid(ServerPlayer p) {
        return p != null && p.level() == mob.level() && p.isAlive() && !p.isRemoved() && !p.hasDisconnected()
                && !p.isSpectator() && !p.isCreative() && !(p instanceof FakePlayer)
                && !mob.isAlliedTo(p) && !AirThreat.airborne(p) && BattleOrders.opponent(mob, p, true)
                && p.getRootVehicle() != mob.getRootVehicle()
                && p.distanceToSqr(mob.getRootVehicle()) <= CombatSenses.SIGHT * CombatSenses.SIGHT
                && !(mob.getVehicle() instanceof PatrolTankEntity tank && TankSmoke.applies(mob, tank)
                    && TankSmoke.obscured(mob, tank, CombatSenses.aimPoint(p.getRootVehicle())));
    }

    // A defense point can have a second fight close by. Prefer its own players over unrelated passers-by.
    private void findDefense(ServerLevel level) {
        if (defense != null || mob.tickCount < markerSearchAt || !mob.getTags().contains("dr_def_unit")) return;
        markerSearchAt = mob.tickCount + 100;
        var board = level.getScoreboard();
        var objective = board.getObjective("dr_owner");
        if (objective == null || !board.hasPlayerScore(mob.getStringUUID(), objective)) return;
        int owner = board.getOrCreatePlayerScore(mob.getStringUUID(), objective).getScore();
        for (var stand : level.getEntitiesOfClass(ArmorStand.class, mob.getBoundingBox().inflate(96),
                s -> s.getTags().contains("dr_defense_site") || s.getTags().contains("dr_def_current"))) {
            if (board.hasPlayerScore(stand.getStringUUID(), objective)
                    && board.getOrCreatePlayerScore(stand.getStringUUID(), objective).getScore() == owner) {
                defense = stand.blockPosition();
                break;
            }
        }
    }

    ServerPlayer choose() {
        var level = (ServerLevel) mob.level();
        var current = player != null && level.getEntity(player) instanceof ServerPlayer p ? p : null;
        if (mob.tickCount < selectAt && (player == null || valid(current))) return current;
        findDefense(level);
        selectAt = mob.tickCount + 16 + Math.floorMod(mob.getId(), 7);
        ServerPlayer selected = null;
        double score = Double.MAX_VALUE;
        for (var candidate : level.players()) {
            if (!valid(candidate)) continue;
            double distance = candidate.distanceToSqr(mob.getRootVehicle());
            if (candidate == current) distance *= .75;
            if (BattleOrders.designated(mob, candidate)) {
                selected = candidate;
                break;
            }
            if (defense != null && !defense.closerToCenterThan(candidate.position(), 25)) distance += 16000;
            if (distance < score) {
                selected = candidate;
                score = distance;
            }
        }
        if (current != selected || player != null && selected == null) {
            player = selected == null ? null : selected.getUUID();
            if (pursuitPath != null && !mob.isPassenger() && mob.getNavigation().getPath() == pursuitPath)
                mob.getNavigation().stop();
            resetRoute();
        }
        return selected;
    }

    void resetRoute() {
        planAt = detourUntil = attempts = 0;
        best = Double.POSITIVE_INFINITY;
        pathNode = -1;
        waypoint = null;
        pursuitPath = null;
    }

    Vec3 destination() {
        var root = mob.getRootVehicle();
        // Yield immediately to an actual contact, including a different visible opponent.
        var senses = mob.combat().senses;
        if (senses.danger() != null || mob.getTarget() != null && (senses.recent(mob.getTarget()) || senses.hasFiringLane())) {
            best = Double.POSITIVE_INFINITY;
            detourUntil = 0;
            return null;
        }
        var p = choose();
        if (p == null) return root.position();
        return approach(p);
    }

    private Vec3 approach(ServerPlayer p) {
        var root = mob.getRootVehicle();
        var goal = p.getRootVehicle().position();
        int now = mob.tickCount;
        if (now < detourUntil && root.position().subtract(detour).horizontalDistanceSqr() > 4) return detour;
        var offset = goal.subtract(root.position());
        double distance = offset.length();
        boolean tank = root instanceof PatrolTankEntity;
        boolean advanced = false;
        var route = mob.getNavigation().getPath();
        if (route != null && !route.isDone() && route.canReach()) {
            int node = route.getNextNodeIndex();
            if (node > pathNode) {
                pathNode = node;
                advanced = true;
            }
        }
        if (distance < best - 1 || now - progressAt > 160 || advanced) {
            best = distance;
            progressAt = now;
        }
        if (now - progressAt >= (tank ? 80 : 42) && distance > 1) {
            // Try alternating flanks when the next straight leg ends at the same wall repeatedly.
            int side = ((mob.getId() + attempts++) & 1) == 0 ? 1 : -1;
            double step = (tank ? 12 : 9) / distance;
            detour = root.position().add(-offset.z * side * step, 0, offset.x * side * step);
            detourUntil = now + (tank ? 80 : 35);
            progressAt = detourUntil;
            planAt = 0;
            return detour;
        }
        return goal;
    }

    void walk() {
        // Crossing the two-block boundary on approach or return is still part
        // of the cover order. Do not replace it with a path through the corner.
        if (mob.getTarget() != null && mob.combat().movement.takingCover()) return;
        walk(null);
    }

    void walk(ServerPlayer tracked) {
        int now = mob.tickCount;
        // Time spent under a different movement order (dispersal, cover, riding)
        // is not time stuck on this route. Replan from the soldier's new position.
        if (now > lastWalk + 1) resetRoute();
        lastWalk = now;
        if (now < planAt) return;
        // GroundPathNavigation cannot begin a route while falling. In particular,
        // don't spend the first planning window before a newly spawned unit lands.
        if (!mob.onGround() && !mob.isInWaterOrBubble() && mob.getNavigation().isDone()) return;
        var goal = tracked == null ? destination() : approach(tracked);
        if (goal == null) return;
        if (goal.equals(mob.position())) {
            mob.getNavigation().stop();
            planAt = now + 8;
            return;
        }
        var delta = goal.subtract(mob.position());
        if ((tracked == null || mob.role.launcher()) && delta.lengthSqr() < 9 && Math.abs(delta.y) < .4
                && CombatSenses.clear(mob, mob.getEyePosition(), goal.add(0, 1, 0))) {
            mob.getNavigation().stop();
            planAt = now + 8;
            return;
        }
        var nav = mob.getNavigation();
        // Don't cut short a path that is still going round a wall to the same side of the player.
        var route = nav.getPath();
        if (route != null && !route.isDone() && route.canReach() && route.getTarget().equals(waypoint)
                && now >= detourUntil && (waypoint.equals(BlockPos.containing(goal))
                || waypoint.distToCenterSqr(goal) < delta.lengthSqr() - 4
                && Math.abs(waypoint.getY() - goal.y) < 1.5)) {
            planAt = now + 6;
            return;
        }
        var work = CombatWork.of(mob.level());
        if (!work.path()) {
            planAt = now + 1 + Math.floorMod(mob.getId(), 3);
            return;
        }
        planAt = now + 12 + Math.floorMod(mob.getId(), 6);
        var origin = mob.blockPosition();
        // A short straight-line distance can conceal a long walk around walls and up stairs.
        // PathNavigationRegion reads getChunkNow. Validate the actual route instead of
        // requiring the entire square around a nearby player to be loaded.
        boolean local = delta.lengthSqr() < 24 * 24
                || Math.abs(delta.y) > 1 && delta.horizontalDistanceSqr() < 40 * 40;
        int routeReach = local ? CombatSenses.SIGHT : loadedRange(origin);
        if (routeReach == 0) return;
        // A complete route to the target's actual floor comes first. The old straight-line
        // sample often landed on the ground beneath an upper room and then accepted a partial
        // path to that spot, leaving the pursuer circling the outside wall.
        var targetFloor = mob.combat().movement.floor(BlockPos.containing(goal));
        if (targetFloor != null && mob.level().getWorldBorder().isWithinBounds(targetFloor)) {
            var path = nav.createPath(targetFloor, 0, routeReach);
            if (follow(path, targetFloor, true)) return;
            // A solid ceiling or a sealed landing is not a request to walk
            // directly underneath it. Retry after the door/blocks can change.
            if (local && delta.y > 1 && delta.horizontalDistanceSqr() < 12 * 12
                    && path != null && !path.canReach()) {
                progressAt = now;
                planAt = now + 24 + Math.floorMod(mob.getId(), 7);
                return;
            }
        }
        if (local) routeReach = loadedRange(origin);
        if (routeReach == 0) return;
        // Bound the vanilla path region, and request a real floor even when a wall occupies the midpoint.
        int reach = Math.min(routeReach, 26);
        double leg = Math.min(delta.length(), reach - 5);
        var step = delta.normalize().scale(leg);
        for (int n = 0; n < 5; n++) {
            double angle = switch (n) {
                case 1 -> .45;
                case 2 -> -.45;
                case 3 -> .9;
                case 4 -> -.9;
                default -> 0;
            };
            var offset = step.yRot((float) angle);
            BlockPos floor = null;
            // A hill or a drop can put the interpolated endpoint in midair. Sample closer steps too.
            for (int i = 0; i <= 2 && floor == null; i++) {
                var pos = BlockPos.containing(mob.position().add(offset.scale(1 - .25 * i)));
                floor = mob.combat().movement.floor(pos);
                if (floor == null) floor = mob.combat().movement.floor(pos.atY(origin.getY()));
            }
            if (floor == null || !mob.level().getWorldBorder().isWithinBounds(floor)) continue;
            if (floor.equals(targetFloor)) continue;
            if (!work.path()) return;
            route = nav.createPath(floor, 0, reach);
            if (follow(route, floor, false)) return;
        }
    }

    private boolean loaded(Path path) {
        var chunks = mob.level().getChunkSource();
        for (int i = 0; i < path.getNodeCount(); i++) {
            var node = path.getNode(i);
            if (chunks.getChunkNow(node.x >> 4, node.z >> 4) == null) return false;
        }
        return true;
    }

    private boolean follow(Path route, BlockPos floor, boolean requireReach) {
        if (route == null || route.getNodeCount() <= 1 || requireReach && !route.canReach() || !loaded(route))
            return false;
        // Sprint on long indoor detours. Keep normal approach speed for nearby corners.
        boolean longClimb = requireReach && route.getNodeCount() > 40 && Math.abs(floor.getY() - mob.getY()) > 1;
        double speed = longClimb ? 1.32 : mob.role == TerroristEntity.Role.BOMBER ? 1.25 : 1.12;
        if (!mob.getNavigation().moveTo(route, speed)) return false;
        pursuitPath = mob.getNavigation().getPath();
        waypoint = floor;
        pathNode = route.getNextNodeIndex();
        return true;
    }

    private int loadedRange(BlockPos center) {
        var chunks = mob.level().getChunkSource();
        outer: for (int reach : new int[]{48, 40, 32, 24, 16, 10}) {
            int radius = reach + 9;
            for (int x = (center.getX()-radius)>>4; x <= (center.getX()+radius)>>4; x++)
                for (int z = (center.getZ()-radius)>>4; z <= (center.getZ()+radius)>>4; z++)
                    if (chunks.getChunkNow(x, z) == null) continue outer;
            return reach;
        }
        return 0;
    }
}
