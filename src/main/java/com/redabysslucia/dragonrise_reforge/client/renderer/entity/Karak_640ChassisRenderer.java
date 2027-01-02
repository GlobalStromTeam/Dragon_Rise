package com.redabysslucia.dragonrise_reforge.client.renderer.entity;

import com.atsuishio.superbwarfare.client.model.entity.VehicleModelInstance;
import com.atsuishio.superbwarfare.client.renderer.entity.GeoVehicleRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.util.Mth;

public class Karak_640ChassisRenderer extends GeoVehicleRenderer<VehicleEntity> {
    public Karak_640ChassisRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void transformCustomModelPart(VehicleEntity entity, VehicleModelInstance model, PoseStack stack,
                                         float yaw, float partialTicks) {
        super.transformCustomModelPart(entity, model, stack, yaw, partialTicks);
        float rudder = Mth.lerp(partialTicks, entity.getRudderRotO(), entity.getRudderRot());
        // The imported chassis faces the vehicle's forward axis after a half turn about Y.
        float leftSpin = -1.5f * getLeftWheelRot();
        float rightSpin = -1.5f * getRightWheelRot();
        float frontSteer = Mth.clamp(0.5f * rudder, -25 * Mth.DEG_TO_RAD, 25 * Mth.DEG_TO_RAD);
        applyWheel(model, "wheelL1", 0, leftSpin);
        applyWheel(model, "wheelR1", 0, rightSpin);
        applyWheel(model, "wheelL0Turn", frontSteer, leftSpin);
        applyWheel(model, "wheelR0Turn", frontSteer, rightSpin);
        var steeringWheel = model.getBone("move_control");
        if (steeringWheel != null) {
            steeringWheel.rotation.rotationY(12 * frontSteer);
        }
    }

    private static void applyWheel(VehicleModelInstance model, String name, float steer, float spin) {
        var wheel = model.getBone(name);
        if (wheel != null) wheel.rotation.rotationY(steer).rotateX(spin);
    }
}
