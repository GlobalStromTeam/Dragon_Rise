package com.redabysslucia.dragonrise_reforge.client.renderer.entity;

import com.atsuishio.superbwarfare.client.model.entity.VehicleModelInstance;
import com.redabysslucia.dragonrise_reforge.entities.Marder1a1Entity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.util.Mth;

public class Marder1a1Renderer extends AnimatedTrackedVehicleRenderer<Marder1a1Entity> {
    public Marder1a1Renderer(EntityRendererProvider.Context context) {
        super(context, "marder_1a1_milan_f1");
    }

    @Override
    public void transformCustomModelPart(Marder1a1Entity entity, VehicleModelInstance model,
            PoseStack stack, float yaw, float partialTicks) {
        super.transformCustomModelPart(entity, model, stack, yaw, partialTicks);
        var horizontal = model.getBone("passengerWeaponStationYaw");
        if (horizontal != null) horizontal.rotation.rotationY(
                entity.getRearStationYaw(partialTicks) * Mth.DEG_TO_RAD);
    }
}
