package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.data.gun.GunProp;
import com.atsuishio.superbwarfare.api.physics.VehiclePhysicsApi;
import com.atsuishio.superbwarfare.entity.vehicle.Ac130hEntity;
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

import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Timed crews for native AC-130Hs. Player-owned aircraft never enter the flight list. */
@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID)
public final class AirSupport {
    private static final String OWNER = "DragonRiseSupportOwner", END = "DragonRiseSupportEnd";
    private static final String PLANE = "DragonRiseSupportPlane";
    private static final int RADIUS = 150, HEIGHT = 150, GUNNER = 2;
    private static final String GUN = "Bofors";

    private static final TicketType<UUID> SUPPORT = TicketType.create("dragonrise_ac130h", UUID::compareTo, 60);
    private static final Map<ServerLevel, Map<UUID, AirSupport>> ACTIVE = new IdentityHashMap<>();
    private final Ac130hEntity aircraft;
    private Set<ChunkPos> held = Set.of();
    private long refresh;
    private TerroristEntity target;
    private int scan, shot;

    private AirSupport(Ac130hEntity aircraft) { this.aircraft = aircraft; }

    static boolean managed(Entity aircraft) {
        return aircraft instanceof Ac130hEntity && aircraft.getPersistentData().hasUUID(OWNER);
    }

