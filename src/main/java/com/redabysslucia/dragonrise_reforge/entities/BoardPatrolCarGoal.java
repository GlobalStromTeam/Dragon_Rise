package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.Comparator;
import java.util.EnumSet;

/** Only explicitly assigned patrol cars can be claimed, never an ordinary parked player vehicle. */
final class BoardPatrolCarGoal extends Goal {
    private final PathfinderMob driver;
    private VehicleEntity car;
    private int nextSearch;

    BoardPatrolCarGoal(PathfinderMob driver) {
        this.driver = driver;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    private boolean available(VehicleEntity vehicle) {
        boolean assigned = driver instanceof PeacekeeperEntity
                ? PatrolTankEntity.peacekeeperTank(vehicle) && vehicle.getTags().contains("dr_un_patrol")
                : ArmoredCarGoal.supports(vehicle) && vehicle.getTags().contains("dr_patrol");
        return assigned && BattleOrders.compatible(driver, vehicle) && !BattleOrders.directed(driver)
                && vehicle.isAlive() && !vehicle.isWreck()
                && !vehicle.getLocked() && !vehicle.isVehicle() && vehicle.getEnergy() > 0;
    }

    @Override
    public boolean canUse() {
        if (driver.isPassenger() || driver.tickCount < nextSearch) return false;
        nextSearch = driver.tickCount + 20;
        car = driver.level().getEntitiesOfClass(VehicleEntity.class, driver.getBoundingBox().inflate(12, 4, 12), this::available)
                .stream().min(Comparator.comparingDouble(driver::distanceToSqr)).orElse(null);
        return car != null;
    }

    @Override
    public boolean canContinueToUse() {
        return !driver.isPassenger() && available(car) && driver.tickCount < nextSearch + 60;
    }

    @Override
    public void tick() {
        if (((ArmedNpc)driver).combat().escort.evade()) return;
        if (driver.distanceToSqr(car) < 16 && driver.hasLineOfSight(car)) {
            driver.getNavigation().stop();
            car.boardSeat(driver, 0);
        } else if (driver.getNavigation().isDone()) {
            driver.getNavigation().moveTo(car, 1.1);
        }
    }

    @Override
    public void stop() {
        driver.getNavigation().stop();
        car = null;
    }
}
