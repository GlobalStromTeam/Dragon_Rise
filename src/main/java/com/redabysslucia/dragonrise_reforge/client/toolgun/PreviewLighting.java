package com.redabysslucia.dragonrise_reforge.client.toolgun;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.Entity;
import org.joml.Vector3f;

/** The preview uses screen space: +Y points down, +Z points towards the viewer. */
final class PreviewLighting {
    private PreviewLighting() {}

    static void scale(PoseStack pose, float factor) {
        // PoseStack.scale passes a negative determinant to fastInvCubeRoot for this reflection.
        // GUI scaling and depth compression belong only to the position matrix. Normals need
        // just the unit Y reflection followed by the same orbit and bone rotations as the model.
        pose.last().pose().scale(factor, -factor, factor);
        pose.last().normal().scaling(1, -1, 1);
    }

    static void render(GuiGraphics gui, Entity entity, PoseStack pose, float tick, int light) {
        gui.flush();
        var renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity);
        try {
            RenderSystem.setShaderLights(new Vector3f(-.42f, -.82f, .48f).normalize(),
                    new Vector3f(.63f, -.50f, -.59f).normalize());
            renderer.render(entity, entity.getYRot(), tick, pose, gui.bufferSource(), light);
            gui.flush();
        } finally {
            Lighting.setupFor3DItems();
        }
    }
}
