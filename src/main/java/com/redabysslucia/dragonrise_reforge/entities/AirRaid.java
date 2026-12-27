package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.data.gun.GunProp;
import com.atsuishio.superbwarfare.api.physics.VehiclePhysicsApi;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Entry points for commands and KubeJS. Only sorties created here own their aircraft. */
public final class AirRaid {
    private static final String PILOT = "DragonRiseRaidPilot", PLANE = "DragonRiseRaidPlane";
    private static final String EXPIRES = "DragonRiseRaidExpires";
    static final String TARGET = "DragonRiseRaidTarget";

    private AirRaid() {}

    static boolean supports(VehicleEntity v) {
        return v instanceof Mi24pEntity || v instanceof Mi24vEntity || v instanceof Mig29mEntity;
    }

    @Nullable
    public static VehicleEntity spawn(ServerLevel level, String model, ServerPlayer target) {
        if (level == null || model == null || target == null || !target.isAlive() || target.level() != level
                || target.isSpectator() || target.isCreative() || level.getDifficulty() == Difficulty.PEACEFUL) return null;
        var type = switch (model) {
            case "mi24v" -> ModEntities.MI24V.get();
            case "mi24p" -> ModEntities.MI24P.get();
            case "mig29m" -> ModEntities.MIG29M.get();
            default -> null;
        };
        if (type == null) return null;
        boolean jet = model.equals("mig29m");
        Vec3 center = target.getRootVehicle().position();
        double angle = level.random.nextDouble() * Math.PI * 2;
        for (int i = 0; i < 16; i++, angle += Math.PI / 4) {
            Vec3 heading = new Vec3(Math.sin(angle), 0, Math.cos(angle));
            Vec3 start = center.subtract(heading.scale((jet ? 100 : 76) - (i / 8) * 20));
            if (!tickingCorridor(level, start, center)
                    || LoadedFlight.limit(level, center, start.subtract(center)) < 1) continue;
            double altitude = Math.max(center.y, ground(level, start)) + (jet ? 48 : 46);
            double ridge = PilotGoal.floorAhead(level, start, heading, Mth.ceil(start.distanceTo(center)));
            altitude = Math.max(altitude, ridge + (jet ? 28 : 18));
            if (altitude > level.getMaxBuildHeight() - 12 || altitude > center.y + 78) continue;
            Vec3 pos = new Vec3(start.x, altitude, start.z);
            var space = new AABB(pos, pos).inflate(11, 7, 11);
            if (!level.getWorldBorder().isWithinBounds(space)
                    || !level.hasChunksAt(BlockPos.containing(space.minX, space.minY, space.minZ),
                            BlockPos.containing(space.maxX, space.maxY, space.maxZ))
                    || !level.noCollision(space) || !level.getEntitiesOfClass(VehicleEntity.class, space).isEmpty()) continue;
            VehicleEntity plane = type.create(level);
            if (plane == null) return null;
            float yaw = Mth.wrapDegrees((float) -Math.toDegrees(angle));
            plane.moveTo(pos.x, pos.y, pos.z, yaw, 0);
            plane.setBodyRotationFromEuler(yaw, 0, 0);
            plane.setEnergy(plane.getMaxEnergy());
            if (jet) {
                airborne(plane);
            } else {
                plane.setEngineStart(true);
                plane.setEngineStartOver(true);
                plane.setPower(.066f);
            }
            if (!level.addFreshEntity(plane)) return null;
            if (!load(plane) || !crew(plane, target)) {
                plane.discard();
                return null;
            }
            return plane;
        }
        return null;
    }

    private static boolean tickingCorridor(ServerLevel level, Vec3 start, Vec3 end) {
        int steps = Mth.ceil(start.distanceTo(end) / 4);
        for (int i = 0; i <= steps; i++) {
            var pos = BlockPos.containing(start.lerp(end, (double)i / steps));
            if (!level.isPositionEntityTicking(pos)
                    || !level.areEntitiesLoaded(net.minecraft.world.level.ChunkPos.asLong(pos))) return false;
        }
        return true;
    }

    private static void airborne(VehicleEntity plane) {
        plane.setDeltaMovement(Vec3.directionFromRotation(0, plane.getYRot()).scale(1.95));
        plane.setPower(.45f);
        plane.setEngineStart(true);
        plane.setEngineStartOver(true);
        plane.setGearUp(true);
        plane.getPersistentData().putBoolean("DragonRiseAirStart", true);
    }

    static void patrol(Mig29mEntity plane) {
        if (plane.level() instanceof ServerLevel && plane.removeTag("dr_mig29m_start")
                && plane.getActiveDriver() instanceof TerroristEntity pilot && pilot.role == TerroristEntity.Role.PILOT) {
            airborne(plane);
            manage(plane, pilot);
        }
    }

