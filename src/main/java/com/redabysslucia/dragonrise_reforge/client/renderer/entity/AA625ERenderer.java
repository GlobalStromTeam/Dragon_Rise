package com.redabysslucia.dragonrise_reforge.client.renderer.entity;

import com.atsuishio.superbwarfare.client.model.entity.VehicleModelInstance;
import com.atsuishio.superbwarfare.client.renderer.entity.GeoVehicleRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.redabysslucia.dragonrise_reforge.entities.AA625EEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;

public class AA625ERenderer extends GeoVehicleRenderer<AA625EEntity> {
    public AA625ERenderer(EntityRendererProvider.Context renderManager) {
        super(renderManager);
    }

    @Override
    public void transformCustomModelPart(AA625EEntity entity, VehicleModelInstance model,
                                         PoseStack stack, float yaw, float partialTicks) {
        super.transformCustomModelPart(entity, model, stack, yaw, partialTicks);
        var barrel = model.getBone("barrel");
        if (barrel == null) return;

        // Copy elevation only: each head has its own trunnion on the turret.
        var radar = model.getBone("move_tracking_radar");
        var sight = model.getBone("move_gunner_sight");
        if (radar != null) radar.rotation.set(barrel.rotation);
        if (sight != null) sight.rotation.set(barrel.rotation);
    }
}
