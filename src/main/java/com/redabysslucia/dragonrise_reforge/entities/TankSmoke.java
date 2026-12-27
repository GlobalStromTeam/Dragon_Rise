package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.entity.projectile.SmokeDecoyEntity;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.IdentityHashMap;

/** Server thread only. Keep references to the actual moving decoys, never tickets or cached sight results. */
@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID)
public final class TankSmoke {
    private static final IdentityHashMap<Level, ArrayList<SmokeDecoyEntity>> ACTIVE = new IdentityHashMap<>();
    // Use SBW's 8-block smoke radius around the point of emission, including low lines below the launcher.
    private static final double RADIUS = 8;

    private TankSmoke() {}

    public static void add(SmokeDecoyEntity smoke) {
        if (smoke.level() instanceof ServerLevel level) {
            var list = ACTIVE.computeIfAbsent(level, unused -> new ArrayList<>());
            if (!list.contains(smoke)) list.add(smoke);
        }
    }

    public static void remove(SmokeDecoyEntity smoke) {
        var list = ACTIVE.get(smoke.level());
        if (list != null && list.remove(smoke) && list.isEmpty()) ACTIVE.remove(smoke.level());
    }

    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) ACTIVE.remove(level);
    }

    static boolean applies(LivingEntity crew, VehicleEntity tank) {
        return !ACTIVE.isEmpty() && crew instanceof TerroristEntity && tank.getType() == ModEntities.T55A.get()
                && ACTIVE.containsKey(tank.level());
    }

    static boolean obscured(LivingEntity crew, VehicleEntity tank, Vec3 point) {
        if (!applies(crew, tank)) return false;
        String sight = PatrolTankEntity.gunner(crew, tank) ? TankGunnerGoal.WEAPON : "MachineGun";
        return blocks(crew, tank, tank.getShootPos(sight, 1f), point);
    }

    static boolean blocks(LivingEntity crew, VehicleEntity tank, Vec3 from, Vec3 to) {
        if (!applies(crew, tank)) return false;
        var clouds = ACTIVE.get(tank.level());
        double dx = to.x-from.x, dy = to.y-from.y, dz = to.z-from.z;
        double length2 = dx*dx + dy*dy + dz*dz;
        for (int i = 0; i < clouds.size(); i++) {
            var smoke = clouds.get(i);
            if (smoke.isRemoved() || !smoke.getReleaseSmoke() || smoke.tickCount < smoke.getIgniteTime()
                    || smoke.tickCount > smoke.getLife()) continue;
            double x = smoke.getX()-from.x, y = smoke.getY()-from.y, z = smoke.getZ()-from.z;
            // Distance to the finite segment. Smoke beyond the target must not mask the entire bearing.
            double t = length2 == 0 ? 0 : Math.max(0, Math.min(1, (x*dx + y*dy + z*dz) / length2));
            x -= dx*t;
            y -= dy*t;
            z -= dz*t;
            if (x*x + y*y + z*z <= RADIUS*RADIUS) return true;
        }
        return false;
    }
}
