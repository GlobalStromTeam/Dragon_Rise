package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.data.gun.AmmoConsumer;
import com.atsuishio.superbwarfare.data.gun.GunProp;
import com.atsuishio.superbwarfare.data.vehicle.subdata.VehicleType;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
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
    private final PathfinderMob driver;
    private LivingEntity contact;
    private Vec3 lastSeen;
    private BlockPos cover;
    private int seenAt, burstStart, nextShot;
    private boolean firedAtCover;

    PatrolFireControl(PathfinderMob driver) {
        this.driver = driver;
    }

    boolean hasContact() { return contact != null; }

    Vec3 firingPoint(VehicleEntity car) {
        return contact != null && lastSeen != null && inRange(car, lastSeen, true) ? lastSeen : null;
    }

    void forget() {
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

        if (valid(target, car) && canAim(car, target, CombatSenses.aimPoint(target.getRootVehicle()))) {
            Entity root = target.getRootVehicle();
            Vec3 point = CombatSenses.aimPoint(root);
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
        if (senses.attackPoint() != null && !senses.locked(car, contact)) forget();
        int age = now - seenAt;
        if (!valid(contact, car) || age > MEMORY_TICKS || firedAtCover
                || !canAim(car, contact, lastSeen) || !inRange(car, lastSeen, true)
                || !canAim(car, contact, contact.getRootVehicle().position())) {
            forget();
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
            forget();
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
        if (visible == null || visible instanceof LivingEntity) {
            Vec3 aim = RangeTool.calculateFiringSolution(muzzle, point, Vec3.ZERO,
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
