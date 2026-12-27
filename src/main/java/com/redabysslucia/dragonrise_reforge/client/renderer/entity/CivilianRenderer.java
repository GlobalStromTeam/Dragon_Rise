package com.redabysslucia.dragonrise_reforge.client.renderer.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.redabysslucia.dragonrise_reforge.entities.CivilianEntity;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

public final class CivilianRenderer extends MobRenderer<CivilianEntity, PlayerModel<CivilianEntity>> {
    public CivilianRenderer(EntityRendererProvider.Context context, boolean slim) {
        super(context, new PlayerModel<>(context.bakeLayer(slim ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER), slim), 0.48f);
    }

    @Override public boolean shouldRender(CivilianEntity mob, Frustum frustum, double x, double y, double z) {
        return !mob.hasDeathEffect() && super.shouldRender(mob, frustum, x, y, z);
    }

    @Override public void render(CivilianEntity mob, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        if (!mob.hasDeathEffect()) super.render(mob, yaw, partialTick, pose, buffers, light);
    }

    @Override public ResourceLocation getTextureLocation(CivilianEntity mob) { return mob.skin(); }
}
