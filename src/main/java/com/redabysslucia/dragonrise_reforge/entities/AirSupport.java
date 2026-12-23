package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.data.gun.GunProp;
import com.atsuishio.superbwarfare.api.physics.VehiclePhysicsApi;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.tools.RangeTool;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;

/** A timed AC-130 crew. SBW's native loiter owns flight. No player or target ever steers the orbit. */
public final class AirSupport {
    private static final String OWNER = "DragonRiseSupportOwner", END = "DragonRiseSupportEnd";
    private static final String PLANE = "DragonRiseSupportPlane";
    private static final int RADIUS = 52;
    private static final String GUN = "Cannon40";
    private TerroristEntity target;
    private int scan, shot;

    /** Returns null on failure, so the radio can settle the existing points account after boarding. */
    @Nullable
    public static AC130Entity call(ServerPlayer player, int seconds) {
        if (player == null || !player.isAlive() || player.isSpectator() || seconds < 1 || seconds > 600) return null;
        var level = player.serverLevel();
        Vec3 center = player.position();
        if (!level.getEntitiesOfClass(AC130Entity.class, player.getBoundingBox().inflate(300),
                ac -> ac.getPersistentData().hasUUID(OWNER)
                        && player.getUUID().equals(ac.getPersistentData().getUUID(OWNER))).isEmpty()) return null;
        double altitude = Math.max(center.y, AirRaid.ground(level, center)) + 40;
        for (int i = 0; i < 16; i++) {
            double a = Math.PI * i / 8;
            Vec3 p = center.add(RADIUS * Math.cos(a), 0, RADIUS * Math.sin(a));
            if (!level.isPositionEntityTicking(BlockPos.containing(p))
                    || !level.getWorldBorder().isWithinBounds(BlockPos.containing(p))) return null;
            altitude = Math.max(altitude, AirRaid.ground(level, p) + 26);
        }
        if (altitude >= level.getMaxBuildHeight() - 15) return null;
        Vec3 start = new Vec3(center.x - RADIUS, altitude, center.z);
        var box = new AABB(start, start).inflate(21, 10, 21);
        if (!level.getWorldBorder().isWithinBounds(box)
                || !level.hasChunksAt(BlockPos.containing(box.minX, box.minY, box.minZ),
                        BlockPos.containing(box.maxX, box.maxY, box.maxZ))
                || !level.noCollision(box) || !level.getEntitiesOfClass(VehicleEntity.class, box).isEmpty()) return null;
        var plane = ModEntities.AC130.get().create(level);
        if (plane == null) return null;
        plane.moveTo(start.x, start.y, start.z, 0, 0);
        plane.setBodyRotationFromEuler(0, 0, -25);
        plane.setEnergy(plane.getMaxEnergy());
        plane.setPower(.6f);
        plane.setEngineStart(true);
        plane.setEngineStartOver(true);
        plane.setLoiterCenterX(center.x);
        plane.setLoiterCenterY(altitude);
        plane.setLoiterCenterZ(center.z);
        plane.setLoiterRadius(RADIUS);
        plane.setLoiterActive(true);
        plane.setLocked(true);
        var data = plane.getPersistentData();
        data.putBoolean("DragonRiseAirStart", true);
        data.putUUID(OWNER, player.getUUID());
        data.putLong(END, level.getGameTime() + seconds * 20L);
        if (!level.addFreshEntity(plane)) return null;
        if (!board(plane, level, 0) || !board(plane, level, 1)) {
            dismiss(plane);
            return null;
        }
        plane.setWeaponIndex(1, 1);
        if (!GUN.equals(plane.getGunName(1)) || plane.getGunData(GUN) == null) {
            dismiss(plane);
            return null;
        }
        plane.modifyGunData(GUN, g -> g.ammo.set(g.get(GunProp.MAGAZINE)));
        var stack = plane.getGunData(GUN).selectedAmmoConsumer().stack().copy();
        if (!stack.isEmpty()) {
            stack.setCount(Math.min(32, stack.getMaxStackSize()));
            plane.getInventory().setStackInSlot(0, stack);
        }
        return plane;
    }

