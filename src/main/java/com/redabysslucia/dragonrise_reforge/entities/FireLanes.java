package com.redabysslucia.dragonrise_reforge.entities;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The shooter yields first, even if a squadmate is still moving out of the line. */
final class FireLanes {
    private FireLanes() {}

    static boolean blocked(PathfinderMob shooter, Vec3 from, Vec3 end, double blast) {
        var bounds = new AABB(from, end).inflate(Math.max(1.5, blast));
        for (var ally : shooter.level().getEntitiesOfClass(LivingEntity.class, bounds, a -> BattleOrders.allies(shooter, a))) {
            if (ally == shooter || !ally.isAlive() || ally.getRootVehicle() == shooter.getRootVehicle()) continue;
            var body = ally.getRootVehicle();
            AABB swept = body.getBoundingBox().expandTowards(body.getDeltaMovement().scale(2)).inflate(0.24);
            if (blast > 0 && swept.distanceToSqr(end) < blast * blast) return true;
            if (!swept.contains(from) && swept.clip(from, end).isEmpty()) continue;
            if (!shooter.isPassenger() && body instanceof PatrolTankEntity tank && !tank.getOBBs().isEmpty()) {
                // SBW's broad-phase box includes empty space beside the cannon. Check the
                // actual parts at their current and predicted positions before allowing a shot.
                Vec3 motion = tank.getDeltaMovement();
                if (tank.clipVehicleParts(from, end) != null) return true;
                if (motion.lengthSqr() > .0001 && (tank.clipVehicleParts(from.subtract(motion), end.subtract(motion)) != null
                        || tank.clipVehicleParts(from.subtract(motion.scale(2)), end.subtract(motion.scale(2))) != null)) return true;
                continue;
            }
            return true;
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
