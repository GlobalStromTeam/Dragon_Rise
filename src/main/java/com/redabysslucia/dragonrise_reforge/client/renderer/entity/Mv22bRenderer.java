package com.redabysslucia.dragonrise_reforge.client.renderer.entity;

import com.atsuishio.superbwarfare.client.model.entity.VehicleModelInstance;
import com.atsuishio.superbwarfare.client.renderer.entity.GeoVehicleRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.redabysslucia.dragonrise_reforge.entities.Mv22bEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.util.Mth;

public class Mv22bRenderer extends GeoVehicleRenderer<Mv22bEntity> {
    public Mv22bRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void transformCustomModelPart(Mv22bEntity entity, VehicleModelInstance model,
                                         PoseStack stack, float yaw, float partialTicks) {
        super.transformCustomModelPart(entity, model, stack, yaw, partialTicks);
        float cruise = entity.getConversion(partialTicks);
        float spin = entity.getRotorDegrees(partialTicks) * Mth.DEG_TO_RAD;
        // 每副旋翼在短舱局部坐标系里绕主轴旋转，倾转时桨盘始终垂直于主轴。
        pitch(model, "move_nacelle_l", -90f * cruise);
        pitch(model, "move_nacelle_r", -90f * cruise);
        var left = model.getBone("move_rotor_l");
        var right = model.getBone("move_rotor_r");
        if (left != null) left.rotation.rotateY(spin);
        if (right != null) right.rotation.rotateY(-spin);

        float down = 52f * (1f - cruise);
        pitch(model, "move_flap_l", down + cruise * Mth.lerp(partialTicks, entity.getFlap1LRotO(), entity.getFlap1LRot()));
        pitch(model, "move_flap_r", down + cruise * Mth.lerp(partialTicks, entity.getFlap1RRotO(), entity.getFlap1RRot()));
        pitch(model, "move_elevator", cruise * Mth.lerp(partialTicks, entity.getFlap2LRotO(), entity.getFlap2LRot()));
    }

    private static void pitch(VehicleModelInstance model, String name, float degrees) {
        var bone = model.getBone(name);
        if (bone != null) bone.rotation.rotateX(degrees * Mth.DEG_TO_RAD);
    }
}