    // Spark zeros velocities while waiting for terrain even after hasBody() becomes true.
    // The first integrated fall (more than one 60 Hz gravity step) signals readiness.
    static void launch(VehicleEntity plane, double speed) {
        var data = plane.getPersistentData();
        if (!data.getBoolean("DragonRiseAirStart")) return;
        var motion = VehiclePhysicsApi.getVelocityMps(plane);
        if (motion == null || motion.y > -.25 && (plane.tickCount < 6 || motion.horizontalDistance() < .5)) return;
        data.remove("DragonRiseAirStart");
        var forward = Vec3.directionFromRotation(0, plane.getYRot());
        VehiclePhysicsApi.applyImpulse(plane, forward.scale(plane.getMass() * 1000 * Math.max(0, speed - motion.dot(forward))));
    }

    static int ground(ServerLevel level, Vec3 p) {
        int x = Mth.floor(p.x), z = Mth.floor(p.z);
        var chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
        return chunk == null ? level.getMaxBuildHeight()
                : chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x & 15, z & 15) + 1;
    }

    private static boolean load(VehicleEntity plane) {
        boolean jet = plane instanceof Mig29mEntity;
        String name = jet ? "Pylon4" : "Rocket";
        int slot = jet ? 4 : 0;
        plane.setWeaponIndex(0, slot);
        if (!name.equals(plane.getGunName(0)) || plane.getGunData(name) == null) return false;
        plane.modifyGunData(name, g -> {
            if (jet) g.changeAmmoConsumer(2, plane.getAmmoSupplier());
            g.ammo.set(g.get(GunProp.MAGAZINE));
        });
        if (plane instanceof Mi24pEntity)
            plane.modifyGunData("Cannon", g -> g.ammo.set(g.get(GunProp.MAGAZINE)));
        return plane.getGunData(name).ammo.get() > 0 && (!jet || plane.getGunData(name).selectedAmmoType.get() == 2);
    }

    /** Null target means the operator supplied an existing hull, fuel and loadout. */
    static boolean crew(VehicleEntity plane, @Nullable ServerPlayer target) {
        if (!(plane.level() instanceof ServerLevel level) || !supports(plane) || plane.isWreck() || plane.isVehicle()
                || plane.getLocked() || plane.getHealth() <= 0 || !plane.isAlive()) return false;
        var pilot = ModEntities.TERRORIST_PILOT.get().create(level);
        if (pilot == null) return false;
        pilot.setPersistenceRequired();
        pilot.moveTo(plane.getX(), plane.getY(), plane.getZ(), plane.getYRot(), 0);
        if (!plane.boardSeat(pilot, 0) || plane.getActiveDriver() != pilot || !level.addFreshEntity(pilot)) {
            pilot.stopRiding();
            pilot.discard();
            return false;
        }
        if (target != null) {
            manage(plane, pilot);
            pilot.getPersistentData().putUUID(TARGET, target.getUUID());
        }
        return true;
    }

    private static void manage(VehicleEntity plane, TerroristEntity pilot) {
        plane.getPersistentData().putUUID(PILOT, pilot.getUUID());
        plane.getPersistentData().putLong(EXPIRES, plane.level().getGameTime() + 20 * 120);
        pilot.getPersistentData().putUUID(PLANE, plane.getUUID());
        pilot.addTag("dr_no_drop");
        plane.addTag("dr_air_raid");
    }

    static boolean orphan(TerroristEntity pilot) {
        var data = pilot.getPersistentData();
        return data.hasUUID(PLANE) && (pilot.getVehicle() == null
                || !pilot.getVehicle().getUUID().equals(data.getUUID(PLANE)));
    }

    static void maintain(VehicleEntity plane) {
        if (!(plane.level() instanceof ServerLevel level) || !plane.getPersistentData().hasUUID(PILOT)) return;
        launch(plane, 39);
        var data = plane.getPersistentData();
        var pilot = plane.getActiveDriver();
        if (level.getGameTime() >= data.getLong(EXPIRES) || plane.isWreck() || plane.getHealth() <= 0
                || pilot == null || !pilot.isAlive() || !pilot.getUUID().equals(data.getUUID(PILOT))
                || !level.isPositionEntityTicking(BlockPos.containing(plane.position().add(plane.getDeltaMovement().scale(3)))))
            dismiss(plane);
    }

    /** Idempotent. Never delete an externally supplied vehicle or a player who captured a raid aircraft. */
    public static boolean dismiss(Entity aircraft) {
        if (!(aircraft instanceof VehicleEntity plane) || !(plane.level() instanceof ServerLevel level)
                || !plane.getPersistentData().hasUUID(PILOT)) return false;
        var data = plane.getPersistentData();
        var pilot = level.getEntity(data.getUUID(PILOT));
        data.remove(PILOT);
        data.remove(EXPIRES);
        data.remove("DragonRiseAirStart");
        plane.removeTag("dr_air_raid");
        if (pilot instanceof TerroristEntity npc && npc.role == TerroristEntity.Role.PILOT
                && npc.getPersistentData().hasUUID(PLANE) && plane.getUUID().equals(npc.getPersistentData().getUUID(PLANE))) {
            npc.stopRiding();
            npc.discard();
        }
        if (!plane.isVehicle()) plane.discard();
        return true;
    }
}
