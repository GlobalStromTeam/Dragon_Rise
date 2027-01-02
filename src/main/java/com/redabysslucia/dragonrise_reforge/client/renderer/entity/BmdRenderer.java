package com.redabysslucia.dragonrise_reforge.client.renderer.entity;

import com.atsuishio.superbwarfare.client.model.entity.VehicleModelInstance;
import com.mojang.blaze3d.vertex.PoseStack;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import org.joml.Vector3d;

import java.util.Map;
import java.util.WeakHashMap;

/** BMD-1/2 have overlapping leaves on a V-shaped bow. BMD-3 has one full-width vane. */
public final class BmdRenderer extends DragonriseVehicleRenderer<VehicleEntity> {
    private static final float HINGE_SLOPE = 0.236f;
    private static final float AXIS_X = 1f / (float) Math.sqrt(1 + HINGE_SLOPE * HINGE_SLOPE);
    private final Map<VehicleEntity, Motion> motions = new WeakHashMap<>();

    public BmdRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void transformCustomModelPart(VehicleEntity entity, VehicleModelInstance model,
                                         PoseStack stack, float yaw, float partialTick) {
        super.transformCustomModelPart(entity, model, stack, yaw, partialTick);
        StationPose.apply(entity, model, partialTick);
        var full = model.getBone("move_vane_full");
        var left = model.getBone("move_vane_L");
        var right = model.getBone("move_vane_R");
        if (full == null && (left == null || right == null)) return;
        float progress = motions.computeIfAbsent(entity, e -> new Motion()).sample(entity, partialTick, full != null);
        if (full != null) {
            full.rotation.rotationX(-96f * Mth.DEG_TO_RAD * ease(progress));
        } else {
            // Lift the upper leaf first. Reverse that order as the vehicle leaves water.
            float upper = ease(progress / 0.82f);
            float lower = ease((progress - 0.18f) / 0.82f);
            // The runtime mirrors the Bedrock X coordinates, so the left
            // hinge runs along (+X, 0, -slope) in the renderer's local space.
            left.rotation.rotationAxis(-Mth.HALF_PI * upper, AXIS_X, 0, -HINGE_SLOPE * AXIS_X);
            right.rotation.rotationAxis(-Mth.HALF_PI * lower, AXIS_X, 0, HINGE_SLOPE * AXIS_X);
        }
    }

    private static float ease(float f) {
        f = Mth.clamp(f, 0, 1);
        return f * f * (3 - 2 * f);
    }

    private static final class Motion {
        int lastTick = -1;
        float previous, progress;
        boolean wet;

        float sample(VehicleEntity entity, float partialTick, boolean full) {
            if (entity.tickCount != lastTick) {
                // Sample the bow ahead of the entity box as well as the hull. A little
                // hysteresis prevents rapid oscillation on the bank. Rain alone is dry.
                var bow = entity.getVehicleTransform(1f).transformPosition(
                        new Vector3d(0, wet ? 0.36 : 0.49, full ? 3.39 : 2.91));
                var pos = BlockPos.containing(bow.x, bow.y, bow.z);
                var level = entity.level();
                boolean immersed = entity.getFluidHeight(FluidTags.WATER) > (wet ? 0.08 : 0.18);
                if (!immersed && level.hasChunkAt(pos)) {
                    var fluid = level.getFluidState(pos);
                    immersed = fluid.is(FluidTags.WATER) && pos.getY() + fluid.getHeight(level, pos) > bow.y;
                }
                wet = immersed;
                int dt = lastTick < 0 ? entity.tickCount : entity.tickCount - lastTick;
                lastTick = entity.tickCount;
                float target = wet ? 1f : 0f;
                previous = Mth.approach(progress, target, Math.max(0, dt - 1) / 16f);
                progress = Mth.approach(previous, target, 1f / 16f);
            }
            return Mth.lerp(partialTick, previous, progress);
        }
    }
}
