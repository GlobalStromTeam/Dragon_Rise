package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.data.gun.GunProp;
import com.atsuishio.superbwarfare.data.vehicle.subdata.SeekInfo;
import com.atsuishio.superbwarfare.entity.vehicle.ai.TowerAI;
import com.atsuishio.superbwarfare.entity.vehicle.ai.targeting.EntitySnapshotCache;
import com.atsuishio.superbwarfare.entity.vehicle.ai.targeting.TargetAdmission;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleAutomationController;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class S75DvinaEntity extends VehicleEntity {
    private static final String MISSILE = "AAMissile";
    private static final String TURRET = "main";
    private static final double CLEAR_ALTITUDE = 15;
    private VehicleEntity contact;
    private int lockTicks;

    public S75DvinaEntity(EntityType<S75DvinaEntity> type, Level level) {
        super(type, level);
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        // The raised missile extends far beyond the stationary base in every azimuth.
        return new AABB(getX() - 9, getY(), getZ() - 9, getX() + 9, getY() + 12, getZ() + 9);
    }

    // SBW also tries to fire a mounted mob's weapon at its infantry target.
    // The launcher fires through the named weapon only after an aircraft lock.
    @Override
    public boolean canShoot(LivingEntity living) {
        return !(living instanceof TerroristEntity) && super.canShoot(living);
    }

    private LivingEntity operator(VehicleAutomationController automation) {
        if (!isVehicle()) return automation.getActive() ? automation.getOwner() : null;
        // A crewed site needs no player account. Never take over a player's claimed launcher.
        if (automation.getOwnerUUID() == null && getNthEntity(0) instanceof TerroristEntity gunner
                && gunner.isAlive() && !BattleOrders.tagged(gunner, "dr_passive")) {
            return gunner;
        }
        return null;
    }

    // Its generic artillery channel fires at a point. A V-750 needs the tracked entity UUID.
    public void tickAirDefense(VehicleAutomationController automation) {
        LivingEntity operator = operator(automation);
        if (!(level() instanceof ServerLevel server) || operator == null || isWreck() || isRemoved()) {
            clearContact();
            return;
        }
        var turret = turretRuntime(TURRET);
        var weapon = getGunData(MISSILE);
        var definition = computed().weapons().get(MISSILE);
        var seek = definition == null ? null : definition.getSeekInfo();
        if (turret == null || turret.getBurned()
                || turret.getDamaged() || weapon == null || seek == null || getEnergy() < seek.getSeekEnergyCost()) {
            clearContact();
            return;
        }

        if (weapon.ammo.get() == 0) {
            clearContact();
            if (weapon.shouldStartReloading(getAmmoSupplier())) {
                modifyGunData(MISSILE, data -> data.startReload());
            }
            return;
        }

        if (contact != null && !eligible(server, operator, contact, seek)) clearContact();
        if (contact == null) {
            if (tickCount % Math.max(1, seek.getSeekIterative()) != 0) return;
            double best = Double.POSITIVE_INFINITY;
            for (Entity candidate : EntitySnapshotCache.entities(server, tickCount)) {
                if (!(candidate instanceof VehicleEntity aircraft) || !aircraft.isAerialVehicle()) continue;
                double distance = distanceToSqr(aircraft);
                if (distance < best && eligible(server, operator, aircraft, seek)) {
                    best = distance;
                    contact = aircraft;
                }
            }
            if (contact == null) return;
        }

        Vec3 offset = contact.getBoundingBox().getCenter().subtract(position());
        // Keep the rail above its physical stop, even for aircraft flying below a hilltop site.
        var range = turretPitchRangeFor(turret);
        double elevation = Math.atan2(offset.y, offset.horizontalDistance());
        double pitch = Math.max(Math.toRadians(-range.getSecond()), Math.min(Math.toRadians(-range.getFirst()), elevation));
        Vec3 horizontal = new Vec3(offset.x, 0, offset.z).normalize();
        if (horizontal.lengthSqr() == 0) {
            Vec3 forward = getShootVec(MISSILE, 1f);
            horizontal = new Vec3(forward.x, 0, forward.z).normalize();
        }
        Vec3 aim = horizontal.scale(Math.cos(pitch)).add(0, Math.sin(pitch), 0);
        turretAutoAimFromVector(aim, TURRET);
        if (aim.dot(getShootVec(MISSILE, 1f).normalize()) < 0.997) {
            lockTicks = 0;
            return;
        }
        if (++lockTicks >= weapon.get(GunProp.SEEK_TIME) && weapon.canShoot(getAmmoSupplier())) {
            vehicleShoot(operator, MISSILE, contact.getUUID(), null);
            clearContact();
        }
    }

    private void clearContact() {
        contact = null;
        lockTicks = 0;
    }

    private boolean eligible(ServerLevel server, LivingEntity operator, VehicleEntity target, SeekInfo seek) {
        if (!EntitySnapshotCache.isUsable(server, target) || !target.isAerialVehicle()
                || target.onGround() || target.isInWater() || !TargetAdmission.passesRange(this, target, seek)
                || !TargetAdmission.passesIdentity(this, target) || protectedTarget(operator, target)) return false;
        for (Entity crew : target.getIndirectPassengers()) {
            if (protectedTarget(operator, crew)) return false;
        }
        double height = heightAboveSurface(server, target);
        if (!Double.isFinite(height)) return false;
        if (height > CLEAR_ALTITUDE) return true;
        Vec3 from = getShootPos(MISSILE, 1f);
        Vec3 to = target.getBoundingBox().getCenter();
        // A long ray must never cause the server to generate missing terrain.
        boolean loaded = BlockGetter.traverseBlocks(from.scale(1.0 / 16), to.scale(1.0 / 16), server,
                (level, pos) -> level.getChunkSource().getChunkNow(pos.getX(), pos.getZ()) == null ? Boolean.FALSE : null,
                level -> Boolean.TRUE);
        return loaded && TowerAI.TargetValidator.checkLineOfSight(this, target, from);
    }

    private boolean protectedTarget(LivingEntity operator, Entity entity) {
        if (operator instanceof TerroristEntity gunner) {
            return BattleOrders.allies(gunner, entity)
                    || entity instanceof Player player && (player.isCreative() || player.isSpectator());
        }
        return entity == operator || entity.isAlliedTo(operator) || TowerAI.TeamResolver.isFriendly(this, entity);
    }

    public static double heightAboveSurface(ServerLevel level, Entity entity) {
        var pos = entity.blockPosition();
        var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null) return Double.NaN;
        return entity.getY() - (chunk.getHeight(Heightmap.Types.WORLD_SURFACE, pos.getX() & 15, pos.getZ() & 15) + 1);
    }
}
