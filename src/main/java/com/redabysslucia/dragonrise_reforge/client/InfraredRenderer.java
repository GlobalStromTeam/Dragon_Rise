package com.redabysslucia.dragonrise_reforge.client;

import com.atsuishio.superbwarfare.client.renderer.scope.ScopeThermalRenderer;
import com.atsuishio.superbwarfare.compat.shader.ShaderCompat;
import com.atsuishio.superbwarfare.event.ClientEventHandler;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.entities.special.InfraredStrobeEntity;
import com.redabysslucia.dragonrise_reforge.item.InfraredItem;
import com.redabysslucia.dragonrise_reforge.network.message.InfraredSyncMessage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** 只写入夜视仪的独立纹理或 SBW 热源遮罩，绝不向世界颜色缓冲区画光。 */
@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID, value = Dist.CLIENT)
public final class InfraredRenderer {
    private record Beam(Vector3f start, Vector3f end, Vector3f normal, boolean hit, boolean wide, float pulse) {}

    private static final List<Beam> beams = new ArrayList<>();
    private static final Matrix4f projection = new Matrix4f();
    private static ShaderInstance shader;
    private static int shaderDepth;
    private static InfraredSyncMessage signals;
    private static long received;

    private InfraredRenderer() {}

    public static void accept(InfraredSyncMessage message) {
        var level = Minecraft.getInstance().level;
        if (level != null && level.dimension().location().equals(message.dimension())) {
            signals = message;
            received = level.getGameTime();
        }
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ClientLevel) {
            signals = null;
            beams.clear();
        }
    }

    @Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Shaders {
        @SubscribeEvent
        public static void register(RegisterShadersEvent event) throws IOException {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(Dragonrise_reforge.MODID, "infrared"), DefaultVertexFormat.POSITION),
                    loaded -> shader = loaded);
        }
    }

    @SubscribeEvent
    public static void onWorld(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || ShaderCompat.isRenderingShadowPass()) return;
        beams.clear();
        Minecraft mc = Minecraft.getInstance();
        var chain = mc.gameRenderer.currentEffect();
        RenderTarget night = VehicleNightVision.isActive() && chain != null ? chain.getTempTarget("infrared") : null;
        if (night == null && !ClientEventHandler.activeThermalImaging
                && !(ClientEventHandler.scopeThermalEnabled && ScopeThermalRenderer.isAimingThermalScope(mc.player.getMainHandItem()))) return;

        // AFTER_LEVEL 的 PoseStack 是投影矩阵。取游戏实际的逆视角旋转，包含飞机的滚转。
        Matrix3f view = new Matrix3f(RenderSystem.getInverseViewRotationMatrix()).invert();
        Vec3 camera = event.getCamera().getPosition();
        for (Player player : mc.level.players()) {
            if (!player.isAlive() || player.isSpectator()) continue;
            collect(player, InteractionHand.MAIN_HAND, event.getPartialTick(), camera, view);
            collect(player, InteractionHand.OFF_HAND, event.getPartialTick(), camera, view);
        }
        collectSignals(mc.level, event.getPartialTick(), camera, view);
        var world = beams.isEmpty() ? null : ShaderCompat.INSTANCE.getPostProcessWorldState(true);
        projection.set(world == null ? event.getProjectionMatrix() : world.getFirst());
        shaderDepth = world == null ? 0 : world.getSecond();
        if (night != null) draw(night, mc.getMainRenderTarget(), null, true);
    }

    private static void collectSignals(ClientLevel level, float partial, Vec3 camera, Matrix3f view) {
        long now = level.getGameTime();
        if (signals == null || now - received > 40 || !signals.dimension().equals(level.dimension().location())) return;
        double range = InfraredSyncMessage.RANGE * InfraredSyncMessage.RANGE;
        for (var flash : signals.flashes()) {
            long age = now - flash.started();
            if (age < 0 || age >= InfraredStrobeEntity.DURATION) continue;
            float phase = age % 10 + partial;
            if (phase >= 5) continue;
            // 本地追踪到的弹体用逐帧插值，超出追踪范围后只需上一次同步的坐标。
            Vec3 position = level.getEntity(flash.id()) instanceof InfraredStrobeEntity strobe
                    ? strobe.getPosition(partial).add(0, InfraredStrobeEntity.LENS_HEIGHT, 0) : flash.position();
            if (position.distanceToSqr(camera) > range) continue;
            Vector3f p = view.transform(position.subtract(camera).toVector3f());
            if (p.z >= -0.05F) continue;
            float pulse = Math.min(1F, (5 - phase) * 0.5F);
            beams.add(new Beam(p, p, new Vector3f(), false, false, pulse));
        }
        for (var remote : signals.beams()) {
            // 近处已按玩家手中 NBT、插值姿势和实际碰撞渲染，不能叠加远距副本。
            if (level.getEntity(remote.playerId()) instanceof Player || remote.start().distanceToSqr(camera) > range) continue;
            Vector3f a = view.transform(remote.start().subtract(camera).toVector3f());
            Vector3f b = view.transform(remote.end().subtract(camera).toVector3f());
            beams.add(new Beam(a, b, new Vector3f(), remote.hit(), remote.wide(), 0));
        }
    }

    private static void collect(Player player, InteractionHand hand, float partial, Vec3 camera, Matrix3f view) {
        var stack = player.getItemInHand(hand);
        if (!(stack.getItem() instanceof InfraredItem device) || !InfraredItem.enabled(stack)) return;
        boolean wide = device.mode() == InfraredItem.Mode.ILLUMINATOR;
        Vec3 eye = player.getEyePosition(partial);
        Vec3 look = player.getViewVector(partial);
        Vec3 start = InfraredItem.emitter(player, hand, partial);
        if (clip(player, eye, start).getType() != HitResult.Type.MISS) return;

        // 先取准星目标，再从手部复查一次遮挡，贴墙时不能从墙的另一侧射出。
        HitResult aim = trace(player, eye, eye.add(look.scale(device.range())));
        HitResult obstruction = trace(player, start, aim.getLocation());
        HitResult hit = obstruction.getType() == HitResult.Type.MISS ? aim : obstruction;
        Vector3f a = view.transform(start.subtract(camera).toVector3f());
        Vector3f b = view.transform(hit.getLocation().subtract(camera).toVector3f());
        if (a.distanceSquared(b) < 0.0001F) return;
        Vector3f normal = new Vector3f();
        if (wide && hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK) {
            view.transform(block.getDirection().step(), normal);
        }
        beams.add(new Beam(a, b, normal, hit.getType() != HitResult.Type.MISS, wide, 0));
    }

    private static HitResult clip(Player player, Vec3 start, Vec3 end) {
        return player.level().clip(new ClipContext(start, end, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player));
    }

    private static HitResult trace(Player player, Vec3 start, Vec3 end) {
        var block = clip(player, start, end);
        end = block.getLocation();
        var entity = ProjectileUtil.getEntityHitResult(player, start, end, new AABB(start, end).inflate(1.0),
                e -> e.isPickable() && !e.isSpectator() && !player.isPassengerOfSameVehicle(e), start.distanceToSqr(end));
        return entity == null ? block : entity;
    }

    public static void renderThermal(RenderTarget heat, RenderTarget depth, RenderTarget handDepth) {
        if (heat != null && !beams.isEmpty() && (depth != null || shaderDepth > 0)) {
            draw(heat, depth, handDepth, false);
        }
    }

    private static void draw(RenderTarget target, RenderTarget depth, RenderTarget hand, boolean clear) {
        int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int write = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean depthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        var oldShader = RenderSystem.getShader();
        int tex0 = RenderSystem.getShaderTexture(0);
        int tex1 = RenderSystem.getShaderTexture(1);
        try {
            target.bindWrite(false);
            if (clear) {
                // 即使最后一束光关闭也必须清空，防止上一帧残留。
                GL30.glClearBufferfv(GL11.GL_COLOR, 0, new float[4]);
            }
            if (beams.isEmpty() || shader == null) return;
            int world = shaderDepth > 0 ? shaderDepth : depth.getDepthTextureId();
            if (world <= 0) return;
            RenderSystem.disableDepthTest();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShader(() -> shader);
            RenderSystem.setShaderTexture(0, world);
            RenderSystem.setShaderTexture(1, hand == null ? world : hand.getDepthTextureId());
            shader.safeGetUniform("HasHand").set(hand == null ? 0F : 1F);
            shader.safeGetUniform("ViewProjection").set(projection);
            shader.safeGetUniform("InverseProjection").set(new Matrix4f(projection).invert());
            shader.safeGetUniform("Resolution").set((float) target.width, (float) target.height);
            for (Beam beam : beams) {
                shader.safeGetUniform("Emitter").set(beam.start());
                shader.safeGetUniform("Endpoint").set(beam.end());
                shader.safeGetUniform("HitNormal").set(beam.normal());
                shader.safeGetUniform("Hit").set(beam.hit() ? 1F : 0F);
                shader.safeGetUniform("Wide").set(beam.wide() ? 1F : 0F);
                shader.safeGetUniform("Pulse").set(beam.pulse());
                var quad = Tesselator.getInstance().getBuilder();
                quad.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
                quad.vertex(-1, -1, 0).endVertex();
                quad.vertex(1, -1, 0).endVertex();
                quad.vertex(1, 1, 0).endVertex();
                quad.vertex(-1, 1, 0).endVertex();
                BufferUploader.drawWithShader(quad.end());
            }
        } finally {
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, write);
            RenderSystem.setShader(() -> oldShader);
            RenderSystem.setShaderTexture(0, tex0);
            RenderSystem.setShaderTexture(1, tex1);
            if (depthTest) RenderSystem.enableDepthTest(); else RenderSystem.disableDepthTest();
            if (blend) RenderSystem.enableBlend(); else RenderSystem.disableBlend();
        }
    }
}
