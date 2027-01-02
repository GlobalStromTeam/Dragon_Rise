package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.init.ModSounds;
import com.atsuishio.superbwarfare.tools.OBB;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import com.redabysslucia.dragonrise_reforge.powertrain.AdvancedDriving;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import org.joml.Vector3d;

import java.util.EnumSet;

/** Server-only. Never arm a second, independently ticking charge. */
final class IedChargeGoal extends Goal {
    private static final int RANGE = 64;
    private static final int FLOOR_RANGE = 32;
    private static final double CONTACT = 1.8;
    private final TerroristEntity mob;
    // The attack target is always a player. Navigation follows their hull or their own position.
    private Entity pursuit;
    private final RaidPursuit footRoute;
    private ServerPlayer upstairs;
    private int nextScan, nextPath, nextBeep, firstTick;
    private boolean spent;

    IedChargeGoal(TerroristEntity mob) {
        this.mob = mob;
        footRoute = new RaidPursuit(mob);
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    static boolean canPursue(LivingEntity target) {
        if (!(target instanceof Player)) return false;
        if (!target.isPassenger()) return !target.isFallFlying();
        return target.getVehicle() instanceof VehicleEntity car && AdvancedDriving.isDriver(car, target);
    }

    @Override public boolean canUse() {
        return !spent && mob.isAlive() && !mob.isPassenger();
    }

    @Override public boolean requiresUpdateEveryTick() { return true; }

    @Override public void start() {
        firstTick = nextBeep = nextScan = mob.tickCount;
    }

    @Override public void stop() {
        pursuit = null;
        upstairs = null;
        footRoute.resetRoute();
        mob.setTarget(null);
        mob.setSprinting(false);
        mob.getNavigation().stop();
    }

    private Entity targetFor(LivingEntity player) {
        if (player == null || player instanceof FakePlayer
                || !mob.combat().senses.hostile(player) || !mob.canAttack(player)) return null;
        Entity target = player.isPassenger() ? player.getVehicle() : player;
        return mob.distanceToSqr(target) <= RANGE * RANGE ? target : null;
    }

    private void acquire() {
        Player closest = null;
        var previous = upstairs;
        upstairs = null;
        double closestFloor = FLOOR_RANGE * FLOOR_RANGE;
        Entity best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Player player : mob.level().players()) {
            Entity candidate = targetFor(player);
            if (candidate == null) continue;
            boolean driver = candidate instanceof VehicleEntity;
            if (best instanceof VehicleEntity && !driver) continue;
            double distance = mob.distanceToSqr(candidate);
            if (driver == (best instanceof VehicleEntity) && distance >= bestDistance) continue;
            if (!CombatSenses.clear(mob, mob.getEyePosition(), CombatSenses.aimPoint(candidate))) {
                // A nearby upper floor is a movement hint only. Vehicles still require sight.
                if (pursuit == null && candidate instanceof ServerPlayer foot && distance < closestFloor
                        && (foot == previous || foot.getY() > mob.getY() + .4)) {
                    upstairs = foot;
                    closestFloor = distance;
                }
                continue;
            }
            best = candidate;
            closest = player;
            bestDistance = distance;
        }
        // When a stair turn exposes the same player, keep the remaining stair nodes.
        if (previous != null && previous != upstairs && previous != best) {
            mob.getNavigation().stop();
            footRoute.resetRoute();
        }
        if (best == null || best == pursuit) return;
        if (mob.getTarget() != closest) mob.setTarget(closest);
        if (mob.getTarget() != closest) return;
        upstairs = null;
        if (previous != best) footRoute.resetRoute();
        pursuit = best;
        mob.setSprinting(true);
        nextPath = mob.tickCount;
    }

    private boolean inReach(Vec3 chest) {
        if (!(pursuit instanceof VehicleEntity vehicle)) {
            // Finish the last half-step before contact with a player on the landing.
            if (pursuit.getY() > mob.getY() + .05 && mob.getFeetBlockState().is(BlockTags.STAIRS)) return false;
            Vec3 center = pursuit.getBoundingBox().getCenter();
            return chest.distanceToSqr(center) <= CONTACT * CONTACT && CombatSenses.clear(mob, chest, center);
        }
        // SBW's enclosing box may include empty space around a long or rotated hull.
        var boxes = vehicle.getOBBs();
        if (boxes.isEmpty()) return vehicle.getBoundingBox().distanceToSqr(chest) <= CONTACT * CONTACT
                && CombatSenses.clear(mob, chest, CombatSenses.aimPoint(vehicle));
        var origin = OBB.vec3ToVector3d(chest);
        var point = new Vector3d();
        for (var box : boxes) {
            // SBW 32456d7c passes (value, min, max) to JOML clamp(min, max, value).
            // Clamp in the part's local frame so both sides of a rotated hull agree.
            box.rotation().transformInverse(point.set(origin).sub(box.center));
            var half = box.extents();
            point.set(Mth.clamp(point.x, -half.x, half.x), Mth.clamp(point.y, -half.y, half.y),
                    Mth.clamp(point.z, -half.z, half.z));
            box.rotation().transform(point).add(box.center);
            if (point.distanceSquared(origin) <= CONTACT * CONTACT
                    && CombatSenses.clear(mob, chest, OBB.vector3dToVec3(point))) return true;
        }
        return false;
    }

    @Override public void tick() {
        if (!canUse()) return;
        if (BattleOrders.holding(mob) || BattleOrders.tagged(mob, "dr_passive")) {
            if (pursuit != null || upstairs != null) stop();
            return;
        }
        int now = mob.tickCount;
        if (pursuit != null && targetFor(mob.getTarget()) != pursuit) {
            // Re-evaluate immediately on mounting, changing seats, or dismounting.
            stop();
            nextScan = now;
        }
        // A newly occupied vehicle takes precedence even during a foot chase.
        if (!(pursuit instanceof VehicleEntity) && (now >= nextScan
                || pursuit != null && mob.distanceToSqr(pursuit) < 4)) {
            nextScan = now + 8;
            acquire();
        }

        boolean near = pursuit != null && mob.distanceToSqr(pursuit) < 10 * 10;
        // The SBW sample lasts 0.124 s. Short positional pulses require no client loop or stop packet.
        if (!mob.isSilent() && now >= nextBeep) {
            mob.level().playSound(null, mob.getX(), mob.getY(), mob.getZ(),
                    ModSounds.C4_BEEP.get(), SoundSource.HOSTILE, 2.5f, near ? 1.25f : 1f);
            nextBeep = now + (now == firstTick || near ? 4 : pursuit == null ? 24 : 10);
        }
        if (pursuit == null) {
            if (upstairs != null) {
                if (targetFor(upstairs) != upstairs) stop();
                else footRoute.walk(upstairs);
            }
            return;
        }
        mob.getLookControl().setLookAt(pursuit, 35, 30);
        var chest = mob.getBoundingBox().getCenter();
        if (near && now - firstTick >= 10 && inReach(chest)) {
            spent = true;
            stop();
            var charge = new IedEntity(ModEntities.IED.get(), mob.level());
            charge.setPos(chest);
            charge.setOwnerUUID(mob.getUUID());
            charge.detonate();
            if (mob.isAlive()) mob.kill();
            return;
        }
        if (pursuit instanceof ServerPlayer player) {
            footRoute.walk(player);
        } else if (now >= nextPath && CombatWork.of(mob.level()).path()) {
            nextPath = now + (near ? 4 : 8);
            mob.getNavigation().moveTo(pursuit.getX(), pursuit.getY(), pursuit.getZ(), 1.25);
        }
    }
}
