package com.redabysslucia.dragonrise_reforge.client.renderer.entity;

import com.atsuishio.superbwarfare.client.model.entity.VehicleModelInstance;
import com.mojang.blaze3d.vertex.PoseStack;
import com.redabysslucia.dragonrise_reforge.client.secondarymotion.VehicleSecondaryMotionRuntime;
import com.redabysslucia.dragonrise_reforge.entities.PumaEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.util.Mth;

public class PumaRenderer extends AnimatedTrackedVehicleRenderer<PumaEntity> {
    public PumaRenderer(EntityRendererProvider.Context context) {
        super(context, "puma");
    }

    @Override
    public void transformCustomModelPart(PumaEntity entity, VehicleModelInstance model,
                                         PoseStack stack, float yaw, float partialTicks) {
        super.transformCustomModelPart(entity, model, stack, yaw, partialTicks);
        // Camera and world poses may run in the same frame. Let the motion clock advance only once.
        VehicleSecondaryMotionRuntime.apply(entity, model, partialTicks, false, false);
        var barrel = model.getBone("barrel");
        var sight = model.getBone("move_gunner_sight");
        if (barrel != null && sight != null) sight.rotation.set(barrel.rotation);

        var rack = model.getBone("move_missile_rack");
        if (rack != null) rack.rotation.rotationX(entity.missileRackElevation(partialTicks) * Mth.DEG_TO_RAD);

        var launcher = entity.getGunData("Missile");
        int rounds = launcher == null ? 0 : launcher.ammo.get();
        for (int slot = 0; slot < 2; slot++) {
            var round = model.getBone("move_spike_" + slot);
            if (round != null) round.visible = slot < rounds;
        }
    }
}
