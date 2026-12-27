package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.data.gun.GunProp;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;

import java.util.UUID;

/** Only NPC-controlled patrol seats override SBW's default firing and aiming. */
public abstract class PatrolTankEntity extends VehicleEntity {
    private static final String CREW_ASSIGNED = "DragonRisePatrolCrewAssigned";
    private static final String MISSION_LOAD = "DragonRiseMissionLoad";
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

    private boolean enemyMission() {
        return getType() == ModEntities.T55A.get() && !getTags().contains("dr_un_patrol")
                && (getTags().contains("dr_danger_raid") || getTags().contains("dr_def_owned"));
    }

    // Defense and danger waves create a bare hull. Give an unserviced mission crew
    // one finite patrol load, never a refill on goal restart, re-boarding or reload.
    void prepareMissionLoad() {
        if (level().isClientSide || !enemyMission() || isWreck()
                || !(getActiveDriver() instanceof TerroristEntity driver) || !ArmoredCarGoal.isDriving(driver, this)
                || getPassengers().stream().anyMatch(r -> !(r instanceof TerroristEntity))) return;
        var data = getPersistentData();
        if (data.contains(MISSION_LOAD) || externallySupplied(data)) return;
        // KubeJS stores entity.persistentData separately from ForgeData. Inspect it only
        // on crew startup, without requiring KubeJS on the server or changing its tags.
        if (ModList.get().isLoaded("kubejs")
                && externallySupplied(saveWithoutId(new CompoundTag()).getCompound("KubeJSPersistentData"))) return;
        var issued = new CompoundTag();
        data.put(MISSION_LOAD, issued);
        if (getEnergy() == 0) {
            setEnergy(Math.min(getMaxEnergy(), 2_000_000));
            issued.putInt("Energy", getEnergy());
        }
        issueBelt(issued, "MachineGun", 256);
        issueBelt(issued, TankGunnerGoal.WEAPON, 192);
    }

    private static boolean externallySupplied(CompoundTag data) {
        return data.getBoolean("dr_tank_captured") || data.getBoolean("dr_tank_service")
                || data.getBoolean("dr_tank_primed");
    }

    private void issueBelt(CompoundTag issued, String weapon, int rounds) {
        var gun = getGunData(weapon);
        if (gun == null || gun.useBackpackAmmo() || gun.ammo.get() != 0 || gun.reloading()
                || gun.hasBackupAmmo(this)) return;
        int count = Math.min(rounds, gun.get(GunProp.MAGAZINE));
        modifyGunData(weapon, data -> data.ammo.set(count));
        issued.putInt(weapon, count);
    }

    @Override
    protected void addPassenger(Entity passenger) {
        super.addPassenger(passenger);
        if (level().isClientSide || passenger instanceof TerroristEntity) return;
        // A player can board before the delayed load check. The defense pack also
        // reads this ForgeData flag after the player gets out of a captured tank.
        if (passenger instanceof Player && enemyMission()) getPersistentData().putBoolean("dr_tank_captured", true);
        releaseMissionLoad();
    }

    @Override
    protected void removePassenger(Entity passenger) {
        super.removePassenger(passenger);
        if (!level().isClientSide && !isVehicle()) releaseMissionLoad();
    }

    private void releaseMissionLoad() {
        // Leave a spent marker on the hull. Only empty slots we supplied are ours to reclaim.
        var data = getPersistentData();
        if (!data.contains(MISSION_LOAD)) return;
        var issued = data.getCompound(MISSION_LOAD);
        if (issued.isEmpty()) return;
        if (issued.contains("Energy") && getEnergy() <= issued.getInt("Energy")) setEnergy(0);
        for (String weapon : new String[]{"MachineGun", TankGunnerGoal.WEAPON}) {
            if (issued.contains(weapon) && getAmmoCount(weapon) <= issued.getInt(weapon))
                modifyGunData(weapon, gun -> gun.ammo.set(0));
        }
        data.put(MISSION_LOAD, new CompoundTag());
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
    public void turretAutoAimFromUuid(String uuid, LivingEntity controller, String turretId) {
        // SBW may run its UUID servo before either seat's AI tick. Reject a stale lock here too.
        if (controller instanceof TerroristEntity npc && TankSmoke.applies(npc, this) && npcTurret(turretId)
                && level() instanceof net.minecraft.server.level.ServerLevel server && uuid != null) {
            Entity target = npc.getTarget();
            if (target == null || !uuid.equals(target.getStringUUID())) {
                try {
                    target = server.getEntity(UUID.fromString(uuid));
                } catch (IllegalArgumentException ignored) {
                    setAiTurretTarget(turretId, null);
                    return;
                }
            }
            if (target != null && TankSmoke.obscured(npc, this, CombatSenses.aimPoint(target.getRootVehicle()))) {
                setAiTurretTarget(turretId, null);
                if (npc.getTarget() == target) npc.combat().senses.resetOrder();
                return;
            }
        }
        // Keep the synced target, but don't let SBW steer back to an on-foot player's
        // packet velocity between the crew's sight updates. Vehicle targets still rely
        // on the native tracker, as do contacts outside the crew's firing range.
        if (controller instanceof PathfinderMob mob && mob.getTarget() instanceof Player player
                && !player.isPassenger() && player.getStringUUID().equals(uuid) && npcTurret(turretId)
                && PatrolFireControl.inRange(this, player.position(), true)) return;
        super.turretAutoAimFromUuid(uuid, controller, turretId);
    }

    @Override
    public void turretAutoAimFromVector(Vec3 aim, String turretId) {
        // The SBW solver can return a velocity where its turret servo expects a unit vector.
        super.turretAutoAimFromVector(npcTurret(turretId) ? aim.normalize() : aim, turretId);
    }
}
