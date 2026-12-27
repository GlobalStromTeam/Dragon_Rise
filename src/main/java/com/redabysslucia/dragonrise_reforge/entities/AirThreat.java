package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

/** Only track aircraft the server has already loaded, including aircraft above build height. */
@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID)
public final class AirThreat {
    private static final Map<Level, Set<VehicleEntity>> AIRCRAFT = new IdentityHashMap<>();

    @SubscribeEvent public static void joined(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof VehicleEntity vehicle
                && vehicle.isAerialVehicle())
            AIRCRAFT.computeIfAbsent(vehicle.level(), ignored -> new HashSet<>()).add(vehicle);
    }

    @SubscribeEvent public static void left(EntityLeaveLevelEvent event) {
        if (!(event.getEntity() instanceof VehicleEntity vehicle) || event.getLevel().isClientSide()) return;
        var aircraft = AIRCRAFT.get(event.getLevel());
        if (aircraft != null) aircraft.remove(vehicle);
    }

    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (!event.getLevel().isClientSide()) AIRCRAFT.remove(event.getLevel());
    }

    static Iterable<VehicleEntity> loaded(Level level) {
        return AIRCRAFT.getOrDefault(level, Set.of());
    }

    static boolean airborne(LivingEntity target) {
        return target.getRootVehicle() instanceof VehicleEntity v && v.isAerialVehicle() && !v.onGround() && !v.isWreck();
    }

    static boolean nearby(TerroristEntity observer) {
        var aircraft = AIRCRAFT.get(observer.level());
        if (aircraft == null) return false;
        var origin = observer.getRootVehicle();
        for (var plane : aircraft) {
            double dy = plane.getY() - origin.getY();
            if (dy < 5 || dy > 240 || plane.isRemoved() || plane.isWreck() || plane.getHealth() <= 0 || plane.onGround()) continue;
            // The support plane orbits 150 blocks from the call. Include the far side of its ground search area.
            double dx = plane.getX() - origin.getX(), dz = plane.getZ() - origin.getZ();
            if (dx*dx + dz*dz > 280*280) continue;
            if (plane.getActiveDriver() instanceof LivingEntity pilot && pilot.isAlive()
                    && BattleOrders.opponent(observer, pilot, pilot instanceof Player || pilot instanceof PeacekeeperEntity))
                return true;
        }
        return false;
    }

    private AirThreat() {}
}
