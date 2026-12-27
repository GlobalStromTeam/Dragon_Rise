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
    private static final int[] SIDE_STEPS = {2, -2, 3, -3, 1, -1};
    private static final int[] OUTER_STEPS = {4, -4, 5, -5};
    private record Slot(BlockPos pos, boolean hidden, double score) {}
    private final PathfinderMob mob;
    private BlockPos cover, destination;
    private Vec3 threat;
    private Path planned, sidePath;
    private int earliestCover, nextDetour;
    private boolean deferred;
    private boolean hiding, high;
    private int nextPlan, nextMove, nextDodge, peekAt, returnAt;

    SquadMovement(PathfinderMob mob) { this.mob = mob; }

    BlockPos cover() { return cover; }

    // A high-cover manoeuvre includes the approach and the walk back from the exposed edge.
    boolean takingCover() { return cover != null && high && !hiding; }

    boolean peeking() { return takingCover() && mob.tickCount < returnAt; }

    boolean usingCover() {
        return takingCover()
                && (peeking() || mob.distanceToSqr(Vec3.atBottomCenterOf(cover)) <= 4);
    }

    // The shooter's eyes can clear the edge while the reserved tile is still safe.
    // Only abandon that tile if it too has lost its obstruction. Finish a live peek
    // on its existing timer so another round cannot start or delay a return.
    boolean releaseExposedCover(Vec3 enemy) {
        if (!takingCover() || peeking() || concealed(Vec3.atBottomCenterOf(cover), enemy)) return false;
        reset();
        return true;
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
        planned = sidePath = null;
        threat = null;
        nextPlan = nextMove = nextDodge = peekAt = returnAt = 0;
        mob.getNavigation().stop();
    }

    private List<? extends PathfinderMob> comrades() {
        return mob.level().getEntitiesOfClass(PathfinderMob.class, mob.getBoundingBox().inflate(14, 5, 14),
                e -> e instanceof ArmedNpc && e != mob && e.isAlive() && BattleOrders.allies(mob, e));
    }

    private boolean steppingAside() {
        return sidePath != null && sidePath == mob.getNavigation().getPath() && !sidePath.isDone()
                && (mob.tickCount < nextMove || peeking());
    }

    // A peek, a spacing step and a dodge can all clear the same obstruction.
    // At a corner both soldiers would otherwise pick the same open side.
    private boolean alreadyYielding(PathfinderMob ally) {
        return ((ArmedNpc) ally).combat().movement.steppingAside()
                && (FireLanes.crosses(mob, ally.position()) || FireLanes.crosses(ally, mob.position()));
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

    void tick(Vec3 enemy, boolean flee, boolean closeRange, boolean obstructed, boolean canPeek) {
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
                if (friends.stream().anyMatch(this::alreadyYielding)) {
                    nextDodge = now + 5;
                    // Do not postpone a scheduled return to cover.
                    if (!takingCover()) nextMove = Math.max(nextMove, nextDodge);
                } else {
                    nextDodge = now + 18;
                    // Prefer the open side, but still yield if no firing step exists.
                    if ((canPeek && sidestep(dir, friends, true, enemy))
                            || sidestep(dir, friends, false, enemy)) {
                        nextMove = now + 14;
                        return;
                    }
                }
            }
        }
        if (now < nextMove) return;

        // Try the reserved corner before replanning across the entire wall.
        // A teammate can occupy the original edge while we walk into cover.
        // The extra steps are for that case only, never for choosing a new slot.
        if (takingCover() && now >= peekAt && canPeek && !peeking()
                && (returnAt == 0 || cover.equals(mob.blockPosition()))
                && mob.distanceToSqr(Vec3.atBottomCenterOf(cover)) <= 1) {
            var friends = comrades();
            if (sidestep(dir, friends, true, enemy)
                    || !friends.isEmpty() && sidestep(dir, friends, true, enemy, OUTER_STEPS)) {
                // Keep a slow weapon's window open until the first successful shot.
                scheduleReturn(now + 54);
                return;
            }
            peekAt = now + 8;
        }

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
            boolean crowded = !flee && friends.stream().anyMatch(a -> a.distanceToSqr(mob) < 9
                    && !((ArmedNpc) a).combat().movement.steppingAside());
            // If a teammate has claimed the nearby corner, don't spend the
            // contact's entire lifetime crossing the wall to the opposite end.
            if (crowded && canPeek && !takingCover() && (slot == null || slot.hidden
                    && mob.distanceToSqr(Vec3.atBottomCenterOf(slot.pos)) > 16)
                    && sidestep(dir, friends, true, enemy)) {
                cover = null;
                nextMove = now + 14;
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
                if (crowded && sidestep(dir, friends, false, enemy)) {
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
            // Navigation can finish half a block short, still behind the corner.
            // Finish only the last fraction of the reserved step while sight is blocked.
            if (destination != null && mob.getNavigation().isDone() && mob.onGround()
                    && destination.equals(mob.blockPosition()) && now % 3 == 0) {
                Vec3 center = Vec3.atBottomCenterOf(destination);
                if (mob.distanceToSqr(center) > .01 && concealed(mob.position(), enemy)
                        && freeStep(destination, comrades(), true, enemy)) {
                    mob.getMoveControl().setWantedPosition(center.x, center.y, center.z, .65);
                }
            }
            planned = null;
            return;
        }
        // One block is close enough on approach, but on the way back that tolerance
        // can leave the soldier standing in the open tile next to a one-block pillar.
        boolean returning = takingCover() && returnAt > 0 && !cover.equals(mob.blockPosition());
        // Recheck the reserved tile when the burst ends. A destroyed wall or
        // a flanking target can leave the old return path completely exposed.
        if (returning && releaseExposedCover(enemy)) return;
        if (returning || mob.distanceToSqr(Vec3.atBottomCenterOf(cover)) > 1.0) {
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

    private boolean concealed(Vec3 feet, Vec3 enemy) {
        Vec3 eye = feet.add(0, mob.getEyeHeight(), 0);
        return !CombatSenses.clear(mob, eye, eye.lerp(enemy, Math.min(1, 6 / eye.distanceTo(enemy))));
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
            boolean hidden = concealed(feet, enemy);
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
            // A long wall can hide the soldier but leave every possible peek blocked.
            // Reserve these central positions for evasion, not for a firing manoeuvre.
            if (slot.hidden && !hiding && !hasFiringEdge(slot.pos, enemy, friends)) continue;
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

    private boolean hasFiringEdge(BlockPos slot, Vec3 enemy, List<? extends PathfinderMob> friends) {
        var center = Vec3.atBottomCenterOf(slot);
        var dir = enemy.subtract(center).multiply(1, 0, 1).normalize();
        for (int step : SIDE_STEPS) {
            var pos = floor(BlockPos.containing(center.add(-dir.z * step, 0, dir.x * step)));
            if (pos != null && freeStep(pos, friends, true, enemy)) return true;
        }
        return false;
    }

    // Do not reserve a bay if the only exposed step is already occupied or
    // would put this soldier in another rifleman's line of fire.
    private boolean freeStep(BlockPos pos, List<? extends PathfinderMob> friends, boolean peek, Vec3 enemy) {
        Vec3 feet = Vec3.atBottomCenterOf(pos);
        Vec3 eye = feet.add(0, mob.getEyeHeight(), 0);
        if (peek && !CombatSenses.clear(mob, eye, enemy)) return false;
        for (var ally : friends) {
            var plan = ((ArmedNpc) ally).combat().movement;
            if (ally.distanceToSqr(feet) < 2.25 || pos.equals(plan.cover) || pos.equals(plan.destination)
                    || FireLanes.crosses(ally, feet)) return false;
        }
        return !peek || !FireLanes.blocked(mob, eye, enemy, 0);
    }

    private boolean sidestep(Vec3 dir, List<? extends PathfinderMob> friends, boolean peek, Vec3 enemy) {
        return sidestep(dir, friends, peek, enemy, SIDE_STEPS);
    }

    private boolean sidestep(Vec3 dir, List<? extends PathfinderMob> friends, boolean peek, Vec3 enemy, int[] steps) {
        int sign = (mob.getId() & 1) == 0 ? 1 : -1;
        for (int step : steps) {
            var pos = floor(BlockPos.containing(mob.position().add(-dir.z*step*sign, 0, dir.x*step*sign)));
            if (pos != null && freeStep(pos, friends, peek, enemy) && walk(pos, 1.15)) {
                sidePath = mob.getNavigation().getPath();
                return true;
            }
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
