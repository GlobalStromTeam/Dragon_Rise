package com.redabysslucia.dragonrise_reforge.client.renderer.entity;

import com.atsuishio.superbwarfare.client.model.entity.VehicleModelInstance;
import com.atsuishio.superbwarfare.client.renderer.entity.GeoVehicleRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.redabysslucia.dragonrise_reforge.entities.S75DvinaEntity;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;

public final class S75DvinaRenderer extends GeoVehicleRenderer<S75DvinaEntity> {
    public S75DvinaRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public boolean shouldRender(S75DvinaEntity entity, Frustum camera, double x, double y, double z) {
        return entity.shouldRender(x, y, z)
                && (entity.noCulling || camera.isVisible(entity.getBoundingBoxForCulling()));
    }

    @Override
    public void transformCustomModelPart(S75DvinaEntity entity, VehicleModelInstance instance,
                                         PoseStack stack, float yaw, float partialTick) {
        super.transformCustomModelPart(entity, instance, stack, yaw, partialTick);
        var round = instance.getBone("move_round");
        if (round != null) {
            var launcher = entity.getGunData("AAMissile");
            round.visible = !entity.isWreck() && launcher != null && launcher.ammo.get() > 0;
        }
    }
}
