package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import org.joml.Matrix4d;

public class PumaEntity extends VehicleEntity {
    public PumaEntity(EntityType<PumaEntity> type, Level level) {
        super(type, level);
        getPositionTransform().put("GunnerSight", this::gunnerSightTransform);
        getPositionTransform().put("MissileRack", this::missileRackTransform);
    }

    private Matrix4d gunnerSightTransform(float partialTicks) {
        float pitch = Mth.lerp(partialTicks, getTurretXRotO(), getTurretXRot());
        float elevation = Mth.clamp(-pitch, getTurretMinPitch(), getTurretMaxPitch());
        // The square optic's pivot in turret-local blocks, matching move_gunner_sight.
        return getTurretTransform(partialTicks).translate(0.258776, 0.538129, 1.099121)
                .rotateX(Math.toRadians(-elevation));
    }

    public float missileRackElevation(float partialTicks) {
        float pitch = Mth.lerp(partialTicks, getTurretXRotO(), getTurretXRot());
        return Mth.clamp(-pitch, 0f, 30f);
    }

    private Matrix4d missileRackTransform(float partialTicks) {
        // Side hinge relative to the turret pivot, in blocks.
        return getTurretTransform(partialTicks).translate(1.440653, 0.411798, 0.343577)
                .rotateX(Math.toRadians(-missileRackElevation(partialTicks)));
    }
}