    @SubscribeEvent
    public static void joined(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !managed(event.getEntity())) return;
        var plane = (Ac130hEntity) event.getEntity();
        ACTIVE.computeIfAbsent(level, ignored -> new HashMap<>()).put(plane.getUUID(), new AirSupport(plane));
    }

    @SubscribeEvent
    public static void left(EntityLeaveLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof Ac130hEntity ac)) return;
        release(level, ac);
    }

    private static void release(ServerLevel level, Ac130hEntity plane) {
        var flights = ACTIVE.get(level);
        if (flights == null) return;
        var flight = flights.remove(plane.getUUID());
        if (flight != null) for (var pos : flight.held)
            level.getChunkSource().removeRegionTicket(SUPPORT, pos, 3, plane.getUUID());
        if (flights.isEmpty()) ACTIVE.remove(level);
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) ACTIVE.remove(level);
    }

    @SubscribeEvent
    public static void tickFlights(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) return;
        var flights = ACTIVE.get(level);
        if (flights == null) return;
        for (var flight : List.copyOf(flights.values())) flight.tick(flight.aircraft);
    }

    // Keep a moving strip between the mission area and the aircraft ticking for projectiles.
    // Tickets have both explicit cleanup and a timeout. No permanent forced chunks.
    private void hold(ServerLevel level) {
        var center = new Vec3(aircraft.getLoiterCenterX(), aircraft.getY(), aircraft.getLoiterCenterZ());
        var next = new HashSet<ChunkPos>();
        for (int i = 0; i <= 5; i++)
            next.add(new ChunkPos(BlockPos.containing(aircraft.position().lerp(center, i / 5.0))));
        var future = aircraft.position().add(aircraft.getDeltaMovement().scale(22));
        next.add(new ChunkPos(BlockPos.containing(future)));
        for (var pos : next)
            level.getChunkSource().addRegionTicket(SUPPORT, pos, 3, aircraft.getUUID());
        for (var pos : held) if (!next.contains(pos))
            level.getChunkSource().removeRegionTicket(SUPPORT, pos, 3, aircraft.getUUID());
        held = next;
        refresh = level.getGameTime() + 8;
    }

    /** Returns null on failure, so the radio can settle the existing points account after boarding. */
    @Nullable
    public static Ac130hEntity call(ServerPlayer player, int seconds) {
        if (player == null || !player.isAlive() || player.isSpectator() || seconds < 1 || seconds > 600) return null;
        var level = player.serverLevel();
        Vec3 center = player.position();

        var active = ACTIVE.get(level);
        if (active != null && active.values().stream().anyMatch(f ->
                player.getUUID().equals(f.aircraft.getPersistentData().getUUID(OWNER)))) return null;
        double altitude = center.y + HEIGHT;
        Vec3 start = new Vec3(center.x - RADIUS, altitude, center.z);
        var box = new AABB(start, start).inflate(21, 10, 21);
        if (!level.getWorldBorder().isWithinBounds(new AABB(center, center).inflate(RADIUS + 21, 0, RADIUS + 21))
                || !net.minecraft.world.level.Level.isInSpawnableBounds(BlockPos.containing(start))) return null;
        for (int x = Mth.floor(box.minX) >> 4; x <= Mth.floor(box.maxX) >> 4; x++)
            for (int z = Mth.floor(box.minZ) >> 4; z <= Mth.floor(box.maxZ) >> 4; z++)
                level.getChunk(x, z);
        if (!level.noCollision(box) || !level.getEntitiesOfClass(VehicleEntity.class, box).isEmpty()) return null;
        var plane = com.atsuishio.superbwarfare.init.ModEntities.AC_130H.get().create(level);
        if (plane == null) return null;
        plane.moveTo(start.x, start.y, start.z, 0, 0);
        plane.setBodyRotationFromEuler(0, 0, -25);
        plane.setGearUp(true);
        plane.setDeltaMovement(0, 0, 1.4);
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
        if (!board(plane, level, 0) || !board(plane, level, GUNNER)) {
            dismiss(plane);
            return null;
        }
        plane.setWeaponIndex(GUNNER, 0);
        if (!GUN.equals(plane.getGunName(GUNNER)) || plane.getGunData(GUN) == null) {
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

    private static boolean board(Ac130hEntity plane, ServerLevel level, int seat) {
        var soldier = ModEntities.PEACEKEEPERS.get(PeacekeeperEntity.Uniform.CHINA).get().create(level);
        if (soldier == null) return false;
        soldier.setPersistenceRequired();
        soldier.moveTo(plane.getX(), plane.getY(), plane.getZ(), plane.getYRot(), 0);
        soldier.getPersistentData().putUUID(PLANE, plane.getUUID());
        soldier.addTag("dr_no_drop");
        if (plane.boardSeat(soldier, seat) && level.addFreshEntity(soldier)) return true;
        soldier.stopRiding();
        soldier.discard();
        return false;
    }

    static boolean crew(Ac130hEntity plane, Entity member) {
        return member instanceof PeacekeeperEntity && member.getPersistentData().hasUUID(PLANE)
                && member.getPersistentData().getUUID(PLANE).equals(plane.getUUID());
    }

    static boolean orphan(PeacekeeperEntity member) {
        return member.getPersistentData().hasUUID(PLANE)
                && (!(member.getVehicle() instanceof Ac130hEntity plane) || !crew(plane, member));
    }

    static void dismiss(Ac130hEntity plane) {
        if (!(plane.level() instanceof ServerLevel level) || !managed(plane)) return;
        plane.getPersistentData().remove(OWNER);
        plane.getPersistentData().remove(END);
        plane.getPersistentData().remove("DragonRiseAirStart");
        release(level, plane);
        plane.setLoiterActive(false);
        plane.setLocked(false);
        for (var p : plane.getPassengers()) if (crew(plane, p)) {
            p.stopRiding();
            p.discard();
        }
        if (!plane.isVehicle()) plane.discard();
    }

    private void tick(Ac130hEntity plane) {
        if (!(plane.level() instanceof ServerLevel level) || !plane.getPersistentData().hasUUID(OWNER)) return;
        if (plane.isRemoved() || plane.isWreck() || plane.getHealth() <= 0 || plane.getEnergy() <= 0
                || level.getGameTime() >= plane.getPersistentData().getLong(END)
                || !crew(plane, plane.getActiveDriver()) || !plane.getActiveDriver().isAlive()
                || !crew(plane, plane.getNthEntity(GUNNER)) || !plane.getNthEntity(GUNNER).isAlive()
                || !plane.getLoiterActive()) {
            dismiss(plane);
            return;
        }
        if (level.getGameTime() >= refresh) hold(level);
        if (plane.tickCount < 2) return;
        AirRaid.launch(plane, 28);
        trim(plane);
        var gunner = (PeacekeeperEntity) plane.getNthEntity(GUNNER);
        Vec3 muzzle = plane.getShootPos(GUN, 1);
        if (!eligible(plane, gunner, target, muzzle)) target = null;
        if (plane.tickCount >= scan) {
            scan = plane.tickCount + 8;
            var center = new Vec3(plane.getLoiterCenterX(), plane.getLoiterCenterY() - HEIGHT, plane.getLoiterCenterZ());
            var contacts = level.getEntitiesOfClass(TerroristEntity.class, new AABB(center, center).inflate(88, 128, 88),
                    enemy -> enemy.isAlive() && enemy.distanceToSqr(muzzle) < 300 * 300);
            // Test the expensive visibility and friendly-fire checks in priority order.
            contacts.sort(Comparator.comparingDouble(t -> t.distanceToSqr(center) * (t == target ? .6 : 1)));
            target = contacts.stream().filter(t -> eligible(plane, gunner, t, muzzle)).findFirst().orElse(null);
        }
        var gun = plane.getGunData(GUN);
        if (gun == null) return;
        if (gun.shouldStartReloading(plane)) gun.startReload();
        var turret = plane.turretRuntime("bofors");
        if (target == null || turret == null || turret.getDamaged()) return;
        var body = target.getRootVehicle();
        Vec3 point = CombatSenses.aimPoint(body);
        // SBW returns a velocity. The turret consumes a unit world direction.
        var aim = RangeTool.calculateFiringSolution(muzzle, point, body.getDeltaMovement(),
                plane.getProjectileVelocity(GUN), plane.getProjectileGravity(GUN)).normalize();
        plane.turretAutoAimFromVector(aim, "bofors");
        if (plane.tickCount < shot || !gun.canShoot(plane.getAmmoSupplier())) return;
        Vec3 barrel = plane.getShootVec(GUN, 1).normalize();
        if (barrel.dot(aim) < .9999 || !GUN.equals(plane.getGunName(GUNNER))
                || unsafe(plane, gunner, muzzle, point)
                || unsafe(plane, gunner, muzzle, muzzle.add(barrel.scale(muzzle.distanceTo(point))))) return;
        plane.vehicleShoot(gunner, GUN, body.getUUID(), point);
        shot = plane.tickCount + Math.max(20, (int)Math.ceil(1200.0 / Math.max(1, plane.vehicleWeaponRpm(GUN))));
    }

    // SBW's flight director supplies yaw, bank, pitch, throttle and terrain avoidance.
    // Its bank limit at cruise produces a turn wider than the requested orbit.
    // Dampen radial drift and excess speed without moving the orbit or writing the pose.
    private static void trim(Ac130hEntity plane) {
        if (!plane.getLoiterActive() || plane.onGround() || plane.getMainEngineDamaged()
                || plane.getHealth() < plane.getMaxHealth() * .2) return;
        Vec3 v = VehiclePhysicsApi.getVelocityMps(plane);
        if (v == null || v.horizontalDistance() < 8) return;
        var offset = new Vec3(plane.getX() - plane.getLoiterCenterX(), 0, plane.getZ() - plane.getLoiterCenterZ());
        var out = offset.normalize();
        var tangent = new Vec3(out.z, 0, -out.x);
        double error = offset.length() - plane.getLoiterRadius();
        double radial = Mth.clamp(-v.dot(tangent) * v.dot(tangent) / RADIUS - error * 1.3 - v.dot(out) * 2.1, -24, 12);
        double drag = Mth.clamp((v.dot(tangent) - 25) * 2, 0, 18);
        double lift = Mth.clamp((plane.getLoiterCenterY() - plane.getY()) * .9 - v.y * 1.6, -5, 12);
        Vec3 correction = out.scale(radial).subtract(tangent.scale(drag)).add(0, lift, 0);
        VehiclePhysicsApi.applyImpulse(plane, correction.scale(plane.getMass() * 1000 / 20));
    }

    static boolean eligible(Ac130hEntity plane, PeacekeeperEntity gunner, TerroristEntity enemy, Vec3 muzzle) {
        if (enemy == null || !enemy.isAlive() || enemy.level() != plane.level() || !gunner.canAttack(enemy)
                || enemy.isSpectator() || enemy.isFallFlying() || BattleOrders.allies(gunner, enemy)) return false;
        var body = enemy.getRootVehicle();
        if (body == plane || body instanceof Player || body instanceof VehicleEntity v && (v.isAerialVehicle() || v.isWreck())
                || body.getPassengers().stream().anyMatch(p -> p instanceof Player || p instanceof PeacekeeperEntity)) return false;
        var point = CombatSenses.aimPoint(body);
        return point.y < muzzle.y - 4 && point.distanceToSqr(muzzle) < 300 * 300
                && CombatSenses.clear(plane, muzzle, point) && !unsafe(plane, gunner, muzzle, point);
    }

    private static boolean unsafe(Ac130hEntity plane, PeacekeeperEntity gunner, Vec3 start, Vec3 point) {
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
