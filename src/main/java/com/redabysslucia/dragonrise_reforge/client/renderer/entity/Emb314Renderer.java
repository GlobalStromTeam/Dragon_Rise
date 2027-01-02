package com.redabysslucia.dragonrise_reforge.client.renderer.entity;

import com.atsuishio.superbwarfare.client.model.entity.VehicleModelInstance;
import com.atsuishio.superbwarfare.client.renderer.entity.GeoVehicleRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.redabysslucia.dragonrise_reforge.entities.Emb314Entity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.util.Mth;

public class Emb314Renderer extends GeoVehicleRenderer<Emb314Entity> {
    public Emb314Renderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void transformCustomModelPart(Emb314Entity entity, VehicleModelInstance instance,
                                         PoseStack stack, float yaw, float partialTicks) {
        super.transformCustomModelPart(entity, instance, stack, yaw, partialTicks);
        var propeller = instance.getBone("move_propeller");
        if (propeller != null) {
            propeller.rotation.rotateZ(-Mth.lerp(partialTicks, entity.getPropellerRotO(), entity.getPropellerRot()));
        }
    }
}
