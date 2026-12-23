package com.redabysslucia.dragonrise_reforge.api.marker;

import com.atsuishio.superbwarfare.compat.shader.ShaderCompat;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID, value = Dist.CLIENT)
public final class MarkerRenderer {
    private record ScreenPoint(int x, int y, MarkerPacket.Point point) {}
    private static final Map<String, MarkerPacket.Point> markers = new LinkedHashMap<>();
    private static final List<ScreenPoint> visible = new ArrayList<>();
    private static final MultiBufferSource.BufferSource batch = MultiBufferSource.immediate(new BufferBuilder(4096));

    static void apply(MarkerPacket packet) {
        var level = Minecraft.getInstance().level;
        if (level == null || !level.dimension().location().equals(packet.dimension())) return;
        if (packet.scopeOwner() != null) {
            ScopeClient.apply(packet);
        } else if (packet.id().isEmpty()) markers.clear();
        else if (packet.point() == null) markers.remove(packet.id());
        else markers.put(packet.id(), packet.point());
        visible.clear();
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) reset();
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        reset();
    }

    private static void reset() {
        markers.clear();
        ScopeClient.reset();
        visible.clear();
    }

    @SubscribeEvent
    public static void project(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || (markers.isEmpty() && ScopeClient.empty())
                || ShaderCompat.isRenderingShadowPass()) return;
        visible.clear();
        var camera = event.getCamera().getPosition();
        var matrix = new Matrix4f(event.getProjectionMatrix()).mul(event.getPoseStack().last().pose());
        for (var p : markers.values()) projectPoint(matrix, camera, p, null);
        ScopeClient.project(packet -> projectPoint(matrix, camera, packet.point(), packet));
    }

    private static void projectPoint(Matrix4f matrix, Vec3 camera,
                                     MarkerPacket.Point p, MarkerPacket packet) {
        var window = Minecraft.getInstance().getWindow();
        var v = matrix.transform(new Vector4f((float) (p.x() - camera.x()), (float) (p.y() - camera.y()),
                (float) (p.z() - camera.z()), 1));
        // Ignore far clipping so distant objectives remain visible beyond loaded chunks.
        if (!(v.w > 0.05F && Math.abs(v.x) <= v.w && Math.abs(v.y) <= v.w)) return;
        var screen = new ScreenPoint(Math.round((1 + v.x / v.w) * window.getGuiScaledWidth() / 2),
                Math.round((1 - v.y / v.w) * window.getGuiScaledHeight() / 2), p);
        visible.add(screen);
        if (packet != null) ScopeClient.consider(packet, screen.x, screen.y);
    }

    @SubscribeEvent
    public static void draw(RenderGuiEvent.Post event) {
        if (visible.isEmpty()) return;
        var font = Minecraft.getInstance().font;
        var pose = event.getGuiGraphics().pose().last().pose();
        boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        boolean write = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        var shader = RenderSystem.getShader();
        int texture = RenderSystem.getShaderTexture(0);
        int lightmap = RenderSystem.getShaderTexture(2);
        int src = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB);
        int dst = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
        int srcAlpha = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA);
        int dstAlpha = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
        try {
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            for (var s : visible) {
                var vertices = batch.getBuffer(RenderType.textBackgroundSeeThrough());
                boolean hover = ScopeClient.selected(s.point);
                int rgb = hover ? ScopeClient.highlight(s.point.rgb()) : s.point.rgb();
                frame(vertices, pose, s.x, s.y, hover ? 10 : 8, hover ? 5 : 4, 0x151820);
                frame(vertices, pose, s.x, s.y, hover ? 9 : 7, hover ? 3 : 2, rgb);
                String label = s.point.label();
                if (!label.isEmpty()) {
                    font.drawInBatch(label, s.x - font.width(label) / 2f, s.y - 10 - font.lineHeight,
                            0xFF000000 | rgb, true, pose, batch, Font.DisplayMode.SEE_THROUGH,
                            0, LightTexture.FULL_BRIGHT);
                }
            }
            batch.endBatch();
        } finally {
            visible.clear();
            RenderSystem.setShader(() -> shader);
            RenderSystem.setShaderTexture(0, texture);
            RenderSystem.setShaderTexture(2, lightmap);
            RenderSystem.blendFuncSeparate(src, dst, srcAlpha, dstAlpha);
            RenderSystem.depthMask(write);
            if (depth) RenderSystem.enableDepthTest(); else RenderSystem.disableDepthTest();
            if (blend) RenderSystem.enableBlend(); else RenderSystem.disableBlend();
            if (cull) RenderSystem.enableCull(); else RenderSystem.disableCull();
        }
    }

    private static void frame(VertexConsumer out, Matrix4f pose, int x, int y, int r, int t, int rgb) {
        rect(out, pose, x-r, y-r, x+r, y-r+t, rgb);
        rect(out, pose, x-r, y+r-t, x+r, y+r, rgb);
        rect(out, pose, x-r, y-r+t, x-r+t, y+r-t, rgb);
        rect(out, pose, x+r-t, y-r+t, x+r, y+r-t, rgb);
    }

    private static void rect(VertexConsumer out, Matrix4f pose, int l, int t, int r, int b, int rgb) {
        int color = 0xFF000000 | rgb;
        out.vertex(pose, l, t, 0).color(color).uv2(LightTexture.FULL_BRIGHT).endVertex();
        out.vertex(pose, l, b, 0).color(color).uv2(LightTexture.FULL_BRIGHT).endVertex();
        out.vertex(pose, r, b, 0).color(color).uv2(LightTexture.FULL_BRIGHT).endVertex();
        out.vertex(pose, r, t, 0).color(color).uv2(LightTexture.FULL_BRIGHT).endVertex();
    }
}
