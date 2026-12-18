package com.redabysslucia.dragonrise_reforge.client.renderer.entity;

import com.atsuishio.superbwarfare.client.model.entity.VehicleModelInstance;
import com.mojang.blaze3d.vertex.PoseStack;
import com.redabysslucia.dragonrise_reforge.entities.TigerEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;

public class TigerRenderer extends AnimatedTrackedVehicleRenderer<TigerEntity> {
    public TigerRenderer(EntityRendererProvider.Context renderManager) {
        super(renderManager, "tiger");
    }

    @Override
    public void transformCustomModelPart(TigerEntity entity, VehicleModelInstance model, PoseStack poseStack,
                                         float entityYaw, float partialTicks) {
        super.transformCustomModelPart(entity, model, poseStack, entityYaw, partialTicks);
        // The physical belt has a single plane. Keep both rows of interleaved wheels
        // at their authored pivots and share suspension travel and spin in pairs.
        follow(model, "wheelL3", "wheelL2");
        follow(model, "wheelL5", "wheelL4");
        follow(model, "wheelL7", "wheelL6");
        follow(model, "wheelL8", "wheelL9");
        follow(model, "wheelR3", "wheelR2");
        follow(model, "wheelR5", "wheelR4");
        follow(model, "wheelR7", "wheelR6");
        follow(model, "wheelR8", "wheelR9");
    }

    private static void follow(VehicleModelInstance model, String follower, String driver) {
        var target = model.getBone(follower);
        var source = model.getBone(driver);
        if (target == null || source == null) return;
        target.y = target.definition().bindY() + (source.y - source.definition().bindY());
        target.rotation.set(source.rotation);
    }
}
