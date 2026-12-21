package com.redabysslucia.dragonrise_reforge.entities;

import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The shooter yields first, even if a squadmate is still moving out of the line. */
final class FireLanes {
    private FireLanes() {}

    static boolean blocked(PathfinderMob shooter, Vec3 from, Vec3 end, double blast) {
        var bounds = new AABB(from, end).inflate(Math.max(1.5, blast));
        for (var ally : shooter.level().getEntitiesOfClass(shooter.getClass(), bounds)) {
            if (ally == shooter || !ally.isAlive() || ally.getRootVehicle() == shooter.getRootVehicle()) continue;
            var body = ally.getRootVehicle();
            AABB swept = body.getBoundingBox().expandTowards(body.getDeltaMovement().scale(2)).inflate(0.24);
            if (swept.contains(from) || swept.clip(from, end).isPresent()
                    || blast > 0 && swept.distanceToSqr(end) < blast * blast) return true;
        }
        return false;
    }

    static boolean crosses(PathfinderMob other, Vec3 feet) {
        if (!(other instanceof ArmedNpc npc) || other.getTarget() == null) return false;
        if (!npc.combat().senses.hasFiringLane()) return false;
        var point = npc.combat().senses.lastSeen();
        var origin = other.getEyePosition();
        var space = new AABB(feet.x - .62, feet.y, feet.z - .62, feet.x + .62, feet.y + 1.95, feet.z + .62);
        return !space.contains(origin) && space.clip(origin, point).isPresent();
    }
}
