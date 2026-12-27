package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.data.gun.AmmoConsumer;
import com.atsuishio.superbwarfare.data.gun.GunProp;
import com.atsuishio.superbwarfare.data.vehicle.subdata.VehicleType;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.physics.VehiclePhysics;
import com.atsuishio.superbwarfare.tools.RangeTool;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Objects;

/** Server-side patrol orders. SBW still turns the turret, reloads and spawns the actual rounds. */
final class PatrolFireControl {
    private static final int CANNON = 0, COAX = 1, AP = 0, HE = 1;
    private static final int SUPPRESSION_TICKS = 64, MEMORY_TICKS = 210;
    // The physics-controlled main barrel trails a steady traverse by about two ticks.
    private static final int MAIN_TRAVERSE_TICKS = 2;
    private final PathfinderMob driver;
    private final PlayerTrack playerTrack = new PlayerTrack();
    private final TankAirContact air = new TankAirContact(false);
    private LivingEntity contact;
    private Vec3 lastSeen;
    private BlockPos cover;
    private int seenAt, burstStart, nextShot;
    private boolean firedAtCover;

    PatrolFireControl(PathfinderMob driver) {
        this.driver = driver;
    }

    // Server players move via position packets and can have zero deltaMovement while running.
    // Each sight samples independently. Never extrapolate across a wall, teleport or target swap.
    static final class PlayerTrack {
        private int id, tick;
        private Vec3 previous;

        Vec3 velocity(Entity visible, int now) {
            if (!(visible instanceof Player player)) return Vec3.ZERO;
            Vec3 current = player.position();
            Vec3 motion = Vec3.ZERO;
            if (previous != null && tick == now - 1 && id == player.getId()) {
                Vec3 step = current.subtract(previous);
                if (step.lengthSqr() <= .6 * .6) motion = new Vec3(step.x, 0, step.z);
            }
            previous = current;
            tick = now;
            id = player.getId();
            return motion;
        }
    }

    boolean hasContact() { return lastSeen != null || air.active(); }

    Vec3 firingPoint(VehicleEntity car) {
        return lastSeen != null && inRange(car, lastSeen, true) ? lastSeen : null;
    }

    void forget() {
        air.reset();
        forgetGround();
    }

    private void forgetGround() {
        contact = null;
        lastSeen = null;
        cover = null;
        firedAtCover = false;
    }

    private boolean canAim(VehicleEntity car, LivingEntity enemy, Vec3 point) {
        return CombatSenses.inView(car, point) || ((ArmedNpc)driver).combat().senses.locked(car, enemy);
    }

    private boolean valid(LivingEntity target, VehicleEntity car) {
        return target != null && target.isAlive() && target.level() == car.level()
                && target.getRootVehicle() != car && driver.canAttack(target)
                && !(target instanceof Player p && (p.isCreative() || p.isSpectator()))
                && inRange(car, target.getRootVehicle().position(), false);
    }

    static boolean inRange(VehicleEntity car, Vec3 point, boolean fire) {
        int range = CombatSenses.tank(car)
                ? (fire ? CombatSenses.TANK_FIRE : CombatSenses.TANK_SIGHT)
                : (fire ? CombatSenses.FIRE : CombatSenses.SIGHT);
        return car.distanceToSqr(point) <= range * range;
    }

    /** Return only a visible contact to the movement AI. Never steer after an occluded player. */
    LivingEntity tick(VehicleEntity car) {
        int now = driver.tickCount;
        var target = driver.getTarget();
        if (car.isWreck() || !driver.isAlive()) {
            forget();
            track(car, null);
            return null;
        }

        var helicopter = air.acquire(driver, car);
        if (helicopter != null) {
            forgetGround();
            track(car, helicopter.getStringUUID());
            engage(car, COAX, CombatSenses.aimPoint(helicopter), helicopter, now % 24 < 15);
            return null;
        }

        Entity root = valid(target, car) ? target.getRootVehicle() : null;
        Vec3 point = root == null ? null : CombatSenses.aimPoint(root);
        if (point != null && canAim(car, target, point) && !TankSmoke.obscured(driver, car, point)) {
            BlockHitResult obstacle = trace(car, point);
            if (obstacle.getType() == HitResult.Type.MISS) {
                if (target != contact || now - seenAt > 1) burstStart = now;
                contact = target;
                lastSeen = point;
                seenAt = now;
                cover = null;
                firedAtCover = false;
                track(car, target.getStringUUID());
                if (!inRange(car, root.position(), true)) return target;
                boolean armor = root instanceof VehicleEntity enemy && !enemy.isWreck()
                        && !enemy.isAerialVehicle() && enemy.getVehicleType() != VehicleType.BOAT;
                if (armor && prepareCannon(car, AP)) {
                    engage(car, CANNON, point, root, true);
                } else {
                    engage(car, COAX, point, root, (now - burstStart) % 24 < 15);
                }
                return target;
            }
            // Capture only the first obstructed ray. A moving player behind the wall cannot move our aim.
            if (target == contact && now == seenAt + 1 && obstacle.getType() == HitResult.Type.BLOCK) {
                cover = obstacle.getBlockPos().immutable();
                lastSeen = obstacle.getLocation();
            }
        }

        track(car, null);
        var senses = ((ArmedNpc)driver).combat().senses;
        if (senses.attackPoint() != null && !senses.locked(car, contact)) forgetGround();
        int age = now - seenAt;
        // Smoke is not hard cover. Drop the entity and keep only the last observed coordinate.
        // Suppression uses the original burst clock, no lead, no UUID and no live target position.
        if (lastSeen != null && contact != null && TankSmoke.applies(driver, car)
                && (TankSmoke.obscured(driver, car, lastSeen)
                    || TankSmoke.obscured(driver, car, CombatSenses.aimPoint(contact.getRootVehicle())))) {
            contact = null;
            cover = null;
        }
        if (lastSeen != null && contact == null) {
            if (age <= SUPPRESSION_TICKS && inRange(car, lastSeen, true) && canAim(car, null, lastSeen))
                engage(car, COAX, lastSeen, null, age % 22 < 12);
            else forgetGround();
            return null;
        }
        if (!valid(contact, car) || age > MEMORY_TICKS || firedAtCover
                || !canAim(car, contact, lastSeen) || !inRange(car, lastSeen, true)
                || !canAim(car, contact, contact.getRootVehicle().position())) {
            forgetGround();
            car.setWeaponIndex(0, COAX);
            return null;
        }
        if (age == 1 && cover == null) {
            var obstacle = trace(car, lastSeen);
            if (obstacle.getType() == HitResult.Type.BLOCK) {
                cover = obstacle.getBlockPos().immutable();
                lastSeen = obstacle.getLocation();
            }
        }

        boolean hasCover = cover != null && !car.level().getBlockState(cover).getCollisionShape(car.level(), cover).isEmpty();
        boolean useHE = hasCover && car.distanceToSqr(lastSeen) >= 12 * 12 && prepareCannon(car, HE);
        if (useHE && car.getGunData(0, CANNON).ammo.get() > 0 && age >= 10) {
            firedAtCover = engage(car, CANNON, lastSeen, null, true);
        } else if (age <= SUPPRESSION_TICKS) {
            // Short bursts into the last known position while the HE round is being loaded.
            engage(car, COAX, lastSeen, null, age % 22 < 12);
        } else if (useHE) {
            engage(car, CANNON, lastSeen, null, false);
        } else {
            forgetGround();
            car.setWeaponIndex(0, COAX);
        }
        return null;
    }