    private static boolean board(AC130Entity plane, ServerLevel level, int seat) {
        var soldier = ModEntities.PEACEKEEPERS.get(PeacekeeperEntity.Uniform.CHINA).get().create(level);
        if (soldier == null) return false;
        soldier.moveTo(plane.getX(), plane.getY(), plane.getZ(), plane.getYRot(), 0);
        soldier.getPersistentData().putUUID(PLANE, plane.getUUID());
        soldier.addTag("dr_no_drop");
        if (plane.boardSeat(soldier, seat) && level.addFreshEntity(soldier)) return true;
        soldier.stopRiding();
        soldier.discard();
        return false;
    }

    static boolean crew(AC130Entity plane, Entity member) {
        return member instanceof PeacekeeperEntity && member.getPersistentData().hasUUID(PLANE)
                && member.getPersistentData().getUUID(PLANE).equals(plane.getUUID());
    }

    static boolean orphan(PeacekeeperEntity member) {
        return member.getPersistentData().hasUUID(PLANE)
                && (!(member.getVehicle() instanceof AC130Entity plane) || !crew(plane, member));
    }

    static void dismiss(AC130Entity plane) {
        if (!plane.getPersistentData().hasUUID(OWNER)) return;
        plane.getPersistentData().remove(OWNER);
        plane.setLoiterActive(false);
        plane.setLocked(false);
        for (var p : plane.getPassengers()) if (crew(plane, p)) {
            p.stopRiding();
            p.discard();
        }
        if (!plane.isVehicle()) plane.discard();
    }

    void tick(AC130Entity plane) {
        if (!(plane.level() instanceof ServerLevel level) || !plane.getPersistentData().hasUUID(OWNER)) return;
        if (plane.isRemoved() || plane.isWreck() || plane.getHealth() <= 0 || plane.getEnergy() <= 0
                || level.getGameTime() >= plane.getPersistentData().getLong(END)
                || !crew(plane, plane.getActiveDriver()) || !plane.getActiveDriver().isAlive()
                || !crew(plane, plane.getNthEntity(1)) || !plane.getNthEntity(1).isAlive()
                || !level.isPositionEntityTicking(BlockPos.containing(plane.position().add(plane.getDeltaMovement().scale(3))))) {
            dismiss(plane);
            return;
        }
        AirRaid.launch(plane, 28);
        trim(plane);
        var gunner = (PeacekeeperEntity) plane.getNthEntity(1);
        Vec3 muzzle = plane.getShootPos(1, 1);
        if (!eligible(plane, gunner, target, muzzle)) target = null;
        if (plane.tickCount >= scan) {
            scan = plane.tickCount + 8;
            var center = new Vec3(plane.getLoiterCenterX(), plane.getLoiterCenterY(), plane.getLoiterCenterZ());
            var contacts = level.getEntitiesOfClass(TerroristEntity.class, new AABB(center, center).inflate(88, 128, 88),
                    enemy -> enemy.isAlive() && enemy.distanceToSqr(muzzle) < 146 * 146);
            // Test the expensive visibility and friendly-fire checks in priority order.
            contacts.sort(Comparator.comparingDouble(t -> t.distanceToSqr(center) * (t == target ? .6 : 1)));
            target = contacts.stream().filter(t -> eligible(plane, gunner, t, muzzle)).findFirst().orElse(null);
        }
        var gun = plane.getGunData(GUN);
        if (gun == null) return;
        if (gun.shouldStartReloading(plane)) gun.startReload();
        if (target == null || plane.tickCount < shot || !gun.canShoot(plane.getAmmoSupplier())) return;
        var body = target.getRootVehicle();
        Vec3 point = CombatSenses.aimPoint(body);
        var aim = RangeTool.calculateFiringSolution(muzzle, point, body.getDeltaMovement(),
                plane.getProjectileVelocity(GUN), plane.getProjectileGravity(GUN)).normalize();
        gunner.setYRot((float)Math.toDegrees(Math.atan2(-aim.x, aim.z)));
        gunner.setYHeadRot(gunner.getYRot());
        gunner.setXRot((float)Math.toDegrees(Math.atan2(-aim.y, aim.horizontalDistance())));
        Vec3 barrel = plane.getShootVec(gunner, 1).normalize();
        if (barrel.dot(aim) < .999 || !GUN.equals(plane.getGunName(1))
                || unsafe(plane, gunner, muzzle, point)
                || unsafe(plane, gunner, muzzle, muzzle.add(barrel.scale(muzzle.distanceTo(point))))) return;
        plane.vehicleShoot(gunner, body.getUUID(), point);
        shot = plane.tickCount + Math.max(20, (int)Math.ceil(1200.0 / Math.max(1, plane.vehicleWeaponRpm(GUN))));
    }

