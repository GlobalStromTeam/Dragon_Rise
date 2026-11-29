package com.redabysslucia.dragonrise_reforge.client.renderer.entity;

import com.atsuishio.superbwarfare.client.model.entity.VehicleModelInstance;
import com.atsuishio.superbwarfare.client.renderer.entity.GeoVehicleRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.redabysslucia.dragonrise_reforge.entities.SbcEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.util.Mth;

public class SbcRenderer extends GeoVehicleRenderer<SbcEntity> {
    public SbcRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void transformCustomModelPart(SbcEntity entity, VehicleModelInstance model, PoseStack stack,
                                         float yaw, float partialTicks) {
        super.transformCustomModelPart(entity, model, stack, yaw, partialTicks);
        var steeringWheel = model.getBone("move_control");
        if (steeringWheel != null) {
            steeringWheel.rotation.rotationY(12 * Mth.lerp(partialTicks, entity.getRudderRotO(), entity.getRudderRot()));
        }
    }
}
