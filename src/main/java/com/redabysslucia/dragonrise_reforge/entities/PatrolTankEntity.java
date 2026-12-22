package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/** Only NPC-controlled patrol seats override SBW's default firing and aiming. */
public abstract class PatrolTankEntity extends VehicleEntity {
    private static final String CREW_ASSIGNED = "DragonRisePatrolCrewAssigned";
    private Vec3 aim;
    private int aimUntil, backingUntil;

    // Short-lived server-side intentions. A blocked tank can ask for space before it moves.
    void reportAim(Vec3 point) {
        aim = point;
        aimUntil = tickCount + 5;
    }

    Vec3 firingPoint() { return tickCount < aimUntil ? aim : null; }
    void requestReverse() { backingUntil = tickCount + 8; }
    boolean reversing() {
        var front = getForwardDirection();
        var motion = getDeltaMovement();
        return tickCount < backingUntil || backInputDown() || motion.x * front.x + motion.z * front.z < -.035;
    }

    void clearSignals() {
        aim = null;
        aimUntil = backingUntil = 0;
    }

    protected PatrolTankEntity(EntityType<?> type, Level level) {
        super(type, level);
    }

    static boolean peacekeeperTank(VehicleEntity car) {
        var type = car.getType();
        return type == ModEntities.T72B3.get() || type == ModEntities.LEOPARD_1.get() || type == ModEntities.AMX56.get();
    }

    static boolean gunner(LivingEntity mob, VehicleEntity car) {
        return car.getNthEntity(1) == mob && (mob instanceof TerroristEntity && car.getType() == ModEntities.T55A.get()
                || mob instanceof PeacekeeperEntity && peacekeeperTank(car));
    }

    @Override
    public void onHurt(float amount, Entity attacker, boolean send) {
        super.onHurt(amount, attacker, send);
        // SBW also calls onHurt for periodic fire damage, with the previous attacker.
        if (send) alertCrew(attacker);
    }

    void alertCrew(Entity attacker) {
        if (level().isClientSide || isWreck() || !(getActiveDriver() instanceof PathfinderMob driver)
                || !ArmoredCarGoal.isDriving(driver, this)) return;
        LivingEntity enemy = CombatSenses.sourceOf(attacker);
        if (enemy == null) return;
        var senses = ((ArmedNpc)driver).combat().senses;
        senses.alert(this, enemy);
        senses.requestHelp(enemy);
        if (getNthEntity(1) instanceof PathfinderMob operator && gunner(operator, this))
            ((ArmedNpc)operator).combat().senses.alert(this, enemy);
    }

    // Old patrol saves and assigned empty tanks may not have a gunner. Never respawn casualties.
    void assignCrew(PathfinderMob driver) {
        String order = driver instanceof PeacekeeperEntity ? "dr_un_patrol" : "dr_patrol";
        if (level().isClientSide || !getTags().contains(order) || isWreck()
                || getPersistentData().getBoolean(CREW_ASSIGNED) || !ArmoredCarGoal.isDriving(driver, this)) return;
        getPersistentData().putBoolean(CREW_ASSIGNED, true);
        if (getNthEntity(1) != null) return;
        PathfinderMob soldier = driver instanceof PeacekeeperEntity peacekeeper
                ? ModEntities.PEACEKEEPERS.get(peacekeeper.uniform).get().create(level())
                : ModEntities.TERRORIST.get().create(level());
        if (soldier == null) return;
        soldier.setPersistenceRequired();
        soldier.moveTo(getX(), getY(), getZ(), getYRot(), 0);
        if (!boardSeat(soldier, 1) || !level().addFreshEntity(soldier)) {
            soldier.stopRiding();
            soldier.discard();
            return;
        }
        var station = getGunData(TankGunnerGoal.WEAPON);
        if (station != null && !station.useBackpackAmmo() && station.ammo.get() == 0)
            station.ammo.set(192);
    }

    private boolean npcTurret(String id) {
        if ("station".equals(id)) return getNthEntity(1) instanceof LivingEntity operator && gunner(operator, this);
        return "main".equals(id) && getActiveDriver() instanceof LivingEntity driver && ArmoredCarGoal.isDriving(driver, this);
    }

    @Override
    public void vehicleShoot(LivingEntity shooter, UUID target, Vec3 point) {
        // The crew uses the named-weapon overload, with a separate range and friendly-fire check.
        if (!ArmoredCarGoal.isDriving(shooter, this) && !gunner(shooter, this)) super.vehicleShoot(shooter, target, point);
    }

    @Override
    public String weaponNameForTurret(String turretId) {
        if (npcTurret(turretId)) {
            String selected = getGunName("station".equals(turretId) ? 1 : 0);
            if (selected != null) return selected;
        }
        return super.weaponNameForTurret(turretId);
    }

    @Override
    public void turretAutoAimFromVector(Vec3 aim, String turretId) {
        // The SBW solver can return a velocity where its turret servo expects a unit vector.
        super.turretAutoAimFromVector(npcTurret(turretId) ? aim.normalize() : aim, turretId);
    }
}