    // SBW's flight director supplies yaw, bank, pitch, throttle and terrain avoidance.
    // Its 34-degree bank limit at cruise produces a turn wider than the active chunks.
    // Dampen radial drift and excess speed without moving the orbit or writing the pose.
    private static void trim(AC130Entity plane) {
        if (!plane.getLoiterActive() || plane.onGround() || plane.getMainEngineDamaged()
                || plane.getHealth() < plane.getMaxHealth() * .2) return;
        Vec3 v = VehiclePhysicsApi.getVelocityMps(plane);
        if (v == null || v.horizontalDistance() < 8) return;
        var offset = new Vec3(plane.getX() - plane.getLoiterCenterX(), 0, plane.getZ() - plane.getLoiterCenterZ());
        var out = offset.normalize();
        var tangent = new Vec3(out.z, 0, -out.x);
        double error = offset.length() - plane.getLoiterRadius();
        double radial = Mth.clamp(-error * 1.3 - v.dot(out) * 2.1, -24, 12);
        double drag = Mth.clamp((v.dot(tangent) - 25) * 2, 0, 18);
        double lift = Mth.clamp((plane.getLoiterCenterY() - plane.getY()) * .9 - v.y * 1.6, -5, 12);
        Vec3 correction = out.scale(radial).subtract(tangent.scale(drag)).add(0, lift, 0);
        VehiclePhysicsApi.applyImpulse(plane, correction.scale(plane.getMass() * 1000 / 20));
    }

    static boolean eligible(AC130Entity plane, PeacekeeperEntity gunner, TerroristEntity enemy, Vec3 muzzle) {
        if (enemy == null || !enemy.isAlive() || enemy.level() != plane.level() || !gunner.canAttack(enemy)
                || enemy.isSpectator() || enemy.isFallFlying() || BattleOrders.allies(gunner, enemy)) return false;
        var body = enemy.getRootVehicle();
        if (body == plane || body instanceof Player || body instanceof VehicleEntity v && (v.isAerialVehicle() || v.isWreck())
                || body.getPassengers().stream().anyMatch(p -> p instanceof Player || p instanceof PeacekeeperEntity)) return false;
        var point = CombatSenses.aimPoint(body);
        return point.y < muzzle.y - 4 && point.distanceToSqr(muzzle) < 144 * 144
                && CombatSenses.clear(plane, muzzle, point) && !unsafe(plane, gunner, muzzle, point);
    }

    private static boolean unsafe(AC130Entity plane, PeacekeeperEntity gunner, Vec3 start, Vec3 point) {
        for (var person : plane.level().getEntitiesOfClass(LivingEntity.class, new AABB(start, point).inflate(8),
                e -> e.isAlive() && !e.isSpectator() && e.getRootVehicle() != plane
                        && (e instanceof Player || e instanceof PeacekeeperEntity || BattleOrders.allies(gunner, e)))) {
            var body = person.getRootVehicle();
            var bounds = body.getBoundingBox().expandTowards(body.getDeltaMovement().scale(5)).inflate(1);
            if (bounds.distanceToSqr(point) < 7 * 7 || bounds.clip(start, point).isPresent()) return true;
        }
        return false;
    }
}
