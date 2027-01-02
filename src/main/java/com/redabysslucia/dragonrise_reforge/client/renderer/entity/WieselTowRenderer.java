package com.redabysslucia.dragonrise_reforge.client.renderer.entity;

import com.atsuishio.superbwarfare.client.model.entity.VehicleModelInstance;
import com.mojang.blaze3d.vertex.PoseStack;
import com.redabysslucia.dragonrise_reforge.entities.MultiStationVehicle;
import net.minecraft.client.renderer.entity.EntityRendererProvider;

public final class WieselTowRenderer extends DragonriseVehicleRenderer<MultiStationVehicle> {
    public WieselTowRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void transformCustomModelPart(MultiStationVehicle entity, VehicleModelInstance model,
            PoseStack stack, float yaw, float partialTicks) {
        super.transformCustomModelPart(entity, model, stack, yaw, partialTicks);
        StationPose.apply(entity, model, partialTicks);
    }
}
