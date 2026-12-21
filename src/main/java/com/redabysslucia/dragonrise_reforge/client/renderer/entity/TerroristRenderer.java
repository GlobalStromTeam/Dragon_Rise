package com.redabysslucia.dragonrise_reforge.client.renderer.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.redabysslucia.dragonrise_reforge.client.model.entity.TerroristModel;
import com.redabysslucia.dragonrise_reforge.entities.ArmedNpc;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.resources.ResourceLocation;

public class TerroristRenderer<T extends PathfinderMob & ArmedNpc> extends MobRenderer<T, TerroristModel<T>> {
    public TerroristRenderer(EntityRendererProvider.Context context) {
        super(context, new TerroristModel<>(context.bakeLayer(ModelLayers.PLAYER)), 0.5f);
        addLayer(new ItemInHandLayer<>(this, context.getItemInHandRenderer()) {
            @Override
            public void render(PoseStack pose, MultiBufferSource buffers, int light, T mob,
                               float swing, float amount, float partialTick, float age, float yaw, float pitch) {
                if (mob.canUseHands()) super.render(pose, buffers, light, mob, swing, amount, partialTick, age, yaw, pitch);
            }
        });
    }

    @Override
    public boolean shouldRender(T mob, Frustum frustum, double x, double y, double z) {
        return !mob.hasDeathEffect() && !mob.hiddenInVehicle() && super.shouldRender(mob, frustum, x, y, z);
    }

    @Override
    public void render(T mob, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        if (!mob.hasDeathEffect() && !mob.hiddenInVehicle()) super.render(mob, yaw, partialTick, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(T entity) {
        return entity.combat().skin;
    }
}
