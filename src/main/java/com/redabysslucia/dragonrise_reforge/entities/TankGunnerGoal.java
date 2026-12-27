package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.tools.RangeTool;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/** A real second passenger operates the independent station, with no control of the hull. */
final class TankGunnerGoal extends Goal {
    static final String WEAPON = "PassengerMachineGun";
    private final PathfinderMob operator;
    private final PatrolFireControl.PlayerTrack track = new PatrolFireControl.PlayerTrack();
    private final TurretSearch search = new TurretSearch(true);
    private final TankAirContact air = new TankAirContact(true);
    private int nextShot;
    private VehicleEntity mount;

    TankGunnerGoal(PathfinderMob operator) {
        this.operator = operator;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override public boolean requiresUpdateEveryTick() { return true; }

    @Override public boolean canUse() {
        return operator.getVehicle() instanceof VehicleEntity tank && PatrolTankEntity.gunner(operator, tank);
    }

    @Override public void start() {
        mount = (VehicleEntity) operator.getVehicle();
        operator.getNavigation().stop();
        operator.stopUsingItem();
        search.reset();
    }

    @Override public void stop() {
        if (mount != null && mount.getNthEntity(1) == operator) mount.setAiTurretTarget("station", null);
        air.reset();
        mount = null;
        search.reset();
    }

    @Override public void tick() {
        if (!(operator.getVehicle() instanceof VehicleEntity tank) || !PatrolTankEntity.gunner(operator, tank)
                || tank.isWreck() || tank.getEnergy() <= 0) return;
        var gun = tank.getGunData(WEAPON);
        if (gun == null) return;
        if (gun.shouldStartReloading(tank)) gun.startReload();
        var enemy = operator.getTarget();
        var helicopter = air.acquire(operator, tank);
        if (helicopter == null && (enemy == null || !enemy.isAlive() || !operator.canAttack(enemy))) {
            if (tank.aiTurretTarget("station") != null) tank.setAiTurretTarget("station", null);
            search.idle(tank, operator);
            return;
        }
        var root = helicopter == null ? enemy.getRootVehicle() : helicopter;
        Vec3 point = CombatSenses.aimPoint(root);
        Vec3 muzzle = tank.getShootPos(WEAPON, 1f);
        boolean locked = helicopter == null && ((ArmedNpc)operator).combat().senses.locked(tank, enemy);
        if ((!locked && !CombatSenses.stationView(tank, point)) || TankSmoke.blocks(operator, tank, muzzle, point)
                || !CombatSenses.clear(tank, muzzle, point)
                || !PatrolFireControl.inRange(tank, root.position(), false)) {
            if (tank.aiTurretTarget("station") != null) tank.setAiTurretTarget("station", null);
            if (helicopter == null) operator.setTarget(null);
            return;
        }
        search.reset();
        var visible = helicopter == null ? enemy : helicopter;
        operator.lookAt(visible, 30, 30);
        if (!visible.getStringUUID().equals(tank.aiTurretTarget("station")))
            tank.setAiTurretTarget("station", visible.getStringUUID());
        Vec3 velocity = helicopter == null ? track.velocity(root, operator.tickCount) : helicopter.getDeltaMovement();
        Vec3 aim = RangeTool.calculateFiringSolution(muzzle, point, velocity,
                tank.getProjectileVelocity(WEAPON), tank.getProjectileGravity(WEAPON)).normalize();
        tank.turretAutoAimFromVector(aim, "station");
        // Report enemy armor to the main gun, but don't waste the station belt on a tank.
        if (CombatSenses.tank(root) || !PatrolFireControl.inRange(tank, root.position(), true)
                || operator.tickCount < nextShot || operator.tickCount % 32 >= 20 || !gun.canShoot(tank.getAmmoSupplier())) return;
        Vec3 barrel = tank.getShootVec(WEAPON, 1f).normalize();
        if (barrel.dot(aim) < .998 || FireLanes.blocked(operator, muzzle, point, 0)
                || FireLanes.blocked(operator, muzzle, muzzle.add(barrel.scale(muzzle.distanceTo(point))), 0)) return;
        tank.vehicleShoot(operator, WEAPON, root.getUUID(), point);
        nextShot = operator.tickCount + (int)Math.ceil(1200.0 / Math.max(1, tank.vehicleWeaponRpm(WEAPON)));
    }
}
