package com.redabysslucia.dragonrise_reforge.client.renderer.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.redabysslucia.dragonrise_reforge.client.model.entity.TerroristModel;
import com.redabysslucia.dragonrise_reforge.entities.ArmedNpc;
import com.redabysslucia.dragonrise_reforge.entities.TerroristEntity;
import com.redabysslucia.dragonrise_reforge.init.ModItems;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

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

    public static TerroristRenderer<TerroristEntity> bomber(EntityRendererProvider.Context context) {
        var renderer = new TerroristRenderer<TerroristEntity>(context);
        renderer.addLayer(new RenderLayer<>(renderer) {
            private final ItemStack pack = ModItems.IED.get().getDefaultInstance();

            @Override
            public void render(PoseStack pose, MultiBufferSource buffers, int light, TerroristEntity mob,
                               float swing, float amount, float partialTick, float age, float yaw, float pitch) {
                if (mob.isInvisible()) return;
                pose.pushPose();
                getParentModel().body.translateAndRotate(pose);
                // The item model lies flat, offset from its origin along local X.
                pose.translate(-0.10, 0.39, -0.26);
                pose.mulPose(Axis.XP.rotationDegrees(-90));
                pose.scale(0.42f, 0.42f, 0.42f);
                context.getItemRenderer().renderStatic(pack, ItemDisplayContext.FIXED, light,
                        OverlayTexture.NO_OVERLAY, pose, buffers, mob.level(), mob.getId());
                pose.popPose();
            }
        });
        return renderer;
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
