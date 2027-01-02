package com.redabysslucia.dragonrise_reforge.entities;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/** Temporarily override pursuit orders without replacing the saved order or summoning more allies. */
final class DisperseGoal extends Goal {
    private final TerroristEntity mob;
    private BlockPos destination;
    private Path path;
    private int nextCheck, nextPlan, progressAt, deadline;
    private boolean threatened, arrived;
    private double bestDistance;

    DisperseGoal(TerroristEntity mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    private boolean exposed() {
        if (!mob.avoidsAircraft() || mob.isPassenger() || mob.isInWaterOrBubble() || BattleOrders.tagged(mob, "dr_hold")
                || BattleOrders.tagged(mob, "dr_no_retreat") || BattleOrders.tagged(mob, "dr_passive")) return false;
        if (mob.tickCount >= nextCheck) {
            nextCheck = mob.tickCount + 10;
            threatened = AirThreat.nearby(mob);
        }
        return threatened;
    }

    boolean active() { return destination != null; }
    boolean holding() { return arrived && active(); }
    BlockPos destination() { return destination; }

    private void clear() {
        destination = null;
        path = null;
        arrived = false;
    }

    @Override public boolean canUse() {
        if (!exposed()) {
            clear();
            return false;
        }
        // Leave ground combat to the existing weapon goal once the soldier is separated.
        if (holding() && distance() < 9) return mob.getTarget() == null;
        clear();
        if (mob.tickCount < nextPlan || !CombatWork.of(mob.level()).disperse()) return false;
        nextPlan = mob.tickCount + 14 + Math.floorMod(mob.getId(), 9);
        var origin = mob.blockPosition();
        // PathNavigation creates a region of range + 8, including chunks outside the actual path.
        var chunks = mob.level().getChunkSource();
        for (int x = (origin.getX()-29)>>4; x <= (origin.getX()+29)>>4; x++)
            for (int z = (origin.getZ()-29)>>4; z <= (origin.getZ()+29)>>4; z++)
                if (chunks.getChunkNow(x, z) == null) return false;

        var allies = mob.level().getEntitiesOfClass(TerroristEntity.class, mob.getBoundingBox().inflate(22, 5, 22),
                other -> other != mob && other.isAlive() && !other.isPassenger());
        double phase = mob.getId() * 2.399963 + mob.getRandom().nextDouble();
        double best = 4 * 4;
        BlockPos choice = null;
        for (int i = 0; i < 14; i++) {
            double angle = phase + i * 2.399963;
            int radius = 8 + Math.floorMod(i * 5 + mob.getId(), 8);
            var pos = mob.combat().movement.floor(origin.offset((int)Math.round(radius * Math.cos(angle)),
                    0, (int)Math.round(radius * Math.sin(angle))));
            if (pos == null || !mob.level().getWorldBorder().isWithinBounds(pos)) continue;
            double nearest = 16 * 16;
            for (var ally : allies) {
                BlockPos reserved = ally.disperse == null ? null : ally.disperse.destination;
                nearest = Math.min(nearest, pos.distSqr(reserved == null ? ally.blockPosition() : reserved));
                if (nearest <= best) break;
            }
            if (nearest > best) {
                best = nearest;
                choice = pos;
            }
        }
        if (choice == null || !CombatWork.of(mob.level()).path()) return false;
        Path route = mob.getNavigation().createPath(choice, 0, 20);
        if (route == null || !route.canReach()) return false;
        destination = choice;
        path = route;
        return true;
    }

    void resetThreat() {
        // A soldier may already be firing from cover with a different navigation order.
        var navigation = mob.getNavigation();
        if (path != null && navigation.getPath() == path) navigation.stop();
        clear();
        nextCheck = nextPlan = 0;
        threatened = false;
    }

    private double distance() { return mob.distanceToSqr(Vec3.atBottomCenterOf(destination)); }

    @Override public void start() {
        mob.getNavigation().stop();
        if (holding()) return;
        progressAt = mob.tickCount;
        deadline = progressAt + 135;
        bestDistance = distance();
        mob.getNavigation().moveTo(path, 1.25);
    }

    @Override public boolean canContinueToUse() {
        if (!active() || !exposed()) return false;
        if (arrived) return mob.getTarget() == null && distance() < 9;
        return distance() < 2.25 || (!mob.getNavigation().isDone() && mob.tickCount < deadline
                && mob.tickCount - progressAt < 35);
    }

    @Override public boolean requiresUpdateEveryTick() { return true; }

    @Override public void tick() {
        if (!active()) return;
        double d = distance();
        if (d < 2.25) {
            arrived = true;
            mob.getNavigation().stop();
        } else if (d + 1 < bestDistance) {
            bestDistance = d;
            progressAt = mob.tickCount;
        }
        if (!arrived) mob.getLookControl().setLookAt(destination.getX()+.5, mob.getEyeY(), destination.getZ()+.5, 40, 35);
    }

    @Override public void stop() {
        if (!active()) return;
        mob.getNavigation().stop();
        if (arrived && exposed() && distance() < 9) return;
        if (!arrived) nextPlan = mob.tickCount + 25;
        clear();
    }
}
