package com.redabysslucia.dragonrise_reforge.client.renderer.entity;

import com.atsuishio.superbwarfare.client.model.entity.VehicleModelInstance;
import com.atsuishio.superbwarfare.client.renderer.entity.GeoVehicleRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;

public final class Type92BRenderer extends GeoVehicleRenderer<VehicleEntity> {
    public Type92BRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void transformCustomModelPart(VehicleEntity entity, VehicleModelInstance instance,
                                         PoseStack stack, float yaw, float partialTick) {
        super.transformCustomModelPart(entity, instance, stack, yaw, partialTick);
        var missile = instance.getBone("move_missile1");
        if (missile != null) {
            var gun = entity.getGunData("Missile");
            missile.visible = gun != null && gun.ammo.get() > 0;
        }
    }
}
