package com.redabysslucia.dragonrise_reforge.client.particle;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.client.particle.FragmentMotion.Injury;
import com.redabysslucia.dragonrise_reforge.entities.ArmedNpc;
import com.redabysslucia.dragonrise_reforge.entities.CivilianEntity;
import com.redabysslucia.dragonrise_reforge.entities.TerroristEntity.DeathEffect;
import com.redabysslucia.dragonrise_reforge.entities.PeacekeeperEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.List;

@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID, value = Dist.CLIENT)
public final class TerroristFragments {
    private static final ResourceLocation WHITE = new ResourceLocation("minecraft", "textures/block/white_concrete.png");
    private static final ArrayDeque<Burst> ACTIVE = new ArrayDeque<>();
    private static final int MAX_BURSTS = 16, MAX_CHIPS_PER_TICK = 112;
    private static ClientLevel world;
    private static int chipsThisTick;

    private static final class Burst {
        final ResourceLocation skin;
        final PeacekeeperMesh.Style style;
        final List<FragmentMotion> pieces;
        final BloodStains stains;
        int age;

        Burst(PathfinderMob mob, List<FragmentMotion> pieces, Injury injury) {
            stains = BloodStains.forDeath(mob, injury);
            if (mob instanceof CivilianEntity civilian) {
                skin = civilian.skin();
                style = civilian.female() ? PeacekeeperMesh.Style.SLIM : PeacekeeperMesh.Style.CLASSIC;
            } else {
                skin = ((ArmedNpc) mob).combat().skin;
                style = mob instanceof PeacekeeperEntity soldier
                        ? (soldier.uniform.helmet ? PeacekeeperMesh.Style.BLUE_HELMET : PeacekeeperMesh.Style.BARE)
                        : PeacekeeperMesh.Style.CLASSIC;
            }
            this.pieces = pieces;
        }
    }

