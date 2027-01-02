package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.entity.vehicle.base.AutoAimableEntity;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.tools.EntityFindUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** 0.8.9.1 manages ownership, target selection and crew takeover through AutoAimableEntity. */
public final class S75DvinaEntity extends AutoAimableEntity {
    public S75DvinaEntity(EntityType<?> type, Level level) {
        super(type, level);
    }

    @Override
    public boolean basicEnemyFilter(Entity target) {
        if (!(target instanceof VehicleEntity aircraft) || aircraft.isWreck() || aircraft.onGround()
                || aircraft.isInWater() || !super.basicEnemyFilter(target)) return false;
        return switch (aircraft.getVehicleType()) {
            case AIRPLANE, HELICOPTER, DRONE, AIRSHIP -> true;
            default -> false;
        };
    }

    @Override
    public boolean basicEnemyProjectileFilter(Projectile projectile) {
        return false;
    }

    @Override
    public void vehicleShoot(LivingEntity operator, String weapon, Vec3 point) {
        if (!isVehicle() && getActive() && level() instanceof ServerLevel server) {
            var target = EntityFindUtil.findEntity(server, getTargetUUID());
            if (target != null && basicEnemyFilter(target)) {
                super.vehicleShoot(operator, weapon, target.getUUID(), point);
            }
            return;
        }
        super.vehicleShoot(operator, weapon, point);
    }
}
