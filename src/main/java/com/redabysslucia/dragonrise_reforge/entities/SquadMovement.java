package com.redabysslucia.dragonrise_reforge.entities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.level.ClipContext;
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
    private boolean hiding, high;
    private int nextPlan, nextMove, nextDodge, peekAt, returnAt;

    SquadMovement(PathfinderMob mob) { this.mob = mob; }

    BlockPos cover() { return cover; }

    void reset() {
        cover = destination = null;
        threat = null;
        nextPlan = nextMove = nextDodge = peekAt = returnAt = 0;
        mob.getNavigation().stop();
    }

    private List<? extends PathfinderMob> comrades() {
        return mob.level().getEntitiesOfClass(mob.getClass(), mob.getBoundingBox().inflate(14, 5, 14),
                e -> e != mob && e.isAlive());
    }

    void tick(Vec3 enemy, boolean flee, boolean closeRange, boolean obstructed) {
        int now = mob.tickCount;
        if (threat == null || hiding != flee || threat.distanceToSqr(enemy) > 64) {
            reset();
            hiding = flee;
            threat = enemy;
        }
        Vec3 dir = enemy.subtract(mob.position()).multiply(1, 0, 1).normalize();
        if (!flee && !closeRange) {
            // Use short waypoints. Never ask the pathfinder to search the entire sight radius.
            cover = null;
            if (now >= nextMove) {
                double side = (Math.floorMod(mob.getId(), 5) - 2) * 1.6;
                Vec3 advance = mob.position().add(dir.scale(12)).add(-dir.z * side, 0, dir.x * side);
                walk(BlockPos.containing(advance), 1.05);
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

        if (now >= nextPlan) {
            var friends = comrades();
            nextPlan = now + 38 + Math.floorMod(mob.getId(), 15);
            Slot slot = choose(enemy, friends);
            if (slot != null) {
                if (!slot.pos.equals(cover)) {
                    peekAt = now + 22 + Math.floorMod(mob.getId(), 18);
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

        if (!flee && high && now < returnAt) return;
        if (mob.distanceToSqr(Vec3.atBottomCenterOf(cover)) > 1.0) {
            if (!walk(cover, flee ? 1.25 : 1.1)) {
                cover = null;
                nextPlan = now + 8;
            }
            nextMove = now + 10;
        } else if (!flee && high && now >= peekAt) {
            // Only a free, exposed edge of this cover is a valid firing position.
            if (sidestep(dir, comrades(), true, enemy)) {
                returnAt = now + 54;
                nextPlan = returnAt + 14;
                peekAt = returnAt + 35;
            } else peekAt = now + 16;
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
        var candidates = new ArrayList<Slot>();
        BlockPos origin = mob.blockPosition();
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
            var path = mob.getNavigation().createPath(slot.pos, 0);
            if (path != null && path.canReach()) return slot;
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

    private BlockPos floor(BlockPos pos) {
        var level = mob.level();
        if (!level.hasChunkAt(pos)) return null;
        for (int y = 0; y <= 2; y++) {
            BlockPos p = y == 0 ? pos : y == 1 ? pos.above() : pos.below();
            var floor = p.below();
            if (!level.getBlockState(floor).isFaceSturdy(level, floor, Direction.UP)
                    || !level.getFluidState(p).isEmpty()) continue;
            if (level.getBlockState(p).getCollisionShape(level, p).isEmpty()
                    && level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty()) return p;
        }
        return null;
    }

    private boolean walk(BlockPos pos, double speed) {
        if (pos.equals(destination) && !mob.getNavigation().isDone()) return true;
        var path = mob.getNavigation().createPath(pos, 0);
        if (path == null || !path.canReach() || !mob.getNavigation().moveTo(path, speed)) return false;
        destination = pos;
        return true;
    }
}
