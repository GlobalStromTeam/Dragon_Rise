package com.redabysslucia.dragonrise_reforge.client.renderer.entity;

import com.atsuishio.superbwarfare.client.model.entity.VehicleModelInstance;
import com.atsuishio.superbwarfare.client.renderer.entity.GeoVehicleRenderer;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.runtime.BoneState;
import com.mojang.blaze3d.vertex.PoseStack;
import com.redabysslucia.dragonrise_reforge.entities.M1a2sepv1Entity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;

public class M1a2sepv1Renderer extends GeoVehicleRenderer<M1a2sepv1Entity> {

    public M1a2sepv1Renderer(EntityRendererProvider.Context renderManager) {
        super(renderManager);
    }

    // 附加装甲（TUSK）：默认拆卸（隐藏骨骼），由「附加装甲套件 / 拆卸套件」右键切换
    @Override
    public void transformCustomModelPart(M1a2sepv1Entity entity, VehicleModelInstance instance,
                                         PoseStack poseStack, float entityYaw, float partialTicks) {
        super.transformCustomModelPart(entity, instance, poseStack, entityYaw, partialTicks);

        boolean installed = entity.hasAddonArmor();
        BoneState tuskBody = instance.getBone("move_sepv1tuskbody");
        if (tuskBody != null) {
            tuskBody.visible = installed;
        }
        BoneState tuskTurret = instance.getBone("move_sepv1tuskturret");
        if (tuskTurret != null) {
            tuskTurret.visible = installed;
        }
    }
}
