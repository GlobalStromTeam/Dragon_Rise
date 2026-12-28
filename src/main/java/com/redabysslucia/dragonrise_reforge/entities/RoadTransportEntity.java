package com.redabysslucia.dragonrise_reforge.entities;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** 水陆限速均由 SBW 读取 EngineInfo，水推速度使用 MaxWaterSpeed（米/秒）。 */
public final class RoadTransportEntity extends PatrolTankEntity {
    public RoadTransportEntity(EntityType<?> type, Level level) {
        super(type, level);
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
}
