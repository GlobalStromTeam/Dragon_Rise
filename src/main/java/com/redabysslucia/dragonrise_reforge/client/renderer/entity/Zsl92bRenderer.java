package com.redabysslucia.dragonrise_reforge.client.renderer.entity;

import com.atsuishio.superbwarfare.client.model.entity.VehicleModelInstance;
import com.atsuishio.superbwarfare.client.renderer.entity.GeoVehicleRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.redabysslucia.dragonrise_reforge.entities.Zsl92bEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;

public final class Zsl92bRenderer extends GeoVehicleRenderer<Zsl92bEntity> {
    public Zsl92bRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void transformCustomModelPart(Zsl92bEntity entity, VehicleModelInstance model,
                                         PoseStack stack, float yaw, float partialTicks) {
        super.transformCustomModelPart(entity, model, stack, yaw, partialTicks);
        var missile = model.getBone("move_missile_loaded");
        var gun = entity.getGunData("Missile");
        if (missile != null) missile.visible = gun != null && gun.ammo.get() >= 1;
    }
}
