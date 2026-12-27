package com.redabysslucia.dragonrise_reforge.entities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Keep the last known danger in mind long enough to get through a doorway and wait inside. */
final class CivilianEscapeGoal extends Goal {
    private static final int SIGHT = 24, MEMORY = 160;
    private static final int[] ANGLES = {0, 30, -30, 60, -60, 90, -90};
    private static final int[] STEPS = {10, 5, 3};
    private static final int[] HEIGHTS = {0, 1, -1};
    private final CivilianEntity mob;
    private final GroundPathNavigation navigation;
    private final List<Vec3> threats = new ArrayList<>(4);
    private int nextScan, nextCall, nextPlan, panicUntil, deadline;
    private BlockPos shelter;
    private int closingUntil;

    CivilianEscapeGoal(CivilianEntity mob) {
        this.mob = mob;
        navigation = (GroundPathNavigation) mob.getNavigation();
        navigation.setCanOpenDoors(true);
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    // Hurt, nearby casualties and passing rounds also cause flight without a visible shooter.
    // A new round must not restart an escape route or require a successful voice roll.
    void alarm(Vec3 danger) {
        if (danger == null) danger = mob.position();
        Vec3 offset = danger.subtract(mob.position());
        if (offset.lengthSqr() > 16 * 16) danger = mob.position().add(offset.normalize().scale(16));
        if (mob.tickCount >= panicUntil || threats.isEmpty()
                || mob.distanceToSqr(danger) < mob.distanceToSqr(threats.get(0))) {
            threats.clear();
            threats.add(danger);
        }
        panicUntil = mob.tickCount + MEMORY;
    }

    @Override public boolean canUse() {
        if (mob.isPassenger()) return false;
        if (mob.tickCount >= nextScan) {
            nextScan = mob.tickCount + 10 + Math.floorMod(mob.getId(), 4);
            var nearby = mob.level().getEntitiesOfClass(TerroristEntity.class,
                    mob.getBoundingBox().inflate(SIGHT, 8, SIGHT),
                    t -> t.isAlive() && mob.distanceToSqr(t) <= SIGHT * SIGHT && BattleOrders.opponent(t, mob, true));
            nearby.sort(Comparator.comparingDouble(t -> mob.distanceToSqr(t)));
            int seen = 0;
            for (var enemy : nearby) {
                if (!CombatSenses.clear(mob, mob.getEyePosition(), enemy.getEyePosition())) continue;
                if (seen == 0) threats.clear();
                threats.add(enemy.position());
                panicUntil = mob.tickCount + MEMORY;
                if (++seen == 4) break;
            }
        }
        return mob.tickCount < panicUntil;
    }

    @Override public void start() {
        navigation.stop();
        nextPlan = nextCall = 0;
    }

    @Override public void stop() {
        navigation.stop();
        shelter = null;
    }

    @Override public boolean requiresUpdateEveryTick() { return true; }

    private Player helper() {
        return mob.level().getNearestPlayer(mob.getX(), mob.getY(), mob.getZ(), 16,
                p -> p.isAlive() && !p.isSpectator() && p != mob.getLastHurtByMob());
    }

    @Override public void tick() {
        int now = mob.tickCount;
        if (now >= nextCall) {
            nextCall = now + 16;
            var player = helper();
            if (player != null) {
                mob.getLookControl().setLookAt(player, 45, 35);
                mob.askForHelp(player);
            }
        }
        if (now < nextPlan || !mob.onGround() && !mob.isInWater()) return;
        nextPlan = now + 10;
        if (!navigation.isDone()) {
            if (now < deadline && safe(navigation.getPath())) return;
            navigation.stop();
        }
        if (shelter != null && mob.distanceToSqr(Vec3.atBottomCenterOf(shelter)) < 2.25) {
            // OpenDoorGoal closes the door after passage. Don't bolt back outside
            // while the enemy is still visible through the temporarily open door.
            if (closingUntil == 0) closingUntil = now + 24;
            if (now < closingUntil || hidden(mob.position())) return;
        }
        shelter = null;
        Vec3 danger = threats.get(0);
        if (mob.distanceToSqr(danger) > SIGHT * SIGHT || hidden(mob.position())) return;
        var work = CombatWork.of(mob.level());
        if (!work.coverPlan()) {
            nextPlan = now + 1 + Math.floorMod(mob.getId(), 4);
            return;
        }
        var origin = mob.blockPosition();
        // Multi-target navigation visits a region of FOLLOW_RANGE + 8, even for short paths.
        var chunks = mob.level().getChunkSource();
        int range = (int) mob.getAttributeValue(Attributes.FOLLOW_RANGE) + 8;
        for (int x = (origin.getX()-range)>>4; x <= (origin.getX()+range)>>4; x++)
            for (int z = (origin.getZ()-range)>>4; z <= (origin.getZ()+range)>>4; z++)
                if (chunks.getChunkNow(x, z) == null) return;

        if (!work.openGround(mob.level(), origin) && walk(shelters(origin), true)) return;
        var player = helper();
        if (player != null && player.distanceToSqr(mob) > 9 && player.distanceToSqr(danger) > mob.distanceToSqr(danger) + 9) {
            var towards = player.position().subtract(mob.position()).normalize();
            var stand = floor(BlockPos.containing(player.position().subtract(towards.scale(1.5))));
            if (stand != null && farther(stand) && walk(Set.of(stand), false)) return;
        }
        var away = mob.position().subtract(danger).multiply(1, 0, 1).normalize();
        if (away.lengthSqr() < .01) away = new Vec3(1, 0, 0).yRot(mob.getId() * 2.4f);
        for (int step : STEPS) {
            var exits = new HashSet<BlockPos>();
            for (int angle : ANGLES) {
                // Keep the long run away from the threat. Try sideways escapes in tight quarters.
                if (step == 10 && Math.abs(angle) > 60) continue;
                Vec3 offset = away.yRot((float) Math.toRadians(angle)).scale(step);
                var stand = floor(BlockPos.containing(mob.position().add(offset)));
                if (stand != null && farther(stand)) exits.add(stand);
            }
            if (walk(exits, false)) return;
        }
    }

    private boolean hidden(Vec3 feet) {
        var eye = feet.add(0, mob.getEyeHeight(), 0);
        for (var threat : threats)
            if (CombatSenses.clear(mob, eye, threat.add(0, 1.5, 0))) return false;
        return true;
    }

    private boolean farther(BlockPos pos) {
        Vec3 feet = Vec3.atBottomCenterOf(pos);
        return feet.distanceToSqr(threats.get(0)) > mob.distanceToSqr(threats.get(0)) + 4;
    }

    private BlockPos floor(BlockPos pos) {
        var level = mob.level();
        if (!level.getWorldBorder().isWithinBounds(pos)) return null;
        for (int dy : HEIGHTS) {
            var feet = pos.offset(0, dy, 0);
            var base = feet.below();
            if (!level.getBlockState(base).isFaceSturdy(level, base, Direction.UP)) continue;
            var head = feet.above();
            if (level.getFluidState(feet).isEmpty() && level.getFluidState(head).isEmpty()
                    && level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                    && level.getBlockState(head).getCollisionShape(level, head).isEmpty()) return feet;
        }
        return null;
    }

    // Sample indoor spaces directly, so a house needn't be a village POI. Asking
    // for several destinations at once lets a reachable room beat a sealed room.
    private Set<BlockPos> shelters(BlockPos origin) {
        var candidates = new ArrayList<BlockPos>();
        for (int x = -12; x <= 12; x += 2) for (int z = -12; z <= 12; z += 2) {
            if (x*x + z*z > 144 || x*x + z*z < 4) continue;
            var pos = floor(origin.offset(x, 0, z));
            if (pos == null || !farther(pos)) continue;
            for (int dy = 2; dy <= 6; dy++) {
                var roof = pos.above(dy);
                var state = mob.level().getBlockState(roof);
                if (state.is(BlockTags.LEAVES) || !state.isFaceSturdy(mob.level(), roof, Direction.DOWN)) continue;
                if (hidden(Vec3.atBottomCenterOf(pos))) candidates.add(pos);
                break;
            }
        }
        candidates.sort(Comparator.comparingDouble(origin::distSqr));
        return new HashSet<>(candidates.subList(0, Math.min(12, candidates.size())));
    }

    private boolean safe(Path route) {
        if (route == null || !route.canReach()) return false;
        Vec3 enemyPos = threats.get(0);
        if (Vec3.atBottomCenterOf(route.getTarget()).distanceTo(enemyPos) + 1 < mob.position().distanceTo(enemyPos))
            return false;
        for (int i = route.getNextNodeIndex(); i < route.getNodeCount(); i++) {
            var pos = route.getNodePos(i);
            if (!mob.level().getWorldBorder().isWithinBounds(pos)) return false;
            switch (route.getNode(i).type) {
                case DAMAGE_FIRE, DANGER_FIRE, DAMAGE_OTHER, LAVA, POWDER_SNOW, WATER -> { return false; }
            }
            Vec3 step = Vec3.atBottomCenterOf(pos);
            for (Vec3 enemy : threats) {
                if (step.distanceToSqr(enemy) < Math.min(25, mob.distanceToSqr(enemy) * .65)) return false;
            }
        }
        return true;
    }

    private boolean walk(Set<BlockPos> exits, boolean indoors) {
        if (exits.isEmpty() || !CombatWork.of(mob.level()).path()) return false;
        Path route = navigation.createPath(exits, 0);
        if (!safe(route) || !navigation.moveTo(route, 1.34)) return false;
        deadline = mob.tickCount + 110;
        shelter = indoors ? route.getTarget() : null;
        closingUntil = 0;
        return true;
    }
}
