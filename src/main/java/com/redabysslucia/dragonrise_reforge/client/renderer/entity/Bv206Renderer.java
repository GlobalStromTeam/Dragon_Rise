package com.redabysslucia.dragonrise_reforge.client.renderer.entity;

import com.atsuishio.superbwarfare.client.model.entity.VehicleModelInstance;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.runtime.BoneState;
import com.mojang.blaze3d.vertex.PoseStack;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

import java.util.Map;
import java.util.WeakHashMap;

/** Four short belts on the two independently articulated SBW chassis sections. */
public final class Bv206Renderer extends DragonriseVehicleRenderer<VehicleEntity> {
    private enum WheelSide { LEFT, RIGHT }
    private final Map<VehicleModelInstance, Belt[]> rigs = new WeakHashMap<>();

    public Bv206Renderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void transformCustomModelPart(VehicleEntity entity, VehicleModelInstance model,
                                         PoseStack stack, float yaw, float partialTick) {
        super.transformCustomModelPart(entity, model, stack, yaw, partialTick);
        var belts = rigs.computeIfAbsent(model, m -> new Belt[] {
                new Belt(m, WheelSide.LEFT, true), new Belt(m, WheelSide.RIGHT, true),
                new Belt(m, WheelSide.LEFT, false), new Belt(m, WheelSide.RIGHT, false)
        });
        for (var belt : belts) belt.apply();
        var cab = model.getBone("move_cab");
        if (cab == null) return;
        followCab(model.getBone("move_ramL"), cab);
        followCab(model.getBone("move_ramR"), cab);
        followCab(model.getBone("move_hoseL"), cab);
        followCab(model.getBone("move_hoseR"), cab);
    }

    // The two hydraulic rods and the flexible harnesses run along -Z at rest.
    // Keep the rear lug fixed and aim at the rotating lug in the cab's frame.
    private static void followCab(BoneState link, BoneState cab) {
        if (link == null) return;
        var joint = cab.definition();
        var anchor = link.definition();
        var offset = new Vector3f(anchor.pivotX() - joint.pivotX(),
                anchor.pivotY() - joint.pivotY(), anchor.pivotZ() - joint.pivotZ());
        float length = (12.9f + 9.2f) / 16;
        var tip = cab.rotation.transform(new Vector3f(offset).sub(0, 0, length)).sub(offset);
        link.zScale = tip.length() / length;
        link.rotation.rotationTo(0, 0, -1, tip.x, tip.y, tip.z);
    }

    private final class Belt {
        private static final float WHEEL_RADIUS = 3.656f;
        private final WheelSide side;
        private final BoneState[] links;
        private final BoneState drive, roller;
        private final float[] y, z, angle;
        private final float pitch;

        Belt(VehicleModelInstance model, WheelSide side, boolean front) {
            this.side = side;
            String marker = side == WheelSide.LEFT ? "L" : "R";
            String suffix = marker + (front ? "F" : "R");
            drive = model.getBone("move_drive" + suffix);
            roller = model.getBone("move_return" + suffix);
            String prefix = "move_belt" + suffix + "_";
            int n = 0;
            while (model.getBone(prefix + n) != null) n++;
            links = new BoneState[n];
            y = new float[n];
            z = new float[n];
            angle = new float[n];
            for (int i = 0; i < n; i++) {
                links[i] = model.getBone(prefix + i);
                var def = links[i].definition();
                y[i] = def.pivotY() * 16;
                z[i] = def.pivotZ() * 16;
            }
            // Consecutive pivots on the lower straight give the authored link pitch.
            pitch = n > 1 ? Math.abs(z[1] - z[0]) : 0;
            for (int i = 0; i < n; i++) {
                int a = (i + n - 1) % n, b = (i + 1) % n;
                angle[i] = (float)Math.atan2(z[b] - z[a], y[b] - y[a]);
            }
        }

        void apply() {
            if (pitch < 0.01f) return;
            float distance = -1.5f * WHEEL_RADIUS * (side == WheelSide.LEFT ? getLeftWheelRot() : getRightWheelRot());
            if (drive != null) drive.rotation.rotationX(distance / 3.03f);
            if (roller != null) roller.rotation.rotationX(distance / 1.90f);
            float travel = distance / pitch;
            // All shoes have the same profile. Only the fractional pitch is visible.
            float t = travel - Mth.floor(travel);
            for (int i = 0; i < links.length; i++) {
                int next = (i + 1) % links.length;
                float yi = Mth.lerp(t, y[i], y[next]), zi = Mth.lerp(t, z[i], z[next]);
                var link = links[i];
                link.y = link.definition().bindY() + yi - y[i];
                link.z = link.definition().bindZ() + zi - z[i];
                float delta = angle[next] - angle[i];
                if (delta > Mth.PI) delta -= Mth.TWO_PI;
                if (delta < -Mth.PI) delta += Mth.TWO_PI;
                link.rotation.rotationX(delta * t);
            }
        }
    }
}
