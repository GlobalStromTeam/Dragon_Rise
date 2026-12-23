package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.powertrain.AdvancedDriving;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

import static com.redabysslucia.dragonrise_reforge.entities.ArmoredCarGoal.*;

/** Unfamiliar hulls only get movement commands. Never switch or fire an unknown seat weapon. */
final class GroundDriverGoal extends Goal {
    private final TerroristEntity driver;
    private VehicleEntity car;
    private Vec3 destination, checkpoint;
    private int nextScan, checkAt, reverseUntil;
    private short detour;

    GroundDriverGoal(TerroristEntity driver) {
        this.driver = driver;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    static boolean controls(TerroristEntity driver, VehicleEntity car) {
        return driver.role == TerroristEntity.Role.DRIVER && !supports(car)
                && AdvancedDriving.isDriver(car, driver);
    }

    @Override public boolean canUse() {
        return driver.getVehicle() instanceof VehicleEntity v && controls(driver, v);
    }

    @Override public boolean requiresUpdateEveryTick() { return true; }

    @Override public void start() {
        car = (VehicleEntity) driver.getVehicle();
        driver.getNavigation().stop();
        driver.setTarget(null);
        checkpoint = car.position();
        checkAt = driver.tickCount + 55;
        // Pull away from the parked position before responding to nearby contacts.
        nextScan = driver.tickCount + 70;
        reverseUntil = 0;
        detour = driver.getRandom().nextBoolean() ? LEFT : RIGHT;
    }

    @Override public void stop() {
        if (car != null && car.getActiveDriver() == driver) car.processInput((short) 0);
        car = null;
        destination = null;
    }

    @Override public void tick() {
        if (driver.getVehicle() != car || !controls(driver, car)) return;
        if (car.getEnergy() <= 0 || car.getLocked() || BattleOrders.tagged(driver, "dr_passive")) {
            car.processInput(BRAKE);
            return;
        }
        if (driver.tickCount >= nextScan) {
            nextScan = driver.tickCount + 12;
            destination = null;
            double best = 96 * 96;
            for (var player : driver.level().players()) {
                var body = player.getRootVehicle();
                double d = car.distanceToSqr(body);
                if (body != car && d < best && player.isAlive() && driver.canAttack(player)
                        && CombatSenses.clear(car, driver.getEyePosition(), CombatSenses.aimPoint(body))) {
                    best = d;
                    destination = body.position();
                }
            }
        }
        var order = BattleOrders.destination(driver);
        var point = order != null ? order : destination;
        if (point != null && point.subtract(car.position()).horizontalDistanceSqr() < 25) {
            car.processInput(BRAKE);
            return;
        }
        // Try the current heading when no contact is visible. Back out of blind alleys.
        if (driver.tickCount >= checkAt) {
            if (car.distanceToSqr(checkpoint) < 1) {
                reverseUntil = driver.tickCount + 28;
                detour = detour == LEFT ? RIGHT : LEFT;
            }
            checkAt = driver.tickCount + 55;
            checkpoint = car.position();
        }
        if (driver.tickCount < reverseUntil && !BattleOrders.standGround(driver) && routeClear(car, REVERSE)) {
            car.processInput((short)(REVERSE | detour));
            return;
        }
        if (!routeClear(car, FORWARD)) {
            car.processInput(BRAKE);
            return;
        }
        double turn = point == null ? 0 : Mth.wrapDegrees(Math.toDegrees(
                Math.atan2(car.getX() - point.x, point.z - car.getZ())) - car.getYRot());
        short keys = car.getDeltaMovement().horizontalDistance() < (Math.abs(turn) > 40 ? .16 : .35) ? FORWARD : 0;
        if (turn < -7) keys |= LEFT;
        if (turn > 7) keys |= RIGHT;
        car.processInput(keys);
    }
}
