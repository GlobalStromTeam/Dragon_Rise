package com.redabysslucia.dragonrise_reforge.entities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Reservations live on the soldiers, so unloading or killing one frees its place immediately. */
final class SquadMovement {
    private record Slot(BlockPos pos, boolean hidden, double score) {}
    private final PathfinderMob mob;
    private BlockPos cover, destination;
    private Vec3 threat;
    private Path planned;
    private int earliestCover, nextDetour;
    private boolean deferred;
    private boolean hiding, high;
    private int nextPlan, nextMove, nextDodge, peekAt, returnAt;

    SquadMovement(PathfinderMob mob) { this.mob = mob; }

    BlockPos cover() { return cover; }

    boolean peeking() {
        return cover != null && high && !hiding && mob.tickCount < returnAt;
    }

    boolean usingCover() {
        return cover != null && high && !hiding
                && (peeking() || mob.distanceToSqr(Vec3.atBottomCenterOf(cover)) <= 4);
    }

    // Schedule once per exposure. Later rounds in the burst must not postpone the retreat.
    void afterShot() {
        if (peeking() && returnAt > mob.tickCount + 8) scheduleReturn(mob.tickCount + 8);
    }

    private void scheduleReturn(int tick) {
        returnAt = tick;
        nextPlan = returnAt + 14;
        peekAt = returnAt + 16 + Math.floorMod(mob.getId(), 8);
    }

    void reset() {
        cover = destination = null;
        planned = null;
        threat = null;
        nextPlan = nextMove = nextDodge = peekAt = returnAt = 0;
        mob.getNavigation().stop();
    }

    private List<? extends PathfinderMob> comrades() {
        return mob.level().getEntitiesOfClass(PathfinderMob.class, mob.getBoundingBox().inflate(14, 5, 14),
                e -> e instanceof ArmedNpc && e != mob && e.isAlive() && BattleOrders.allies(mob, e));
    }

    void reinforce(Vec3 rally) {
        if (threat != null) reset();
        Vec3 delta = rally.subtract(mob.position()).multiply(1, 0, 1);
        if (delta.lengthSqr() < 5 * 5) {
            mob.getNavigation().stop();
            destination = null;
            return;
        }
        if (mob.tickCount < nextMove) return;
        nextMove = mob.tickCount + 12;
        Vec3 dir = delta.normalize();
        // Offset the approach so the squad doesn't pile up on the casualty.
        double spread = (Math.floorMod(mob.getId(), 5) - 2) * 1.4;
        for (int step : new int[]{12, 8, 4}) {
            Vec3 center = mob.position().add(dir.scale(Math.min(step, delta.length() - 3)));
            for (double side : new double[]{spread, 0, 4, -4}) {
                var pos = floor(BlockPos.containing(center.add(-dir.z * side, 0, dir.x * side)));
                if (pos != null && walk(pos, 1.16)) return;
            }
        }
    }

