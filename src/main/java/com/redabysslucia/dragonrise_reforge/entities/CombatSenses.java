package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.data.mob_guns.MobGunData;
import com.atsuishio.superbwarfare.data.vehicle.subdata.VehicleType;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/** One server-side observer per combatant. Targets are acquired only from loaded terrain. */
final class CombatSenses extends Goal {
    static final int SIGHT = 120, FIRE = 80, TANK_SIGHT = 280, TANK_FIRE = 180;
    private static final double HULL_COS = Math.cos(Math.toRadians(60));
    private static final double TURRET_COS = Math.cos(Math.toRadians(50));
    private final PathfinderMob mob;
    private int nextScan, seenAt, dangerUntil;
    private LivingEntity contact;
    private Vec3 lastSeen, danger;
    private Entity mount;
    private PatrolTankEntity alertedTank;
    private LivingEntity attacker;
    private int alertUntil;
    private Vec3 attackPoint;

    CombatSenses(PathfinderMob mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.TARGET));
    }

    @Override public boolean canUse() { return true; }
    @Override public boolean requiresUpdateEveryTick() { return true; }

    static boolean tank(Entity vehicle) {
        return vehicle instanceof VehicleEntity v && v.getVehicleType() == VehicleType.TANK;
    }

    static Vec3 aimPoint(Entity target) {
        // Below the head, scaled to the target's current pose (including crouching).
        return target instanceof LivingEntity ? target.position().add(0, target.getBbHeight() * 0.69, 0)
                : target.getBoundingBox().getCenter();
    }

    static boolean inView(VehicleEntity car, Vec3 point) {
        if (!tank(car)) return true;
        var hull = car.getForwardDirection();
        Vec3 offset = point.subtract(car.position());
        if (forward(offset, hull.x, hull.z, HULL_COS)) return true;
        // Use the server's turret azimuth, independent of barrel depression or the selected weapon.
        double yaw = Math.toRadians(car.getTurretYaw(0) - car.getYRot());
        return forward(offset, Math.sin(yaw), Math.cos(yaw), TURRET_COS);
    }

    static boolean stationView(VehicleEntity car, Vec3 point) {
        // The station is a child of the main turret. Both yaw angles are local.
        double yaw = Math.toRadians(car.getTurretYaw(0) + car.getTurretYaw(1) - car.getYRot());
        return forward(point.subtract(car.position()), Math.sin(yaw), Math.cos(yaw), TURRET_COS);
    }

    private boolean facing(VehicleEntity car, Vec3 point) {
        return PatrolTankEntity.gunner(mob, car) ? stationView(car, point) : inView(car, point);
    }

    private static boolean forward(Vec3 d, double x, double z, double cos) {
        double length = Math.sqrt(d.horizontalDistanceSqr() * (x*x + z*z));
        return length > 1e-6 && d.x*x + d.z*z >= length*cos;
    }

    static boolean clear(Entity observer, Vec3 from, Vec3 to) {
        // Vanilla LivingEntity.hasLineOfSight stops at 128. Never load chunks to see beyond it.
        if (from.distanceToSqr(to) > 16 * 16) {
            int steps = (int) Math.ceil(from.distanceTo(to) / 8);
            for (int i = 1; i <= steps; i++)
                if (!observer.level().hasChunkAt(BlockPos.containing(from.lerp(to, (double)i / steps)))) return false;
        }
        return observer.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, observer)).getType() == HitResult.Type.MISS;
    }

    private boolean hostile(LivingEntity other) {
        boolean opponent = mob instanceof PeacekeeperEntity ? other instanceof TerroristEntity
                : other instanceof PeacekeeperEntity || (other instanceof Player p && !p.isCreative());
        return opponent && other.isAlive() && !other.isSpectator() && other.level() == mob.level()
                && other.getRootVehicle() != mob.getRootVehicle() && !mob.isAlliedTo(other);
    }

    void alert(PatrolTankEntity car, LivingEntity enemy) {
        if (!hostile(enemy) || !mob.canAttack(enemy) || !PatrolFireControl.inRange(car, enemy.getRootVehicle().position(), false))
            return;
        alertedTank = car;
        attacker = enemy;
        alertUntil = mob.tickCount + 200;
        attackPoint = aimPoint(enemy.getRootVehicle());
        updateAlert(car);
    }

    void clearAlert() {
        attacker = null;
        alertedTank = null;
        attackPoint = null;
    }

    Vec3 attackPoint() { return attackPoint; }

    boolean locked(VehicleEntity car, LivingEntity target) {
        return attacker != null && target == attacker && alertedTank == car && mob.tickCount < alertUntil;
    }

    // A hit supplies a bearing even in the rear blind sector. Only a clear ray updates it.
    private boolean updateAlert(VehicleEntity car) {
        if (attacker == null) return false;
        if (!locked(car, attacker) || car.isWreck() || !hostile(attacker) || !mob.canAttack(attacker)
                || !PatrolFireControl.inRange(car, attacker.getRootVehicle().position(), false)
                || attacker.getRootVehicle() instanceof VehicleEntity vehicle && vehicle.isWreck()) {
            clearAlert();
            nextScan = 0;
            return false;
        }
        Vec3 point = aimPoint(attacker.getRootVehicle());
        String weapon = PatrolTankEntity.gunner(mob, car) ? TankGunnerGoal.WEAPON : "MachineGun";
        boolean clear = clear(car, car.getShootPos(weapon, 1f), point);
        contact = clear ? attacker : null;
        lastSeen = clear ? point : null;
        if (clear) {
            attackPoint = point;
            seenAt = mob.tickCount;
        }
        if (mob.getTarget() != contact) mob.setTarget(contact);
        return true;
    }

    private boolean canFightTank(VehicleEntity car) {
        if (car != null) return true;
        if (!(mob instanceof TerroristEntity npc) || npc.role != TerroristEntity.Role.ANTI_TANK) return false;
        var data = MobGunData.from(npc);
        var gun = data == null ? null : data.gunData();
        return gun != null && (gun.hasEnoughAmmoToShoot(mob) || gun.countBackupAmmo(mob) > 0);
    }

    private boolean visible(VehicleEntity car, Vec3 point) {
        if (car == null) return clear(mob, mob.getEyePosition(), point);
        String weapon = PatrolTankEntity.gunner(mob, car) ? TankGunnerGoal.WEAPON : "MachineGun";
        return facing(car, point) && clear(car, car.getShootPos(weapon, 1f), point);
    }

    Vec3 danger() { return mob.tickCount < dangerUntil ? danger : null; }
    Vec3 lastSeen() { return lastSeen; }
    boolean recent(LivingEntity enemy) { return contact == enemy && mob.tickCount - seenAt <= 1; }
    boolean seenThisTick(LivingEntity enemy) { return contact == enemy && seenAt == mob.tickCount; }

    boolean hasFiringLane() {
        if (contact == null || lastSeen == null || mob.tickCount - seenAt > 1) return false;
        int range = tank(mount) ? TANK_FIRE : FIRE;
        return mob.distanceToSqr(lastSeen) <= range * range;
    }

    @Override
    public void tick() {
        int now = mob.tickCount;
        VehicleEntity car = mob.getVehicle() instanceof VehicleEntity v
                && (ArmoredCarGoal.isDriving(mob, v) || PatrolTankEntity.gunner(mob, v)) ? v : null;
        if (mount != mob.getVehicle()) {
            mount = mob.getVehicle();
            contact = null;
            dangerUntil = nextScan = 0;
        }
        if (updateAlert(car)) return;
        int radius = tank(car) ? TANK_SIGHT : SIGHT;
        Entity origin = car != null ? car : mob;
        var current = mob.getTarget();
        if (current != null) {
            Entity root = current.getRootVehicle();
            Vec3 point = aimPoint(root);
            if (!hostile(current) || !mob.canAttack(current) || origin.distanceToSqr(root) > radius * radius
                    || (car != null && !facing(car, point))) {
                current = null;
            } else if (visible(car, point)) {
                lastSeen = point;
                seenAt = now;
                if (tank(root) && !canFightTank(car)) {
                    danger = point;
                    dangerUntil = now + 90;
                    current = null;
                }
            } else if (car != null || current != contact || now - seenAt > 80) {
                current = null;
            }
        }

        if (now >= nextScan) {
            nextScan = now + 10 + Math.floorMod(mob.getId(), 5);
            boolean counterArmor = canFightTank(car);
            double closestTank = Double.MAX_VALUE;
            double best = current == null || seenAt != now ? Double.MAX_VALUE : rank(current, origin) * 0.75;
            var area = origin.getBoundingBox().inflate(radius);
            for (var other : mob.level().getEntitiesOfClass(LivingEntity.class, area, this::hostile)) {
                Entity root = other.getRootVehicle();
                double distance = origin.distanceToSqr(root);
                if (distance > radius * radius || root instanceof VehicleEntity vehicle && vehicle.isWreck()) continue;
                Vec3 point = aimPoint(root);
                if (tank(root) && (!counterArmor || car == null && distance < 12 * 12)) {
                    if (distance < closestTank && visible(car, point)) {
                        closestTank = distance;
                        danger = point;
                        dangerUntil = now + 90;
                    }
                    continue;
                }
                double score = rank(other, origin);
                if (score >= best || !mob.canAttack(other) || !visible(car, point)) continue;
                current = other;
                best = score;
                lastSeen = point;
                seenAt = now;
            }
        }
        if (danger() != null) current = null;
        if (current == null) lastSeen = null;
        contact = current;
        if (mob.getTarget() != current) mob.setTarget(current);
    }

    private double rank(LivingEntity other, Entity origin) {
        double distance = origin.distanceToSqr(other.getRootVehicle());
        if (mount instanceof VehicleEntity car && PatrolTankEntity.gunner(mob, car) && tank(other.getRootVehicle()))
            return distance * 4;
        if (mob instanceof TerroristEntity npc && npc.role.launcher() && other.isPassenger()) return distance * 0.02;
        return other == mob.getLastHurtByMob() ? distance * 0.65 : distance;
    }
}