    public static void spawn(PathfinderMob mob, DeathEffect effect, Vector3f impulse) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mob.level() != mc.level || mc.player == null || mc.player.distanceToSqr(mob) > 80 * 80)
            return;
        if (mc.level != world) clear();
        world = mc.level;
        long seed = mob.getUUID().getLeastSignificantBits() ^ mob.getUUID().getMostSignificantBits();
        Injury injury = switch (effect) {
            case CRITICAL -> Injury.single(seed, true);
            case SINGLE -> Injury.single(seed, false);
            case HEADSHOT -> Injury.HEADSHOT;
            case HEADSHOT_POOL -> Injury.HEADSHOT_POOL;
            case HEADSHOT_REAR -> Injury.HEADSHOT_REAR;
            case SHATTER -> Injury.SHATTER;
            case FALL -> Injury.INTACT;
            default -> null;
        };
        if (injury == null) return;
        int count = switch (mc.options.particles().get()) {
            case ALL -> 42;
            case DECREASED -> 21;
            case MINIMAL -> 0;
        };
        if (injury.wholeBody()) count = 0;
        if (injury.isolated()) count /= 3;
        count = Math.min(count, MAX_CHIPS_PER_TICK - chipsThisTick);
        chipsThisTick += count;
        int bone = count * 2 / 7;
        var parts = FragmentMotion.burst(mob.position(), mob.yBodyRot, impulse, seed, count - bone, bone, injury);
        if (ACTIVE.size() >= MAX_BURSTS) ACTIVE.removeFirst();
        ACTIVE.addLast(new Burst(mob, parts, injury));
        if (!mob.isSilent() && !injury.wholeBody()) {
            double y = injury.isolated() ? parts.get(1).position.y : mob.getY() + (injury == Injury.HEADSHOT ? 1.75 : 1);
            float volume = injury.isolated() ? 0.55f : 0.95f;
            SoundSource channel = mob instanceof CivilianEntity ? SoundSource.NEUTRAL : SoundSource.HOSTILE;
            world.playLocalSound(mob.getX(), y, mob.getZ(), SoundEvents.BONE_BLOCK_BREAK,
                    channel, volume, 0.78f + (seed & 7) * 0.035f, false);
            world.playLocalSound(mob.getX(), y, mob.getZ(), SoundEvents.SLIME_BLOCK_BREAK,
                    channel, volume * 0.72f, 0.82f, false);
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        chipsThisTick = 0;
        if (ACTIVE.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (world != mc.level) { clear(); return; }
        if (mc.isPaused()) return;
        ACTIVE.removeIf(burst -> {
            if (++burst.age >= FragmentMotion.LIFETIME) return true;
            burst.pieces.removeIf(piece -> burst.age >= piece.lifetime);
            for (var piece : burst.pieces) {
                piece.step(world);
                piece.leaveStain(world, burst.stains, burst.age);
            }
            return false;
        });
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() == world) clear();
    }

    private static void clear() {
        ACTIVE.clear();
        world = null;
        chipsThisTick = 0;
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || ACTIVE.isEmpty()) return;
        var mc = Minecraft.getInstance();
        if (world == null || mc.level != world) return;
        var buffers = mc.renderBuffers().bufferSource();
        var camera = event.getCamera().getPosition();
        var pose = event.getPoseStack();
        float partial = event.getPartialTick();
        for (Burst burst : ACTIVE) {
            // One skin batch per body. All exposed surfaces and chips share one additional batch.
            var type = RenderType.entityTranslucent(burst.skin);
            VertexConsumer vertices = buffers.getBuffer(type);
            for (var piece : burst.pieces) {
                if (piece.part.chip()) break;
                draw(pose, vertices, camera, piece, burst, partial, false);
            }
            buffers.endBatch(type);
        }
        var type = RenderType.entityTranslucent(WHITE);
        VertexConsumer vertices = buffers.getBuffer(type);
        for (Burst burst : ACTIVE) {
            drawStains(pose.last(), vertices, camera, burst, partial);
            for (var piece : burst.pieces) draw(pose, vertices, camera, piece, burst, partial, true);
        }
        buffers.endBatch(type);
    }

    private static void drawStains(PoseStack.Pose pose, VertexConsumer vertices, Vec3 camera, Burst burst, float t) {
        float age = burst.age + t;
        float fade = Mth.clamp((FragmentMotion.LIFETIME - age) / 24f, 0, 1);
        for (var patch : burst.stains.patches()) {
            if (!patch.pos.closerToCenterThan(camera, 64) || !patch.visible(world)) continue;
            int light = LevelRenderer.getLightColor(world, patch.pos.above());
            for (var pixel : patch.pixels) {
                int alpha = (int) (224 * fade * Mth.clamp((age - pixel.born()) / 2f, 0, 1));
                if (alpha == 0) continue;
                float x0 = (float) (pixel.x0() - camera.x), x1 = (float) (pixel.x1() - camera.x);
                float z0 = (float) (pixel.z0() - camera.z), z1 = (float) (pixel.z1() - camera.z);
                float y = (float) (pixel.y() - camera.y);
                stainVertex(pose, vertices, x0, y, z0, pixel.color(), alpha, light);
                stainVertex(pose, vertices, x0, y, z1, pixel.color(), alpha, light);
                stainVertex(pose, vertices, x1, y, z1, pixel.color(), alpha, light);
                stainVertex(pose, vertices, x1, y, z0, pixel.color(), alpha, light);
            }
        }
    }

    private static void stainVertex(PoseStack.Pose pose, VertexConsumer vertices, float x, float y, float z,
                                    int color, int alpha, int light) {
        vertices.vertex(pose.pose(), x, y, z).color(color >> 16 & 255, color >> 8 & 255, color & 255, alpha)
                .uv(0.5f, 0.5f).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                .normal(pose.normal(), 0, 1, 0).endVertex();
    }

    private static void draw(PoseStack pose, VertexConsumer vertices, Vec3 camera, FragmentMotion p,
                             Burst burst, float t, boolean tissue) {
        Vec3 at = p.previous.lerp(p.position, t);
        if (at.distanceToSqr(camera) > 80 * 80 || !world.hasChunkAt(BlockPos.containing(at))) return;
        int light = LevelRenderer.getLightColor(world, BlockPos.containing(at));
        int alpha = (int) (255 * Mth.clamp((p.lifetime - burst.age - t) / (p.part.chip() ? 9f : 24f), 0, 1));
        pose.pushPose();
        pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
        pose.mulPose(p.previousRotation.slerp(p.rotation, t, new Quaternionf()));
        pose.mulPose(Axis.XP.rotationDegrees(180));
        float unit = p.scale / 16;
        pose.scale(unit, unit, unit);
        for (var section : FractureMesh.of(p, burst.style)) {
            boolean joint = p.part == FragmentMotion.Part.CORPSE && section.part() != FragmentMotion.Part.BODY;
            if (joint) {
                Vector3f pivot = section.pivot();
                pose.pushPose();
                pose.translate(pivot.x, pivot.y, pivot.z + section.lift(p.fallProgress(t), p.fallDirection()));
                pose.mulPose(section.joint(p.fallProgress(t), p.fallDirection()));
                pose.translate(-pivot.x, -pivot.y, -pivot.z);
            }
            for (var face : tissue ? section.tissue() : section.skin()) {
                int color = tissue && !p.part.chip() ? face.color() : p.color;
                int size = tissue ? 64 : burst.style.textureSize;
                drawFace(pose.last(), vertices, face, light, OverlayTexture.NO_OVERLAY, color, alpha, size);
            }
            if (joint) pose.popPose();
        }
        pose.popPose();
    }

    public static void drawFace(PoseStack.Pose pose, VertexConsumer out, FractureMesh.Face f,
                                int light, int overlay, int color, int alpha, int size) {
        int start = f.normal().y == 1 ? 0 : 1;
        vertex(pose, out, f, start, 0, light, overlay, color, alpha, size);
        vertex(pose, out, f, 1 - start, 0, light, overlay, color, alpha, size);
        vertex(pose, out, f, 1 - start, 1, light, overlay, color, alpha, size);
        vertex(pose, out, f, start, 1, light, overlay, color, alpha, size);
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer out, FractureMesh.Face f,
                               int u, int v, int light, int overlay, int color, int alpha, float size) {
        Vector3f o = f.origin(), a = f.across(), b = f.down(), n = f.normal();
        out.vertex(pose.pose(), o.x + u * a.x + v * b.x, o.y + u * a.y + v * b.y, o.z + u * a.z + v * b.z)
                .color(color >> 16 & 255, color >> 8 & 255, color & 255, alpha)
                .uv((f.u() + u * f.width()) / size, (f.v() + v * f.height()) / size)
                .overlayCoords(overlay).uv2(light)
                .normal(pose.normal(), n.x, n.y, n.z).endVertex();
    }
}
