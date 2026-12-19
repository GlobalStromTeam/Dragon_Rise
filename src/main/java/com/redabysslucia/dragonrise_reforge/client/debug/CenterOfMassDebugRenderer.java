package com.redabysslucia.dragonrise_reforge.client.debug;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.physics.RigidState;
import com.atsuishio.superbwarfare.physics.VehicleBody;
import com.atsuishio.superbwarfare.physics.VehiclePhysics;
import com.atsuishio.superbwarfare.physics.VehiclePhysicsSpec;
import com.atsuishio.superbwarfare.physics.VehicleSnapshot;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.OptionalDouble;

/**
 * F3+B（原版碰撞箱调试）打开时，在每辆物理载具的重心处画一个穿模可见的线框球。
 *
 * <p>重心来自 SBW 物理：{@code VehiclePhysicsSpec.localCenter} 就是 Bullet 底座刚体原点相对
 * 实体原点的偏移（{@code ChassisOrigin/兜底 + Physics.CenterOfMassOffset}，空中/舰艇取各自
 * 的 bodyLocalCenter）；世界里重心 = 刚体位置 + 旋转 × (localCenter + pivot)。
 *
 * <p>渲染用自建 RenderType（NO_DEPTH_TEST + COLOR_WRITE，不写深度），因此在载具模型后面也
 * 能完整看到；显示为三个正交圆环组成的线框球（半径 0.18 格，青色）。
 */
