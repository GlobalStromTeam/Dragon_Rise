package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.api.event.ProjectileHitEvent;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import it.unimi.dsi.fastutil.ints.IntArraySet;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.WeakHashMap;

/** Server-only flybys. The level's spatial index supplies the candidates along the actual flight. */
@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID)
public final class CivilianNearMiss {
    private static final double RADIUS = 2.5;
    private static final Map<Level, IntOpenHashSet> PRESENT = new IdentityHashMap<>();
    private static final Map<Projectile, Flight> FLIGHTS = new WeakHashMap<>();

    private CivilianNearMiss() {}

    private static final class Flight {
        final IntArraySet heard = new IntArraySet();
        int impactTick = -1;
        Vec3 impact;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void joined(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide && event.getEntity() instanceof CivilianEntity civilian)
            PRESENT.computeIfAbsent(event.getLevel(), ignored -> new IntOpenHashSet()).add(civilian.getId());
    }

    @SubscribeEvent public static void left(EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide || !(event.getEntity() instanceof CivilianEntity civilian)) return;
        var present = PRESENT.get(event.getLevel());
        if (present != null && present.remove(civilian.getId()) && present.isEmpty()) PRESENT.remove(event.getLevel());
    }

    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (!event.getLevel().isClientSide()) PRESENT.remove(event.getLevel());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void sbwImpact(ProjectileHitEvent event) {
        impact(event.getProjectile(), event.getHitVec(),
                event instanceof ProjectileHitEvent.HitEntity hit ? hit.getTarget() : null);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void impact(ProjectileImpactEvent event) {
        HitResult result = event.getRayTraceResult();
        if (result.getType() != HitResult.Type.MISS
                && event.getImpactResult() != ProjectileImpactEvent.ImpactResult.SKIP_ENTITY)
            impact(event.getProjectile(), result.getLocation(),
                    result instanceof EntityHitResult hit ? hit.getEntity() : null);
    }

    private static void impact(Projectile shot, Vec3 point, Entity target) {
        if (shot.level().isClientSide || !PRESENT.containsKey(shot.level())) return;
        Flight flight = FLIGHTS.computeIfAbsent(shot, ignored -> new Flight());
        if (target instanceof CivilianEntity) flight.heard.add(target.getId());
        // A piercing bullet can report multiple hits before it finally stops.
        flight.impactTick = shot.tickCount;
        flight.impact = point;
    }

    /** Counts new witnesses, independently of the voice scheduler's cooldown and probability. */
    public static int sweep(Projectile shot) {
        Level level = shot.level();
        if (level.isClientSide || !PRESENT.containsKey(level) || shot instanceof FishingHook) return 0;
        Flight flight = FLIGHTS.get(shot);
        // SBW can discard a bullet at impact and still move its position the entire tick.
        Vec3 end = flight != null && flight.impactTick == shot.tickCount && shot.isRemoved()
                ? flight.impact : shot.position();
        Vec3 start = new Vec3(shot.xOld, shot.yOld, shot.zOld);
        Vec3 delta = end.subtract(start);
        double lengthSqr = delta.lengthSqr();
        // Ignore resting arrows, slow rolls, teleports and invalid coordinates.
        if (!(lengthSqr >= 0.25 && lengthSqr <= 1024 * 1024)) return 0;

        int count = 0;
        // Bound the search volume of diagonal shots without sampling points along the line.
        int segments = (int) Math.ceil(Math.sqrt(lengthSqr) / 32);
        Vec3 from = start;
        for (int i = 1; i <= segments; i++) {
            Vec3 to = i == segments ? end : start.lerp(end, (double) i / segments);
            var bounds = new AABB(from, to).inflate(RADIUS);
            for (CivilianEntity civilian : level.getEntitiesOfClass(CivilianEntity.class, bounds)) {
                if (!civilian.isAlive() || civilian == shot.getOwner()
                        || flight != null && flight.heard.contains(civilian.getId())) continue;
                AABB body = civilian.getBoundingBox();
                Vec3 center = body.getCenter();
                double t = center.subtract(start).dot(delta) / lengthSqr;
                // Wait for the pass, otherwise an approaching direct hit could trigger two reactions.
                if (t < 0 || t > 1) continue;
                Vec3 nearest = start.add(delta.scale(t));
                double distanceSqr = center.distanceToSqr(nearest);
                if (distanceSqr > RADIUS * RADIUS || body.contains(start) || body.clip(start, end).isPresent()
                        || !CombatSenses.clear(civilian, center, nearest)) continue;
                if (flight == null) flight = FLIGHTS.computeIfAbsent(shot, ignored -> new Flight());
                flight.heard.add(civilian.getId());
                CivilianReactions.nearMiss(civilian, shot, distanceSqr);
                count++;
            }
            from = to;
        }
        return count;
    }
}
