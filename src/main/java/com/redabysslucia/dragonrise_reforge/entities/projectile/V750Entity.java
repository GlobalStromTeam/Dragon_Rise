package com.redabysslucia.dragonrise_reforge.entities.projectile;

import com.atsuishio.superbwarfare.entity.projectile.Ru9m336MissileEntity;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.tools.EntityFindUtil;
import com.redabysslucia.dragonrise_reforge.entities.S75DvinaEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class V750Entity extends Ru9m336MissileEntity {
    private static final float TURN_LIMIT = 2.5f;
    private static final float DOWNHILL_LIMIT = 1.25f;
    private static final int MASK_TICKS = 5;
    private static final double MASK_HEIGHT = 5;
    private int lowTicks;
    private float turnLimit = TURN_LIMIT;

    public V750Entity(EntityType<V750Entity> type, Level level) {
        super(type, level);
    }

    @Override
    public void turn(Vec3 direction, float speed) {
        super.turn(direction, Math.min(speed, turnLimit));
    }

    @Override
    public void tick() {
        if (level() instanceof ServerLevel server && !"none".equals(getTargetUUID()) && !isDistracted()) {
            var target = EntityFindUtil.findEntity(server, getTargetUUID());
            if (target instanceof VehicleEntity aircraft) {
                var sourceId = getSourceVehicleId$superbwarfare();
                var launcher = sourceId == null ? null : server.getEntity(sourceId);
                if (launcher != null) turnLimit = aircraft.getY() < launcher.getY() ? DOWNHILL_LIMIT : TURN_LIMIT;

                double clearance = S75DvinaEntity.heightAboveSurface(server, aircraft);
                lowTicks = clearance <= MASK_HEIGHT ? lowTicks + 1 : 0;
                Vec3 offset = aircraft.getBoundingBox().getCenter().subtract(position());
                boolean overshot = tickCount > 8 && getDeltaMovement().dot(offset) < 0;
                if (aircraft.isWreck() || lowTicks >= MASK_TICKS || overshot) {
                    setLostTarget(true);
                    setTargetUUID("none");
                    setTargetPos(null);
                }
            }
        }
        super.tick();
    }
}