@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class CenterOfMassDebugRenderer {

    private static final int RING_SEGMENTS = 20;
    private static final double SPHERE_RADIUS = 0.18;
    private static final float[] COLOR = {0.15f, 1.0f, 0.85f, 1.0f};

    /** 自建 RenderType：禁用深度测试、只写颜色，保证线框能穿过载具模型显示。 */
    private static final RenderType COM_LINES = RenderType.create(
            "dragonrise_com_debug",
            DefaultVertexFormat.POSITION_COLOR_NORMAL,
            VertexFormat.Mode.LINES,
            256,
            false,
            false,
            RenderType.CompositeState.builder()
                    .setShaderState(Shards.linesShader())
                    .setTextureState(Shards.noTexture())
                    .setLineState(Shards.line(2.0))
                    .setLayeringState(Shards.noLayering())
                    .setTransparencyState(Shards.noTransparency())
                    .setOutputState(Shards.itemEntityTarget())
                    .setWriteMaskState(Shards.colorWrite())
                    .setCullState(Shards.noCull())
                    .setDepthTestState(Shards.noDepthTest())
                    .createCompositeState(false)
    );

    private CenterOfMassDebugRenderer() {
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        // F3+B 开关
        if (!mc.getEntityRenderDispatcher().shouldRenderHitBoxes()) return;

        Vec3 cameraPos = event.getCamera().getPosition();
        float partialTick = event.getPartialTick();
        MultiBufferSource.BufferSource bufferSource = mc.renderBuffers().bufferSource();
        VertexConsumer consumer = bufferSource.getBuffer(COM_LINES);
        PoseStack poseStack = event.getPoseStack();
        poseStack.pushPose();
        poseStack.translate(-cameraPos.x, -cameraPos.y, -cameraPos.z);
        PoseStack.Pose pose = poseStack.last();

        for (Entity entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof VehicleEntity)) continue;
            Vec3 com = centerOfMass(entity, partialTick);
            if (com == null) continue;
            drawSphere(pose, consumer, com.x, com.y, com.z, SPHERE_RADIUS);
        }

        poseStack.popPose();
        bufferSource.endBatch(COM_LINES);
    }

    /**
     * 载具重心的世界坐标（客户端插值后的呈现状态）。
     * 未接入 Spark/Bullet 物理（没有 VehicleBody / spec）时返回 null。
     */
    private static Vec3 centerOfMass(Entity entity, float partialTick) {
        VehicleBody body = VehiclePhysics.INSTANCE.getBodies$superbwarfare().get(entity);
        if (body == null) return null;
        VehiclePhysicsSpec spec = body.getSpec();
        if (spec == null) return null;

        RigidState rigid = null;
        VehicleSnapshot snapshot = VehiclePhysics.INSTANCE.renderSnapshot$superbwarfare(entity, partialTick);
        if (snapshot != null) rigid = snapshot.getRigid();
        if (rigid == null) rigid = body.getState();
        if (rigid == null || rigid.getPosition() == null || rigid.getRotation() == null) return null;

        Vec3 origin = rigid.getPosition();
        Quaternionf rotation = rigid.getRotation();
        Vec3 localCenter = spec.getLocalCenter();
        // 与 VehicleBody.center(origin, rotation) 一致：origin + (0, pivot, 0) + rotate(localCenter)
        Vector3f offset = new Vector3f((float) localCenter.x, (float) localCenter.y, (float) localCenter.z);
        rotation.transform(offset);
        return origin.add(offset.x, offset.y + spec.getPivot(), offset.z);
    }

    /** 画三个正交圆环（XY / XZ / YZ）组成的线框球。 */
    private static void drawSphere(PoseStack.Pose pose, VertexConsumer consumer,
                                   double cx, double cy, double cz, double radius) {
        drawRing(pose, consumer, cx, cy, cz, radius, 0);
        drawRing(pose, consumer, cx, cy, cz, radius, 1);
        drawRing(pose, consumer, cx, cy, cz, radius, 2);
    }

    private static void drawRing(PoseStack.Pose pose, VertexConsumer consumer,
                                 double cx, double cy, double cz, double radius, int plane) {
        for (int i = 0; i < RING_SEGMENTS; i++) {
            double a0 = Math.PI * 2.0 * i / RING_SEGMENTS;
            double a1 = Math.PI * 2.0 * (i + 1) / RING_SEGMENTS;
            double u0 = Math.cos(a0) * radius;
            double v0 = Math.sin(a0) * radius;
            double u1 = Math.cos(a1) * radius;
            double v1 = Math.sin(a1) * radius;

            float ax, ay, az, bx, by, bz;
            switch (plane) {
                case 0 -> { // XY
                    ax = (float) (cx + u0); ay = (float) (cy + v0); az = (float) cz;
                    bx = (float) (cx + u1); by = (float) (cy + v1); bz = (float) cz;
                }
                case 1 -> { // XZ
                    ax = (float) (cx + u0); ay = (float) cy; az = (float) (cz + v0);
                    bx = (float) (cx + u1); by = (float) cy; bz = (float) (cz + v1);
                }
                default -> { // YZ
                    ax = (float) cx; ay = (float) (cy + u0); az = (float) (cz + v0);
                    bx = (float) cx; by = (float) (cy + u1); bz = (float) (cz + v1);
                }
            }
            vertex(pose, consumer, ax, ay, az);
            vertex(pose, consumer, bx, by, bz);
        }
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer consumer, float x, float y, float z) {
        consumer.vertex(pose.pose(), x, y, z)
                .color(COLOR[0], COLOR[1], COLOR[2], COLOR[3])
                .normal(pose.normal(), 0.0f, 1.0f, 0.0f)
                .endVertex();
    }

    /**
     * 通过继承 RenderStateShard 访问其 protected static 的渲染状态常量。
     */
    private static final class Shards extends RenderStateShard {
        private Shards() {
            super("dragonrise_com_debug", () -> {
            }, () -> {
            });
        }

        static ShaderStateShard linesShader() {
            return RENDERTYPE_LINES_SHADER;
        }

        static EmptyTextureStateShard noTexture() {
            return NO_TEXTURE;
        }

        static LayeringStateShard noLayering() {
            return NO_LAYERING;
        }

        static TransparencyStateShard noTransparency() {
            return NO_TRANSPARENCY;
        }

        static OutputStateShard itemEntityTarget() {
            return ITEM_ENTITY_TARGET;
        }

        static WriteMaskStateShard colorWrite() {
            return COLOR_WRITE;
        }

        static CullStateShard noCull() {
            return NO_CULL;
        }

        static DepthTestStateShard noDepthTest() {
            return NO_DEPTH_TEST;
        }

        static LineStateShard line(double width) {
            return new LineStateShard(OptionalDouble.of(width));
        }
    }
}
