package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.data.gun.FireMode;
import com.atsuishio.superbwarfare.data.gun.GunData;
import com.atsuishio.superbwarfare.data.gun.GunProp;
import com.atsuishio.superbwarfare.data.gun.GunType;
import com.atsuishio.superbwarfare.data.gun.ShootParameters;
import com.atsuishio.superbwarfare.data.mob_guns.MobGunData;
import com.atsuishio.superbwarfare.tools.ProjectileSpreadTool;
import com.atsuishio.superbwarfare.tools.RangeTool;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/** Handles positioning and the trigger together, while SBW owns gun state and projectile effects. */
class InfantryCombatGoal extends Goal {
    private static final int CLOSE_RANGE = 16;
    private static final int AIM_MEMORY = 4;
    // A two-block sidestep takes several ticks before the eye clears the corner.
    private static final int PEEK_LEAD = 7;
    final PathfinderMob mob;
    RandomSource spreadRandom;
    private final CombatantState state;
    private Entity lock;
    private int aimTicks, nextMelee;
    private double nextShot;
    private boolean coverReady;
    private String selection;
    private int lostSight;

    InfantryCombatGoal(PathfinderMob mob) {
        this.mob = mob;
        this.spreadRandom = mob.getRandom();
        this.state = ((ArmedNpc) mob).combat();
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override public boolean requiresUpdateEveryTick() { return true; }
    @Override public boolean canUse() {
        return !mob.isPassenger() && (mob.getTarget() != null || state.senses.pursued() != null || state.senses.danger() != null
                || state.senses.rally() != null);
    }

    @Override
    public void start() {
        mob.setAggressive(true);
        mob.getNavigation().stop();
    }

    @Override
    public void stop() {
        mob.setAggressive(false);
        mob.stopUsingItem();
        state.movement.reset();
        resetAim();
        lock = null;
    }

    private void pursue(ServerPlayer player) {
        if (state.movement.cover() != null) state.movement.reset();
        ((TerroristEntity) mob).pursuit.walk(player);
        mob.getLookControl().setLookAt(player, 35, 35);
    }

    private void resetAim() {
        aimTicks = 0;
        lostSight = 0;
        coverReady = false;
    }

    Entity weaponTarget(LivingEntity target) { return target.getRootVehicle(); }
    double blastRadius() { return 0; }

    // SBW resolves the selected mode against AvailableFireModes. Do not change the selector,
    // infer automatic fire from the weapon's name, or shorten a bolt/reload operation.
    private int closeAimLimit(Entity target, GunData gun, FireMode mode) {
        if (!(mob instanceof TerroristEntity npc) || npc.role != TerroristEntity.Role.RIFLEMAN
                || !(target instanceof Player) || mob.distanceToSqr(target) > CLOSE_RANGE * CLOSE_RANGE
                || mode != FireMode.AUTO && mode != FireMode.SEMI && mode != FireMode.BURST) return -1;
        GunType type = gun.get(GunProp.GUN_TYPE);
        if (type == GunType.SNIPER) return 12;
        if (type == GunType.RIFLE || type == GunType.MACHINE_GUN || type == GunType.SMG
                || type == GunType.HANDGUN || type == GunType.SHOTGUN) return 5;
        return -1;
    }

    @Override
    public void tick() {
        if (mob.isPassenger()) return;
        if (state.escort.evade()) {
            resetAim();
            return;
        }
        var danger = state.senses.danger();
        if (danger != null) {
            resetAim();
            if (!state.escort.follow(danger, true, true)) state.movement.tick(danger, true, true, false, false);
            return;
        }
        LivingEntity enemy = mob.getTarget();
        var player = state.senses.pursued();
        if (player != null && enemy == null) {
            resetAim();
            pursue(player);
            return;
        }
        if (enemy == null && state.senses.rally() != null) {
            resetAim();
            state.movement.reinforce(state.senses.rally());
            Vec3 point = state.senses.bearing();
            mob.getLookControl().setLookAt(point.x, point.y, point.z, 35, 35);
            return;
        }
        if (enemy == null || !enemy.isAlive() || !mob.canAttack(enemy)) {
            resetAim();
            return;
        }
        var loadout = MobGunData.from(mob);
        var gun = loadout == null ? null : loadout.gunData();
        Entity target = weaponTarget(enemy);
        if (target == null || gun == null || loadout.getSelection() == null
                || !(gun.hasEnoughAmmoToShoot(mob) || gun.countBackupAmmo(mob) > 0)) {
            resetAim();
            if (!enemy.isPassenger()) melee(enemy);
            return;
        }

        String key = loadout.getSelection().key;
        if (target != lock || !key.equals(selection)) {
            if (!key.equals(selection) && !(mob instanceof TerroristEntity)) nextShot = 0;
            lock = target;
            selection = key;
            resetAim();
        }
        if (mob instanceof TerroristEntity npc) nextShot = npc.weapons.readyAt;
        gun.tick(mob, true);
        if (gun.shouldStartReloading(mob)) gun.startReload();
        if (gun.shouldStartBolt()) gun.startBolt();

        Vec3 from = mob.getEyePosition();
        Vec3 point = CombatSenses.aimPoint(target);
        var mode = gun.selectedFireModeInfo().mode;
        int limit = closeAimLimit(target, gun, mode);
        int aim = limit < 0 ? loadout.getAimTime() : Math.min(loadout.getAimTime(), limit);
        boolean automatic = limit >= 0 && mode == FireMode.AUTO && gun.get(GunProp.BOLT_ACTION_TIME) <= 0
                && gun.get(GunProp.MAGAZINE) > 1 && !gun.reloading() && gun.hasEnoughAmmoToShoot(mob);
        // Request a fresh sight ray and a lane check BEFORE allowing a prepared shot.
        boolean quick = coverReady && (state.movement.peeking() || state.escort.peeking());
        boolean ready = (quick || aimTicks + 1 >= aim) && mob.tickCount >= nextShot;
        Vec3 exposed = state.senses.infantryAim(enemy, point, ready);
        boolean visible = exposed != null;
        if (visible) point = exposed;
        // Finish the last half-step even when the player comes into view at the landing.
        boolean climbing = player == enemy && Math.abs(player.getY() - mob.getY()) > .4;
        if (player == enemy && !visible && (climbing || !state.movement.takingCover())) {
            resetAim();
            pursue(player);
            return;
        }
        Vec3 seen = visible ? point : state.senses.lastSeen();
        if (seen == null) {
            resetAim();
            return;
        }
        boolean near = mob.distanceToSqr(target) <= Math.min(loadout.getShootDistance(), CombatSenses.FIRE * CombatSenses.FIRE);
        // Once blocked, wait for a confirmed clear lane. A skipped check must
        // neither renew the memory window nor count towards reacquisition.
        boolean checkLane = automatic || ready || lostSight > 0 || (mob.tickCount + mob.getId()) % 5 == 0;
        boolean blocked = near && visible && checkLane && FireLanes.blocked(mob, from, point, blastRadius());
        boolean differentLevel = climbing || Math.abs(target.getY() - mob.getY()) > 1.15;
        // Recheck the reserved tile even on approach. Waiting until we are within
        // two blocks makes us walk into the open after the pillar is destroyed.
        if (visible && state.movement.releaseExposedCover(point))
            coverReady = false;
        // A newly clear ray can be the first frame of a peek. Stopping navigation here
        // would cancel both the step out and the scheduled return after the first shot.
        boolean sustain = automatic && near && visible && !blocked
                && !differentLevel && !state.movement.takingCover() && !coverReady
                && !state.escort.withdrawing() && !state.escort.screened(seen);
        boolean following = !sustain && !differentLevel && state.escort.follow(seen, false, near);
        boolean separated = mob instanceof TerroristEntity npc && npc.disperse != null && npc.disperse.holding();
        if (climbing) pursue(player);
        else if (sustain) mob.getNavigation().stop();
        else if (!following && !separated) {
            // Start stepping out just before the gun is ready. Firing itself still
            // requires the full SBW cooldown, bolt and reload checks below.
            boolean canPeek = mob.tickCount + PEEK_LEAD >= nextShot && gun.reload.time() <= PEEK_LEAD
                    && gun.bolt.actionTimer.get() <= PEEK_LEAD;
            state.movement.tick(seen, false, near, blocked, canPeek);
        }
        boolean screened = following && checkLane && state.escort.screened(seen);
        // Only a real obstruction at our own cover prepares a shot. An ally or a distant
        // wall crossing the sight line in the open should not accelerate target acquisition.
        if (!near || !following && !state.movement.usingCover()) coverReady = false;
        else if (blastRadius() == 0 && (following ? screened : !visible)) coverReady = true;
        mob.getLookControl().setLookAt(seen.x, seen.y, seen.z, 35, 35);
        if (!near || screened || (blocked && blastRadius() > 0)) {
            lostSight = 0;
            aimTicks = 0;
            return;
        }
        if (!visible || blocked) {
            // A passing ally pauses aim just like a brief loss of sight. Neither
            // grants a prepared shot or allows the trigger while obstructed.
            if (++lostSight > AIM_MEMORY) aimTicks = 0;
            return;
        }
        lostSight = 0;
        if (quick && ready && (following ? state.escort.peeking() : state.movement.peeking()))
            aimTicks = aim;
        if (++aimTicks < aim || mob.tickCount < nextShot || !gun.canShoot(mob)) return;
        double rpm = gun.get(GunProp.RPM) * gun.get(GunProp.RPM_MULTIPLIER);
        if (!Double.isFinite(rpm) || rpm <= 0) return;
        double interval = 1200.0 / rpm;
        if (mode == FireMode.SEMI || mode == FireMode.BURST && gun.burstAmount.get() == 0)
            interval += loadout.getSemiFireInterval() / 50.0;
        if (fire(gun, loadout, target, from, point)) {
            if (mob instanceof TerroristEntity npc) {
                // Carry only fractional rounding, never accumulate shots while blocked or reloading.
                double start = nextShot > mob.tickCount - 1 ? nextShot : mob.tickCount;
                double due = start + Math.max(1, interval);
                // Fractional intervals (e.g. 2.4 ticks) can land one ULP above an integer.
                npc.weapons.readyAt = Math.abs(due - Math.rint(due)) < 1e-7 ? Math.rint(due) : due;
            } else nextShot = mob.tickCount + Math.max(1, Math.ceil(interval));
            coverReady = false;
            if (!sustain && blastRadius() == 0) {
                if (following) state.escort.afterShot();
                else state.movement.afterShot();
            }
        }
    }

    double spread(MobGunData loadout) {
        return loadout.getSpread() * (mob instanceof TerroristEntity npc ? npc.spreadMultiplier() : 1);
    }

    boolean fire(GunData gun, MobGunData loadout, Entity target, Vec3 from, Vec3 point) {
        Vec3 axis = point.subtract(from).normalize();
        double speed = gun.get(GunProp.VELOCITY);
        if (speed > 0) axis = RangeTool.calculateFiringSolution(from, point, Vec3.ZERO, speed,
                gun.get(GunProp.GRAVITY)).normalize();
        // Sample once, then test the actual dispersed ray, not just the intended centre line.
        Vec3 shot = ProjectileSpreadTool.generateDirections(spreadRandom, axis, spread(loadout), 1,
                gun.get(GunProp.SPREAD_PATTERN)).get(0);
        Vec3 end = from.add(shot.scale(from.distanceTo(point) + 2));
        if (FireLanes.blocked(mob, from, end, 0)) return false;
        if (mob instanceof TerroristEntity && target instanceof Player) {
            // Spread must not turn a valid head shot into a shot through the slab.
            var hit = target.getBoundingBox().clip(from, end);
            if (hit.isPresent() && (!CombatSenses.clear(mob, from, hit.get())
                    || state.senses.smokeBetween(from, hit.get()))) return false;
        }
        gun.shoot(new ShootParameters(mob, mob, (ServerLevel)mob.level(), from, shot, gun, 0,
                loadout.getZoom(), target.getUUID(), point));
        return true;
    }

    private void melee(LivingEntity enemy) {
        mob.lookAt(enemy, 30, 30);
        if (enemy == state.senses.pursued()) pursue(state.senses.pursued());
        else if (mob.tickCount % 12 == 0) mob.getNavigation().moveTo(enemy, 1.1);
        if (mob.tickCount >= nextMelee && mob.distanceToSqr(enemy) <= 2.25 && mob.hasLineOfSight(enemy)) {
            mob.swing(InteractionHand.MAIN_HAND);
            mob.doHurtTarget(enemy);
            nextMelee = mob.tickCount + 20;
        }
    }
}