    void tick(Vec3 enemy, boolean flee, boolean closeRange, boolean obstructed) {
        int now = mob.tickCount;
        planned = null;
        if (threat == null || hiding != flee || threat.distanceToSqr(enemy) > 64) {
            reset();
            hiding = flee;
            threat = enemy;
        }
        Vec3 dir = enemy.subtract(mob.position()).multiply(1, 0, 1).normalize();
        boolean higherOrLower = !flee && mob.getTarget() != null
                && Math.abs(mob.getTarget().getRootVehicle().getY() - mob.getY()) > 1.15;
        if (higherOrLower) {
            cover = null;
            nextPlan = 0;
            if (now >= nextMove) {
                var goal = floor(BlockPos.containing(mob.getTarget().getRootVehicle().position()));
                if (goal != null && walk(goal, 1.12)) nextMove = now + 14;
                else nextMove = now + 8;
            }
            return;
        }
        if (!flee && !closeRange) {
            // Use short waypoints. Never ask the pathfinder to search the entire sight radius.
            cover = null;
            if (now >= nextMove) {
                double side = (Math.floorMod(mob.getId(), 5) - 2) * 1.6;
                Vec3 advance = mob.position().add(dir.scale(12)).add(-dir.z * side, 0, dir.x * side);
                var pos = floor(BlockPos.containing(advance));
                walk(pos == null ? BlockPos.containing(advance) : pos, 1.05);
                nextMove = now + 16;
            }
            nextPlan = 0;
            return;
        }

        if (!flee && now >= nextDodge && (obstructed || now % 6 == mob.getId() % 6)) {
            var friends = comrades();
            if (obstructed || friends.stream().anyMatch(a -> FireLanes.crosses(a, mob.position()))) {
                nextDodge = now + 18;
                if (sidestep(dir, friends, false, enemy)) {
                    nextMove = now + 14;
                    return;
                }
            }
        }
        if (now < nextMove) return;

        if (now >= nextPlan && now >= earliestCover && CombatWork.of(mob.level()).coverPlan()) {
            var friends = comrades();
            nextPlan = now + 38 + Math.floorMod(mob.getId(), 15);
            // Changing targets may reset the movement order many times in a burst.
            // A new aim point should not restart the entire terrain search every tick.
            earliestCover = now + 9 + Math.floorMod(mob.getId(), 5);
            planned = null;
            deferred = false;
            Slot slot = choose(enemy, friends);
            if (deferred) {
                earliestCover = nextPlan = now + 1 + Math.floorMod(mob.getId(), 3);
                return;
            }
            if (slot != null) {
                if (!slot.pos.equals(cover)) {
                    peekAt = now + 9 + Math.floorMod(mob.getId(), 8);
                    returnAt = 0;
                }
                cover = slot.pos;
                high = slot.hidden;
            } else {
                cover = null;
                if (!flee && friends.stream().anyMatch(a -> a.distanceToSqr(mob) < 9)
                        && sidestep(dir, friends, false, enemy)) {
                    nextMove = now + 22;
                    return;
                }
            }
        }

        if (cover == null) {
            if (flee) {
                nextMove = now + (retreat(dir, enemy) ? 15 : 4);
            } else if (destination != null && mob.getNavigation().isDone()) {
                destination = null;
            }
            return;
        }

        if (!flee && high && now < returnAt) {
            planned = null;
            return;
        }
        if (mob.distanceToSqr(Vec3.atBottomCenterOf(cover)) > 1.0) {
            deferred = false;
            if (!walk(cover, flee ? 1.25 : 1.1)) {
                if (deferred) {
                    nextMove = now + 1 + Math.floorMod(mob.getId(), 3);
                    return;
                }
                cover = null;
                nextPlan = now + 8;
            }
            nextMove = now + 10;
        } else if (!flee && high && now >= peekAt) {
            // Only a free, exposed edge of this cover is a valid firing position.
            if (sidestep(dir, comrades(), true, enemy)) {
                // Keep the full window for a slow weapon, bolt or reload until a shot succeeds.
                scheduleReturn(now + 54);
            } else peekAt = now + 8;
        } else {
            mob.getNavigation().stop();
            destination = null;
        }
    }

    private boolean retreat(Vec3 dir, Vec3 enemy) {
        // A long straight escape may leave the floor or end in a wall. Try shorter, angled routes too.
        int side = (mob.getId() & 1) == 0 ? 1 : -1;
        for (int distance : new int[]{10, 6, 3}) {
            for (int turn : new int[]{0, 40, -40, 70, -70}) {
                Vec3 back = dir.yRot((float)Math.toRadians(turn * side)).scale(-distance);
                BlockPos pos = floor(BlockPos.containing(mob.position().add(back)));
                if (pos != null && Vec3.atBottomCenterOf(pos).distanceToSqr(enemy) > mob.distanceToSqr(enemy)
                        && walk(pos, 1.32)) return true;
            }
        }
        Vec3 away = LandRandomPos.getPosAway(mob, 13, 4, enemy);
        return away != null && away.distanceToSqr(enemy) > mob.distanceToSqr(enemy)
                && walk(BlockPos.containing(away), 1.32);
    }

    private Slot choose(Vec3 enemy, List<? extends PathfinderMob> friends) {
        BlockPos origin = mob.blockPosition();
        if (enemy.y >= origin.getY() + .72 && CombatWork.of(mob.level()).openGround(mob.level(), origin))
            return null;
        var candidates = new ArrayList<Slot>();
        for (int x = -6; x <= 6; x++) for (int z = -6; z <= 6; z++) {
            if (x*x + z*z > 40) continue;
            var pos = floor(origin.offset(x, 0, z));
            if (pos == null) continue;
            Vec3 feet = Vec3.atBottomCenterOf(pos);
            if (hiding && feet.distanceToSqr(enemy) + 4 < mob.distanceToSqr(enemy)) continue;
            Vec3 low = feet.add(0, .72, 0);
            Vec3 ray = enemy.subtract(low);
            if (ray.lengthSqr() < 4) continue;
            // A short ray also finds the second and third rank behind the same obstacle.
            Vec3 end = low.add(ray.normalize().scale(Math.min(5.8, ray.length() - .4)));
            var hit = mob.level().clip(new ClipContext(low, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mob));
            if (hit.getType() != HitResult.Type.BLOCK) continue;
            double depth = low.distanceTo(hit.getLocation());
            Vec3 eye = feet.add(0, mob.getEyeHeight(), 0);
            boolean hidden = !CombatSenses.clear(mob, eye, eye.lerp(enemy, Math.min(1, 6 / eye.distanceTo(enemy))));
            if (hiding && !hidden) continue;
            double score = 1.7 * depth + .42 * feet.distanceTo(mob.position()) + (hidden && !hiding ? 2 : 0);
            if (pos.equals(cover)) score -= 2;
            boolean taken = false;
            for (var ally : friends) {
                var plan = ((ArmedNpc) ally).combat().movement;
                var place = plan.cover == null ? ally.position() : Vec3.atBottomCenterOf(plan.cover);
                double spacing = feet.distanceToSqr(place);
                if (spacing < 1.8 || feet.distanceToSqr(ally.position()) < 1.2
                        || plan.destination != null && pos.equals(plan.destination)) {
                    taken = true;
                    break;
                }
                // Prefer separate firing bays. When those fill up, queue deeper along this ray.
                if (spacing < 10) score += (10 - spacing) * .48;
                if (!hiding && FireLanes.crosses(ally, feet)) score += 6;
            }
            if (!taken) candidates.add(new Slot(pos, hidden, score));
        }
        candidates.sort(Comparator.comparingDouble(Slot::score));
        for (int i = 0; i < Math.min(5, candidates.size()); i++) {
            Slot slot = candidates.get(i);
            if (mob.distanceToSqr(Vec3.atBottomCenterOf(slot.pos)) <= 1) return slot;
            Path path = pathTo(slot.pos);
            if (deferred) break;
            if (path != null && path.canReach()) {
                planned = path;
                return slot;
            }
        }
        return null;
    }

