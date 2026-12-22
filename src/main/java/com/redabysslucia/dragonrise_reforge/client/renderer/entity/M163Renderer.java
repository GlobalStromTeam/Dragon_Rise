package com.redabysslucia.dragonrise_reforge.client.renderer.entity;

import com.atsuishio.superbwarfare.client.model.entity.VehicleModelInstance;
import com.atsuishio.superbwarfare.client.renderer.entity.GeoVehicleRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.redabysslucia.dragonrise_reforge.entities.M113Entity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.util.Mth;

import java.util.Map;
import java.util.WeakHashMap;

public final class M163Renderer extends GeoVehicleRenderer<M113Entity> {
    private final Map<M113Entity, Rotor> rotors = new WeakHashMap<>();

    public M163Renderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void transformCustomModelPart(M113Entity vehicle, VehicleModelInstance model, PoseStack stack,
                                         float yaw, float partialTicks) {
        super.transformCustomModelPart(vehicle, model, stack, yaw, partialTicks);
        var barrels = model.getBone("move_rotor");
        var cannon = vehicle.getGunData("Cannon");
        if (barrels == null || cannon == null) return;

        // Only the barrel cluster spins. Use the magazine count so remote clients see the same firing cue.
        var rotor = rotors.computeIfAbsent(vehicle, unused -> new Rotor());
        float angle = rotor.sample(vehicle.tickCount, partialTicks, cannon.ammo.get());
        barrels.rotation.set(barrels.definition().bindRotation()).rotateZ(angle);
    }

    private static final class Rotor {
        private int lastAmmo = -1;
        private int lastShot = -100;
        private float lastTime;
        private float angle;

        float sample(int tick, float partialTicks, int ammo) {
            if (ammo < lastAmmo && tick - lastTime < 10) lastShot = tick;
            lastAmmo = ammo;
            float time = tick + partialTicks;
            float speed = Mth.clamp((lastShot + 8 - time) / 5f, 0f, 1f);
            angle = (angle + speed * Mth.clamp(time - lastTime, 0f, 2f) * 0.73f) % Mth.TWO_PI;
            lastTime = time;
            return angle;
        }
    }
}
