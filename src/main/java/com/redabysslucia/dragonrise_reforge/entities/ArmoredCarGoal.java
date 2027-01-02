package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/** Drives an assigned patrol vehicle. Collision damage belongs to SBW's vehicle physics. */
final class ArmoredCarGoal extends Goal {
    static final short LEFT = 1, RIGHT = 2, FORWARD = 4, REVERSE = 8, BRAKE = 16;
    private final PathfinderMob driver;
    private final PatrolFireControl weapons;
    private final TankNavigator navigator;
    private final TurretSearch search = new TurretSearch(false);
    private short escape;
    private short ram;
    private int ramUntil;
    private int checkLoadAt;

    ArmoredCarGoal(PathfinderMob driver) {
        this.driver = driver;
        weapons = new PatrolFireControl(driver);
        navigator = new TankNavigator(driver);
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    static boolean supports(VehicleEntity vehicle) {
        // The T-55A and Type 59 share ZTZ59AEntity.
        return vehicle.getType() == ModEntities.BA10.get() || vehicle.getType() == ModEntities.T55A.get();
    }

    static boolean isDriving(LivingEntity mob, VehicleEntity vehicle) {
        if (mob == null || vehicle.getSeatIndex(mob) != 0 || vehicle.getActiveDriver() != mob) return false;
        if (mob instanceof PeacekeeperEntity) return PatrolTankEntity.peacekeeperTank(vehicle);
        return mob instanceof TerroristEntity npc && supports(vehicle)
                && (npc.role == TerroristEntity.Role.DRIVER || vehicle instanceof Ba10Entity);
    }

    @Override
    public boolean canUse() {
        return driver.getVehicle() instanceof VehicleEntity vehicle && isDriving(driver, vehicle);
    }

    @Override
    public void start() {
        if (driver.getVehicle() instanceof PatrolTankEntity tank) {
            tank.assignCrew(driver);
            navigator.start(tank);
            // Let mission scripts initialise their own supplies on the first server tick.
            checkLoadAt = driver.tickCount + 1;
        }
        search.reset();
    }

    @Override public boolean requiresUpdateEveryTick() { return true; }

    @Override
    public void stop() {
        resetMovement();
        if (driver instanceof TerroristEntity npc && npc.shelter != null) npc.shelter.reset();
        navigator.stop();
        sheltering = false;
        weapons.forget();
        search.reset();
    }

    private boolean sheltering;

    private void resetMovement() {
        ram = escape = 0;
        ramUntil = 0;
    }

    @Override
    public void tick() {
        if (!(driver.getVehicle() instanceof VehicleEntity car) || !isDriving(driver, car)) return;
        if (checkLoadAt != 0 && driver.tickCount >= checkLoadAt && car instanceof PatrolTankEntity tank) {
            checkLoadAt = 0;
            tank.prepareMissionLoad();
        }
        driver.getNavigation().stop();
        LivingEntity visible = weapons.tick(car);
        if (visible == null && !weapons.hasContact()) search.idle(car, driver);
        else search.reset();
        if (car instanceof PatrolTankEntity tank && driver instanceof TerroristEntity npc && npc.shelter != null) {
            var cover = npc.shelter.destination(npc, tank);
            if (sheltering && cover == null) navigator.clearWaypoint();
            sheltering = cover != null;
            if (sheltering) {
                resetMovement();
                tank.reportAim(weapons.firingPoint(tank));
                input(tank, cover.subtract(tank.position()).horizontalDistanceSqr() < 1.7
                        ? BRAKE : navigator.ordered(tank, cover));
                return;
            }
        }
        var order = BattleOrders.destination(driver);
        if (order != null) {
            resetMovement();
            if (car.isWreck() || car.getEnergy() <= 0 || order.equals(car.position())) car.processInput(BRAKE);
            else if (car instanceof PatrolTankEntity tank) input(car, navigator.ordered(tank, order));
            else input(car, steer(car, order.subtract(car.position())));
            return;
        }
        if (car instanceof PatrolTankEntity tank && !tank.isWreck() && tank.getEnergy() > 0) {
            tank.reportAim(weapons.firingPoint(tank));
            short clearance = navigator.makeRoom(tank, visible);
            if (clearance != 0) {
                resetMovement();
                input(tank, clearance);
                return;
            }
        }
        if (visible == null || car.getEnergy() <= 0) {
            resetMovement();
            if (car instanceof PatrolTankEntity tank && !car.isWreck() && car.getEnergy() > 0) {
                var senses = ((ArmedNpc)driver).combat().senses;
                Vec3 report = senses.bearing();
                boolean armor = senses.armorReport();
                Vec3 rally = senses.rally();
                if (senses.attackPoint() == null && tank.getNthEntity(1) instanceof ArmedNpc gunner
                        && PatrolTankEntity.gunner(gunner.combat().mob, tank)
                        && gunner.combat().senses.lastSeen() != null
                        && !TankSmoke.obscured(driver, tank, gunner.combat().senses.lastSeen())) {
                    report = gunner.combat().senses.lastSeen();
                    armor = gunner.combat().senses.seesArmor();
                    rally = null;
                }
                Vec3 post = senses.supportPost(null);
                if (post != null && !senses.armorReport() && !weapons.hasContact()
                        && tank.distanceToSqr(senses.rally()) < 16 * 16 && !CombatSenses.inView(tank, senses.bearing()))
                    input(car, navigator.face(tank, senses.bearing()));
                else if (post != null && !weapons.hasContact())
                    input(car, navigator.support(tank, senses.bearing(), senses.armorReport(), post));
                else input(car, navigator.search(tank, report, armor, rally, weapons.hasContact()));
            } else if (car instanceof Ba10Entity && driver instanceof TerroristEntity npc
                    && npc.role == TerroristEntity.Role.DRIVER && !car.getTags().contains("dr_patrol")
                    && !BattleOrders.tagged(driver, "dr_passive") && !car.isWreck() && car.getEnergy() > 0
                    && routeClear(car, FORWARD)) {
                input(car, car.getDeltaMovement().horizontalDistance() < .22 ? FORWARD : 0);
            } else car.processInput(BRAKE);
            return;
        }
        input(car, maneuver(car, visible));
    }

    private void input(VehicleEntity car, short keys) {
        if ((keys & REVERSE) != 0 && BattleOrders.tagged(driver, "dr_no_retreat")) keys = BRAKE;
        car.processInput(car instanceof PatrolTankEntity tank ? TankEscort.guard(tank, driver, keys) : keys);
    }

    private short maneuver(VehicleEntity car, LivingEntity target) {
        if (car instanceof PatrolTankEntity tank && CombatSenses.tank(target.getRootVehicle())) {
            resetMovement();
            Vec3 post = ((ArmedNpc)driver).combat().senses.supportPost(target);
            Vec3 point = target.getRootVehicle().position();
            return post == null ? navigator.duel(tank, point, true) : navigator.support(tank, point, true, post);
        }
        navigator.endDuel();
        Vec3 delta = target.getRootVehicle().position().subtract(car.position());
        var front = car.getForwardDirection();
        double along = delta.x * front.x + delta.z * front.z;
        double across = Math.abs(delta.x * front.z - delta.z * front.x);
        double distance = delta.horizontalDistanceSqr();
        boolean foot = (target instanceof Player || target instanceof ArmedNpc)
                && !target.isPassenger() && Math.abs(delta.y) < 2;

        // Drive through the contact instead of reversing the moment the player crosses the centre.
        if (!foot || across > 2.3 || distance > 12 * 12) {
            ram = 0;
        } else if (ram == 0 && distance < 10 * 10 && across < 1.65 && Math.abs(along) > across) {
            ram = along > 0 ? FORWARD : REVERSE;
            escape = 0;
        }
        if (ram != 0) {
            if ((ram == FORWARD ? along : -along) >= 0) ramUntil = driver.tickCount + 10;
            if (driver.tickCount <= ramUntil && routeClear(car, ram)) return ram;
            ram = 0;
        }

        // Keep the chosen direction until there is room, avoiding oscillation at the flank.
        if (distance < 9 * 9 && escape == 0) escape = along >= 0 ? REVERSE : FORWARD;
        if (distance >= 13 * 13) escape = 0;
        if (escape != 0) return routeClear(car, escape) ? escape : BRAKE;

        if (car instanceof PatrolTankEntity tank) {
            Vec3 post = ((ArmedNpc)driver).combat().senses.supportPost(target);
            Vec3 point = target.getRootVehicle().position();
            return post == null ? navigator.pursue(tank, point) : navigator.support(tank, point, false, post);
        }

        return distance <= 15 * 15 ? BRAKE : steer(car, delta);
    }

    private short steer(VehicleEntity car, Vec3 delta) {
        double turn = Mth.wrapDegrees(Math.toDegrees(Math.atan2(-delta.x, delta.z)) - car.getYRot());
        if (Math.abs(turn) >= 65 || !routeClear(car, FORWARD)) return BRAKE;
        short keys = car.getDeltaMovement().horizontalDistance() < 0.22 ? FORWARD : 0;
        if (turn < -6) keys |= LEFT;
        if (turn > 6) keys |= RIGHT;
        return keys;
    }

    static boolean routeClear(VehicleEntity car, short direction) {
        var forward = car.getForwardDirection();
        double lookAhead = direction == FORWARD ? 4.5 : -4.5;
        Vec3 start = car.position().add(0, 1.1, 0);
        Vec3 end = start.add(forward.x * lookAhead, 0, forward.z * lookAhead);
        if (LoadedFlight.limit(car.level(), start, end.subtract(start)) < 1) return false;
        return !blocked(car, start, end) && blocked(car, end, end.add(0, -3.5, 0));
    }

    private static boolean blocked(VehicleEntity car, Vec3 from, Vec3 to) {
        return car.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, car)).getType() == HitResult.Type.BLOCK;
    }

    static void release(VehicleEntity car) {
        if (car instanceof PatrolTankEntity tank) tank.clearSignals();
        car.processInput((short) 0);
        if (car.aiTurretTarget("main") != null) car.setAiTurretTarget("main", null);
    }
}