    private BlockHitResult trace(VehicleEntity car, Vec3 end) {
        Vec3 origin = car.getShootPos("MachineGun", 1f);
        return car.level().clip(new ClipContext(origin, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, car));
    }

    private static void track(VehicleEntity car, String uuid) {
        if (!Objects.equals(car.aiTurretTarget("main"), uuid)) car.setAiTurretTarget("main", uuid);
    }

    private static boolean prepareCannon(VehicleEntity car, int type) {
        var gun = car.getGunData(0, CANNON);
        if (gun == null) return false;
        if (gun.selectedAmmoType.get() != type) {
            List<AmmoConsumer> choices = gun.get(GunProp.AMMO_CONSUMER);
            if (choices.size() <= type || choices.get(type).count(gun, car) <= 0) return false;
            car.modifyGunData(0, CANNON, data -> data.changeAmmoConsumer(type, car.getAmmoSupplier()));
        }
        if (gun.selectedAmmoType.get() != type) return false;
        if (gun.shouldStartReloading(car)) gun.startReload();
        return gun.ammo.get() > 0 || gun.reloading() || gun.hasBackupAmmo(car);
    }

    private boolean engage(VehicleEntity car, int slot, Vec3 point, Entity visible, boolean trigger) {
        if (!inRange(car, visible == null ? point : visible.position(), true) || !canAim(car, contact, point))
            return false;
        car.setWeaponIndex(0, slot);
        var gun = car.getGunData(0);
        String weapon = car.getGunName(0);
        if (gun == null || weapon == null) return false;
        if (gun.shouldStartReloading(car)) gun.startReload();

        Vec3 muzzle = car.getShootPos(weapon, 1f);
        Vec3 direction = point.subtract(muzzle).normalize();
        if (visible == null || visible instanceof LivingEntity || air.active()) {
            Vec3 velocity = air.active() ? visible.getDeltaMovement()
                    : car instanceof PatrolTankEntity ? playerTrack.velocity(visible, driver.tickCount) : Vec3.ZERO;
            Vec3 intercept = velocity.lengthSqr() > 0 && VehiclePhysics.INSTANCE.hasBody(car)
                    ? point.add(velocity.scale(MAIN_TRAVERSE_TICKS)) : point;
            Vec3 aim = RangeTool.calculateFiringSolution(muzzle, intercept, velocity,
                    car.getProjectileVelocity(weapon), car.getProjectileGravity(weapon)).normalize();
            car.turretAutoAimFromVector(aim, "main");
            direction = aim;
        } else {
            driver.lookAt(visible, 30, 30);
        }
        if (!trigger || driver.tickCount < nextShot || !gun.canShoot(car.getAmmoSupplier())) return false;
        Vec3 barrel = car.getShootVec(weapon, 1f).normalize();
        if (barrel.dot(direction) < (slot == CANNON ? 0.9995 : 0.9976)) return false;
        double blast = slot == CANNON ? 5 : 0;
        if (FireLanes.blocked(driver, muzzle, point, blast)
                || FireLanes.blocked(driver, muzzle, muzzle.add(barrel.scale(muzzle.distanceTo(point))), blast)) return false;
        // Named shots also work after Minecraft's target goal forgets a player behind cover.
        car.vehicleShoot(driver, weapon, visible == null ? null : visible.getUUID(), point);
        nextShot = driver.tickCount + (int) Math.ceil(1200.0 / Math.max(1, car.vehicleWeaponRpm(weapon)));
        return true;
    }
}
