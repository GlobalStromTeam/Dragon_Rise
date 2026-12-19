package com.redabysslucia.dragonrise_reforge.client.renderer.entity;

import com.atsuishio.superbwarfare.client.model.entity.VehicleModelInstance;
import com.atsuishio.superbwarfare.client.renderer.entity.GeoVehicleRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.redabysslucia.dragonrise_reforge.entities.WarbirdEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;

public final class WarbirdRenderer extends GeoVehicleRenderer<WarbirdEntity> {
    public WarbirdRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void rotateVehicleAxis(WarbirdEntity entity, PoseStack stack, float yaw, float partialTicks) {
        stack.translate(0, entity.wheelGroundOffset(partialTicks), 0);
        super.rotateVehicleAxis(entity, stack, yaw, partialTicks);
    }

    @Override
    public void transformCustomModelPart(WarbirdEntity entity, VehicleModelInstance instance,
                                         PoseStack stack, float yaw, float partialTicks) {
        super.transformCustomModelPart(entity, instance, stack, yaw, partialTicks);
        // The animation file keeps this bone separate during baking. SBW supplies its live phase.
        var propeller = instance.getBone("propeller");
        if (propeller != null) {
            float phase = Mth.lerp(partialTicks, entity.getPropellerRotO(), entity.getPropellerRot());
            propeller.rotation.rotateZ(-phase);
        }

        if (entity.getMaxPassengers() < 2) return;
        // Only the two removable meshes follow the magazine. The rails stay on the wing.
        var payload = entity.getGunData(0, 1);
        int count = payload == null ? 0 : payload.ammo.get();
        for (int i = 1; i <= 2; i++) {
            var model = instance.getBone("move_payload_" + i);
            if (model != null) model.visible = i <= count;
        }

        var passenger = entity.getNthEntity(1);
        if (passenger == null) return;
        var rear = instance.getBone("move_rear_gun");
        if (rear == null) return;

        // Undo GeoVehicleRenderer.rotateVehicleAxis. The mesh already faces the tail (+Z).
        float pitch = entity.getPitch(partialTicks) + Mth.lerp(partialTicks, entity.getFakePitchO(), entity.getFakePitch());
        float roll = entity.getRoll(partialTicks) + Mth.lerp(partialTicks, entity.getFakeRollO(), entity.getFakeRoll());
        var view = passenger.getViewVector(partialTicks).toVector3f();
        new Quaternionf().rotationYXZ((180f - yaw) * Mth.DEG_TO_RAD, -pitch * Mth.DEG_TO_RAD,
                -roll * Mth.DEG_TO_RAD).transformInverse(view);
        rear.rotation.rotateY((float) Math.atan2(view.x, view.z))
                .rotateX((float) Math.atan2(-view.y, Math.hypot(view.x, view.z)));
    }
}
