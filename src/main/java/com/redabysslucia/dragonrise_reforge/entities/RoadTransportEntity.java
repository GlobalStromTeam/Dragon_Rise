package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.physics.water.AmphibiousWaterSpec;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** 陆地由 SBW 变速箱限速，水中只限制水上推进器，不直接改写刚体速度。 */
public final class RoadTransportEntity extends VehicleEntity {
    private final double swimKmh;

    public RoadTransportEntity(EntityType<?> type, Level level, double swimKmh) {
        super(type, level);
        this.swimKmh = swimKmh;
    }

    @Override
    public void tickTurrets() {
        var turret = mainTurretRuntime();
        if (!level().isClientSide && !isWreck() && turret != null && !turret.getDamaged()
                && getPassengers().stream().noneMatch(p -> seatControlsTurret(getSeatIndex(p), turret.getDef().getId()))) {
            turret.setYaw(Mth.approachDegrees(turret.getYaw(), 0f, turretYawSpeedFor(turret)));
            turret.setPitch(Mth.approach(turret.getPitch(), 0f, turretPitchSpeedFor(turret)));
            clampTurretRuntime(turret);
        }
        super.tickTurrets();
    }

    public AmphibiousWaterSpec limitWaterSpeed(AmphibiousWaterSpec spec) {
        if (spec == null) return null;
        double limit = Math.max(0.0, swimKmh) / 3.6;
        return spec.copy(spec.getVehicleId(), spec.getBuoyancyPointsLocal(), spec.getDesignDraftM(),
                Math.min(spec.getMaxForwardSpeedMps(), limit), Math.min(spec.getMaxBackwardSpeedMps(), limit),
                spec.getMaxYawRateRadPerS(), spec.getTracked());
    }
}
