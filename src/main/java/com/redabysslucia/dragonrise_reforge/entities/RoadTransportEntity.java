package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.util.VehiclePowertrain;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Keep SBW's wheel/track handling, with separate road and swimming speeds. */
public final class RoadTransportEntity extends VehicleEntity {
    private final double swimKmh;

    public RoadTransportEntity(EntityType<?> type, Level level, double swimKmh) {
        super(type, level);
        this.swimKmh = swimKmh;
    }

    @Override
    public void baseTick() {
        super.baseTick();
        if (isWreck() || !hasTurret() || getNthEntity(getTurretControllerIndex()) != null) return;
        setTurretYRot(Mth.approachDegrees(getTurretYRot(), 0.0f, getTurretTurnYSpeed()));
        setTurretXRot(Mth.approach(getTurretXRot(), 0.0f, getTurretTurnXSpeed()));
    }

    @Override
    public void travel() {
        super.travel();
        if (getEngineInfo() == null || !isVehicle()) return;

        // SBW applies a further sprint multiplier. Use the same road limit as the gear table.
        boolean swimming = isInWater() && !onGround();
        if (!onGround() && !swimming) return;
        double limit = (swimming ? swimKmh : VehiclePowertrain.topKmh(this)) / 72.0;
        Vec3 motion = getDeltaMovement();
        double speed = motion.horizontalDistance();
        if (speed > limit) {
            double scale = limit / speed;
            setDeltaMovement(motion.x * scale, motion.y, motion.z * scale);
        }
    }
}