    private boolean sidestep(Vec3 dir, List<? extends PathfinderMob> friends, boolean peek, Vec3 enemy) {
        int sign = (mob.getId() & 1) == 0 ? 1 : -1;
        for (int step : new int[]{2, -2, 3, -3, 1, -1}) {
            var pos = floor(BlockPos.containing(mob.position().add(-dir.z*step*sign, 0, dir.x*step*sign)));
            if (pos == null) continue;
            Vec3 feet = Vec3.atBottomCenterOf(pos);
            if (friends.stream().anyMatch(a -> a.distanceToSqr(feet) < 2.25 || FireLanes.crosses(a, feet)
                    || pos.equals(((ArmedNpc)a).combat().movement.cover)
                    || pos.equals(((ArmedNpc)a).combat().movement.destination))) continue;
            var eye = feet.add(0, mob.getEyeHeight(), 0);
            if (peek && (!CombatSenses.clear(mob, eye, enemy) || FireLanes.blocked(mob, eye, enemy, 0))) continue;
            if (walk(pos, 1.15)) return true;
        }
        return false;
    }

    BlockPos floor(BlockPos pos) {
        var level = mob.level();
        var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null) return null;
        for (int y = 0; y <= 2; y++) {
            BlockPos p = y == 0 ? pos : y == 1 ? pos.above() : pos.below();
            var floor = p.below();
            var support = chunk.getBlockState(floor);
            var here = chunk.getBlockState(p);
            boolean standable = support.isFaceSturdy(level, floor, Direction.UP)
                    || support.is(BlockTags.STAIRS) || support.is(BlockTags.SLABS);
            if (!standable || !chunk.getFluidState(p).isEmpty()) continue;
            boolean headroom = chunk.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty();
            if (here.getCollisionShape(level, p).isEmpty() && headroom) return p;
            if ((here.is(BlockTags.STAIRS) || here.is(BlockTags.SLABS)) && headroom) return p;
        }
        return null;
    }

    // Sight is 120 blocks, but formation changes and cover moves usually travel
    // only 2-12. Keep the navigation region local and occasionally retry a wide
    // detour for walls. Emergency exits do not queue behind ordinary requests.
    Path localPath(BlockPos pos, boolean emergency) {
        var navigation = mob.getNavigation();
        int distance = (int)Math.ceil(Math.sqrt(mob.blockPosition().distSqr(pos)));
        int reach = Math.max(20, distance + 12);
        Path path = navigation.createPath(pos, 0, reach);
        if (path != null && path.canReach()) return path;
        if (!emergency) {
            if (mob.tickCount < nextDetour || !CombatWork.of(mob.level()).path()) return path;
            nextDetour = mob.tickCount + 24 + Math.floorMod(mob.getId(), 7);
        }
        // Ground navigation also adjusts raw targets above/below a walkable floor.
        return navigation.createPath(pos, 0);
    }

    private Path pathTo(BlockPos pos) {
        deferred = !CombatWork.of(mob.level()).path();
        return deferred ? null : localPath(pos, false);
    }

    private boolean walk(BlockPos pos, double speed) {
        Path current = mob.getNavigation().getPath();
        if (current != null && !current.isDone() && current.canReach() && pos.equals(current.getTarget())) {
            destination = pos;
            return true;
        }
        Path path = planned != null && planned.getTarget().equals(pos) ? planned : pathTo(pos);
        planned = null;
        if (path == null || !path.canReach() || !mob.getNavigation().moveTo(path, speed)) return false;
        destination = pos;
        return true;
    }
}
