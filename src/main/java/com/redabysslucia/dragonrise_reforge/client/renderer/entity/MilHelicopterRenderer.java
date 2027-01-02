package com.redabysslucia.dragonrise_reforge.client.renderer.entity;

import com.atsuishio.superbwarfare.client.model.entity.VehicleModelInstance;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

public final class MilHelicopterRenderer extends RotorVehicleRenderer<VehicleEntity> {
    private static final String WINDOWS = "move_windscreen";
    private final RenderType tint;
    private final RenderType glassTriangles;

    public MilHelicopterRenderer(EntityRendererProvider.Context context, String model) {
        super(context);
        tint = RenderType.entityTranslucentCull(new ResourceLocation("dragonrise_reforge", "textures/entity/" + model + ".png"));
        // SBM emits triangles for poly_mesh. Use vanilla's translucent state and outward face culling.
        glassTriangles = new RenderType(model + "_glass", DefaultVertexFormat.NEW_ENTITY,
                VertexFormat.Mode.TRIANGLES, 2048, false, false, tint::setupRenderState, tint::clearRenderState) {};
    }

    @Override
    public void transformCustomModelPart(VehicleEntity entity, VehicleModelInstance model,
                                         PoseStack stack, float yaw, float partialTicks) {
        super.transformCustomModelPart(entity, model, stack, yaw, partialTicks);
        StationPose.apply(entity, model, partialTicks);
        var glass = model.getBone(WINDOWS);
        if (glass != null) glass.visible = false;
    }

    @Override
    public void renderCustomPart(VehicleEntity entity, VehicleModelInstance model, PoseStack stack,
                                 float yaw, float partialTicks, MultiBufferSource buffer, int light) {
        super.renderCustomPart(entity, model, stack, yaw, partialTicks, buffer, light);
        var glass = model.getBone(WINDOWS);
        if (glass == null) return;
        glass.visible = true;
        try {
            model.renderSingleBone(stack, glass.index(), buffer, tint, glassTriangles, light, OverlayTexture.NO_OVERLAY,
                    1f, 1f, 1f, .56f, false);
        } finally {
            glass.visible = false;
        }
    }
}
