package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.phys.Vec3;

/** The two observers pause between sweeps and turn at the vehicle's actual servo speed. */
final class TurretSearch {
    private final boolean station;
    private int pause = -1, sweep;
    private float bearing;
    private int side;

    TurretSearch(boolean station) { this.station = station; }

    void reset() {
        pause = -1;
        sweep = 0;
    }

    void idle(VehicleEntity tank, PathfinderMob observer) {
        if (!CombatSenses.tank(tank) || tank.isWreck() || tank.getEnergy() <= 0) return;
        String turret = station ? "station" : "main";
        String weapon = station ? "PassengerMachineGun" : "MachineGun";
        Vec3 attack = ((ArmedNpc)observer).combat().senses.bearing();
        if (attack != null && !TankSmoke.obscured(observer, tank, attack)) {
            tank.turretAutoAimFromVector(attack.subtract(tank.getShootPos(weapon, 1f)).normalize(), turret);
            reset();
            return;
        }
        // A sighting cues a turn only. The receiving seat must gain its own view before shooting.
        if (tank.getNthEntity(station ? 0 : 1) instanceof PathfinderMob partner
                && partner.isAlive() && partner.getClass() == observer.getClass()
                && partner instanceof ArmedNpc teammate && partner.getTarget() != null) {
            var target = partner.getTarget();
            var senses = teammate.combat().senses;
            Vec3 report = senses.lastSeen();
            if (report != null && senses.recent(target) && target.isAlive() && observer.canAttack(target)
                    && PatrolFireControl.inRange(tank, report, false) && !TankSmoke.obscured(observer, tank, report)) {
                tank.turretAutoAimFromVector(report.subtract(tank.getShootPos(weapon, 1f)).normalize(), turret);
                reset();
                return;
            }
        }

        var random = observer.getRandom();
        if (pause < 0) pause = station ? 24 + random.nextInt(20) : 55 + random.nextInt(40);
        if (pause > 0) {
            pause--;
            return;
        }
        if (sweep == 0) {
            side = side == 0 ? (random.nextBoolean() ? 1 : -1) : -side;
            bearing = side * (station ? 90 + random.nextInt(86) : 45 + random.nextInt(101));
            sweep = station ? 32 : 100;
        }
        float actual = tank.getTurretYaw(0) + (station ? tank.getTurretYaw(1) : 0);
        if (Math.abs(Mth.wrapDegrees(actual - bearing)) < 3 || --sweep == 0) {
            reset();
            return;
        }
        tank.turretAutoAimFromVector(Vec3.directionFromRotation(0, tank.getYRot() - bearing), turret);
    }
}
