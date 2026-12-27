package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.data.vehicle.subdata.VehicleType;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** A temporary turret contact only. Flying pilots never become ground pursuit or suppression orders. */
final class TankAirContact {
    private final boolean station;
    private final String weapon;
    private VehicleEntity target;
    private int nextScan;

    TankAirContact(boolean station) {
        this.station = station;
        weapon = station ? TankGunnerGoal.WEAPON : "MachineGun";
    }

    boolean active() { return target != null; }

    void reset() {
        target = null;
        nextScan = 0;
    }

    VehicleEntity acquire(PathfinderMob operator, VehicleEntity tank) {
        if (target == null && operator.tickCount < nextScan) return null;
        if (tank.getType() != ModEntities.T55A.get() || !(operator instanceof TerroristEntity)
                || !(tank.getActiveDriver() instanceof TerroristEntity driver) || !ArmoredCarGoal.isDriving(driver, tank)
                || tank.isWreck() || tank.getEnergy() <= 0 || BattleOrders.tagged(operator, "dr_passive")
                || BattleOrders.tagged(driver, "dr_passive") || !ready(tank, station)
                || !station && tank.getNthEntity(1) instanceof TerroristEntity gunner && gunner.isAlive()
                    && !gunner.isNoAi() && !BattleOrders.tagged(gunner, "dr_passive") && ready(tank, true)) {
            target = null;
            nextScan = operator.tickCount + 6;
            return null;
        }

        if (target != null && eligible(operator, tank, target)) return target;
        target = null;
        nextScan = operator.tickCount + 6 + Math.floorMod(operator.getId(), 4);
        double best = Double.MAX_VALUE;
        for (var helicopter : AirThreat.loaded(tank.level())) {
            double distance = tank.distanceToSqr(helicopter);
            if (distance < best && eligible(operator, tank, helicopter)) {
                target = helicopter;
                best = distance;
            }
        }
        return target;
    }

    private static boolean ready(VehicleEntity tank, boolean station) {
        var turret = tank.getTurret(station ? 1 : 0);
        var gun = tank.getGunData(station ? TankGunnerGoal.WEAPON : "MachineGun");
        return turret != null && !turret.getDamaged() && !turret.getBurned() && gun != null
                && (gun.ammo.get() > 0 || gun.reloading() || gun.hasBackupAmmo(tank));
    }

    private boolean eligible(PathfinderMob operator, VehicleEntity tank, VehicleEntity helicopter) {
        if (helicopter.level() != tank.level() || helicopter.getVehicleType() != VehicleType.HELICOPTER
                || !helicopter.isAlive() || helicopter.getHealth() <= 0 || helicopter.isWreck() || helicopter.onGround() || helicopter.isInWater()
                || tank.distanceToSqr(helicopter) > CombatSenses.SIGHT * CombatSenses.SIGHT
                || !(helicopter.getActiveDriver() instanceof LivingEntity pilot) || !pilot.isAlive()
                || pilot instanceof ServerPlayer p && p.hasDisconnected()
                || !BattleOrders.opponent(operator, pilot, pilot instanceof Player || pilot instanceof PeacekeeperEntity)
                || BattleOrders.allies(operator, helicopter) || operator.isAlliedTo(pilot)) return false;
        for (var occupant : helicopter.getIndirectPassengers()) {
            if (occupant.isAlive() && (BattleOrders.allies(operator, occupant)
                    || occupant instanceof Player p && (p.isCreative() || p.isSpectator()))) return false;
        }
        Vec3 point = CombatSenses.aimPoint(helicopter);
        if (!(station ? CombatSenses.stationView(tank, point) : CombatSenses.inView(tank, point))) return false;
        Vec3 muzzle = tank.getShootPos(weapon, 1f);
        var turret = tank.getTurret(station ? 1 : 0);
        Vec3 delta = point.subtract(muzzle);
        double pitch = -Math.toDegrees(Math.atan2(delta.y, delta.horizontalDistance()));
        return pitch >= turret.getMinPitch() && pitch <= turret.getMaxPitch()
                && !TankSmoke.blocks(operator, tank, muzzle, point) && CombatSenses.clear(tank, muzzle, point);
    }
}
