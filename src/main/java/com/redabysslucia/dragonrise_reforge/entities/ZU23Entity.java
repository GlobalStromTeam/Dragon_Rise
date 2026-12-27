package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.entities.utils.DragonriseVehicleBase;
import com.redabysslucia.dragonrise_reforge.raid.VillageRaids;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class ZU23Entity extends DragonriseVehicleBase {
    private static final String CANNON = "Cannon", MAIN = "main";
    private LivingEntity contact;
    private int nextScan, nextShot;

    public ZU23Entity(EntityType<ZU23Entity> type, Level world) {
        super(type, world);
    }

    boolean operatedBy(LivingEntity mob) {
        return mob instanceof TerroristEntity npc && npc.role == TerroristEntity.Role.ANTI_AIR
                && npc.getVehicle() == this && getNthEntity(0) == npc;
    }

    LivingEntity npcTarget() { return contact; }

    // SBW's generic mob trigger doesn't check the crew's firing lane. Only the
    // dedicated gunner uses named shots. Player and other passenger inputs stay native.
    @Override public boolean canShoot(LivingEntity actor) {
        return !operatedBy(actor) && super.canShoot(actor);
    }

    @Override public void turretAutoAimFromVector(Vec3 aim, String turretId) {
        // As for patrol tanks, the native turret servo expects a direction, not a velocity.
        if (getNthEntity(0) instanceof LivingEntity actor && operatedBy(actor)) aim = aim.normalize();
        super.turretAutoAimFromVector(aim, turretId);
    }

    @Override public void baseTick() {
        super.baseTick();
        if (level().isClientSide) return;
        if (!(getNthEntity(0) instanceof TerroristEntity crew) || !operatedBy(crew)
                || crew.isNoAi() || !crew.isAlive() || isWreck() || isRemoved()
                || BattleOrders.tagged(crew, "dr_passive")) {
            track(null);
            return;
        }

        var turret = turretRuntime(MAIN);
        var gun = getGunData(CANNON);
        if (gun == null || turret == null || turret.getDamaged() || turret.getBurned()) {
            track(null);
            return;
        }
        if (gun.shouldStartReloading(getAmmoSupplier())) modifyGunData(CANNON, data -> data.startReload());

        Vec3 muzzle = getShootPos(CANNON, 1f);
        boolean lost = contact != null && !eligible(crew, contact, muzzle);
        if (lost || tickCount >= nextScan) {
            nextScan = tickCount + 6 + Math.floorMod(getId(), 3);
            track(select(crew, muzzle, lost ? null : contact));
        }
        if (contact == null || tickCount < nextShot || !gun.canShoot(getAmmoSupplier())) return;

        var root = contact.getRootVehicle();
        var point = root.getBoundingBox().getCenter();
        var barrel = getShootVec(CANNON, 1f).normalize();
        var end = muzzle.add(barrel.scale(muzzle.distanceTo(point)));
        if (barrel.dot(point.subtract(muzzle).normalize()) < .998
                || !CombatSenses.clear(this, muzzle, end)
                || FireLanes.blocked(crew, muzzle, point, 1) || FireLanes.blocked(crew, muzzle, end, 1)) return;
        vehicleShoot(crew, CANNON, root.getUUID(), point);
        nextShot = tickCount + (int) Math.ceil(1200.0 / Math.max(1, vehicleWeaponRpm(CANNON)));
    }

    private void track(LivingEntity target) {
        if (contact == target) return;
        contact = target;
        setAiTurretTarget(MAIN, target == null ? null : target.getStringUUID());
    }

    private boolean eligible(TerroristEntity crew, LivingEntity target, Vec3 muzzle) {
        if (!crew.combat().senses.hostile(target) || !crew.canAttack(target)) return false;
        var root = target.getRootVehicle();
        if (distanceToSqr(root) > CombatSenses.SIGHT * CombatSenses.SIGHT) return false;
        if (root instanceof VehicleEntity aircraft) {
            if (aircraft.getHealth() <= 0 || BattleOrders.allies(crew, aircraft)) return false;
            for (var passenger : aircraft.getIndirectPassengers()) {
                if (BattleOrders.allies(crew, passenger)
                        || passenger instanceof Player p && (p.isCreative() || p.isSpectator())) return false;
            }
        }
        Vec3 point = root.getBoundingBox().getCenter();
        if (target.isPassenger() || target.isFallFlying()) {
            // An aircraft above the native traverse limit must not monopolize the seat.
            var delta = point.subtract(muzzle);
            double pitch = -Math.toDegrees(Math.atan2(delta.y, delta.horizontalDistance()));
            var turret = turretRuntime(MAIN);
            if (pitch < turret.getMinPitch() || pitch > turret.getMaxPitch()) return false;
        }
        return CombatSenses.clear(this, crew.getEyePosition(), point) && CombatSenses.clear(this, muzzle, point);
    }

    private static int priority(LivingEntity target) {
        if (target == null) return Integer.MAX_VALUE;
        if (target.isPassenger() || target.isFallFlying()) return 0;
        if (target instanceof Player) return 1;
        return target instanceof CivilianEntity ? 3 : 2;
    }

    private LivingEntity select(TerroristEntity crew, Vec3 muzzle, LivingEntity best) {
        int tier = priority(best);
        double score = best == null ? Double.MAX_VALUE : distanceToSqr(best.getRootVehicle()) * .75;
        var nearby = CombatWork.of(level()).nearby(this, CombatSenses.SIGHT, VillageRaids.isRaider(crew),
                BattleOrders.extraTargets(crew));
        for (var candidate : nearby) {
            int rank = priority(candidate);
            if (rank > tier) continue;
            double distance = distanceToSqr(candidate.getRootVehicle());
            if ((rank == tier && distance >= score) || !eligible(crew, candidate, muzzle)) continue;
            tier = rank;
            score = distance;
            best = candidate;
        }
        return best;
    }
}
