package com.redabysslucia.dragonrise_reforge.client.renderer.entity;

import com.atsuishio.superbwarfare.client.model.entity.VehicleModelInstance;
import com.mojang.blaze3d.vertex.PoseStack;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.util.Mth;

public class PumaRenderer extends AnimatedTrackedVehicleRenderer<VehicleEntity> {
    public PumaRenderer(EntityRendererProvider.Context context) {
        super(context, "puma");
    }

    @Override
    public void transformCustomModelPart(VehicleEntity entity, VehicleModelInstance model,
                                         PoseStack stack, float yaw, float partialTicks) {
        super.transformCustomModelPart(entity, model, stack, yaw, partialTicks);
        var barrel = model.getBone("barrel");
        var sight = model.getBone("move_gunner_sight");
        if (barrel != null && sight != null) sight.rotation.set(barrel.rotation);

        var rack = model.getBone("move_missile_rack");
        if (rack != null) rack.rotation.rotationX(Mth.clamp(-entity.getTurretPitch(partialTicks), 0f, 30f) * Mth.DEG_TO_RAD);

        var launcher = entity.getGunData("Missile");
        int rounds = launcher == null ? 0 : launcher.ammo.get();
        for (int slot = 0; slot < 2; slot++) {
            var round = model.getBone("move_spike_" + slot);
            if (round != null) round.visible = slot < rounds;
        }
    }
}
