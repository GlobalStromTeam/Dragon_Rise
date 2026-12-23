package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.powertrain.AdvancedDriving;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.Map;
import java.util.WeakHashMap;

/** Server-side, short leases. A reservation never locks the car or blocks a player from boarding. */
final class BoardPatrolCarGoal extends Goal {
    private record Claim(int driverId, long expires) {}
    private static final Map<VehicleEntity, Claim> CLAIMS = new WeakHashMap<>();
    private final PathfinderMob driver;
    private VehicleEntity car;
    private int nextSearch, nextPath, deadline, avoidId, avoidUntil;

    BoardPatrolCarGoal(PathfinderMob driver) {
        this.driver = driver;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    private boolean available(VehicleEntity vehicle) {
        if (!vehicle.isAlive() || vehicle.level() != driver.level() || vehicle.isWreck() || vehicle.getHealth() <= 0
                || vehicle.getLocked() || vehicle.isVehicle() || vehicle.isPassenger() || vehicle.getSeat(0) == null
                || vehicle.getActiveDriver() != null || vehicle.getNthEntity(0) != null || vehicle.getEnergy() <= 0
                || !BattleOrders.compatible(driver, vehicle) || BattleOrders.directed(driver)) return false;
        var claim = CLAIMS.get(vehicle);
        if (claim != null && claim.driverId != driver.getId() && claim.expires > driver.level().getGameTime()
                && driver.level().getEntity(claim.driverId) instanceof PathfinderMob other && other.isAlive()
                && !other.isPassenger()) return false;
        if (driver instanceof PeacekeeperEntity)
            return PatrolTankEntity.peacekeeperTank(vehicle) && vehicle.getTags().contains("dr_un_patrol");
        if (vehicle.getTags().contains("dr_un_patrol")) return false;
        if (vehicle.getTags().contains("dr_patrol")) return ArmoredCarGoal.supports(vehicle);
        return AdvancedDriving.ground(vehicle) && vehicle.getDeltaMovement().lengthSqr() < .08 * .08
                && !BattleOrders.tagged(driver, "dr_passive");
    }

    @Override
    public boolean canUse() {
        if (driver.isPassenger() || driver.tickCount < nextSearch) return false;
        nextSearch = driver.tickCount + 20;
        int radius = driver instanceof PeacekeeperEntity ? 12 : 28;
        car = driver.level().getEntitiesOfClass(VehicleEntity.class, driver.getBoundingBox().inflate(radius, 4, radius),
                        v -> driver.distanceToSqr(v) <= radius * radius
                                && (driver.tickCount >= avoidUntil || v.getId() != avoidId) && available(v))
                .stream().min(Comparator.<VehicleEntity, Boolean>comparing(v -> !v.getTags().contains("dr_patrol"))
                        .thenComparingDouble(driver::distanceToSqr)).orElse(null);
        return car != null;
    }

    @Override
    public void start() {
        deadline = driver.tickCount + 150;
        nextPath = 0;
        CLAIMS.put(car, new Claim(driver.getId(), driver.level().getGameTime() + 155));
    }

    @Override
    public boolean canContinueToUse() {
        return !driver.isPassenger() && driver.tickCount < deadline && available(car);
    }

    @Override
    public void tick() {
        if (!canContinueToUse() || ((ArmedNpc)driver).combat().escort.evade()) return;
        var eye = driver.getEyePosition();
        var hull = car.clipVehicleParts(eye, car.getBoundingBox().getCenter());
        if ((driver.distanceToSqr(car) < 16 || hull != null && eye.distanceToSqr(hull) < 4)
                && driver.hasLineOfSight(car)) {
            driver.getNavigation().stop();
            if (available(car) && car.boardSeat(driver, 0)) {
                if (car.getActiveDriver() != driver) driver.stopRiding();
                else driver.setTarget(null);
            }
        } else if (driver.tickCount >= nextPath && CombatWork.of(driver.level()).path()) {
            nextPath = driver.tickCount + 18;
            driver.getNavigation().moveTo(car, 1.15);
        }
    }

    @Override
    public void stop() {
        driver.getNavigation().stop();
        var claim = CLAIMS.get(car);
        if (claim != null && claim.driverId == driver.getId()) CLAIMS.remove(car);
        if (driver.tickCount >= deadline && !driver.isPassenger()) {
            avoidId = car.getId();
            avoidUntil = driver.tickCount + 160;
        }
        car = null;
    }
}
