package com.redabysslucia.dragonrise_reforge.client.renderer.entity;

import com.atsuishio.superbwarfare.client.model.entity.VehicleModelInstance;
import com.atsuishio.superbwarfare.client.renderer.entity.GeoVehicleRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.redabysslucia.dragonrise_reforge.entities.F35BEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.util.Mth;

public class F35BRenderer extends GeoVehicleRenderer<F35BEntity> {
    public F35BRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void transformCustomModelPart(F35BEntity entity, VehicleModelInstance instance,
                                         PoseStack stack, float yaw, float partialTicks) {
        super.transformCustomModelPart(entity, instance, stack, yaw, partialTicks);

        float progress = entity.getVtolProgress(partialTicks);
        rotateX(instance, "move_vtol_lid", 77f * stage(progress, 0f, 0.55f));
        rotateX(instance, "move_vtol_nozzle", 90f * stage(progress, 0.18f, 1f));
        float lower = 95f * stage(progress, 0.05f, 0.65f);
        rotateZ(instance, "move_vtol_lower_r", lower);
        rotateZ(instance, "move_vtol_lower_l", -lower);
        float auxiliary = 53f * stage(progress, 0.05f, 0.55f);
        rotateZ(instance, "move_vtol_aux_r", -auxiliary);
        rotateZ(instance, "move_vtol_aux_l", auxiliary);
        var fan = instance.getBone("move_vtol_fan");
        if (fan != null) fan.rotation.rotateY(entity.getFanAngle(partialTicks) * Mth.DEG_TO_RAD);

        // 由原生弹仓计数控制独立挂件，保留两侧舱壁和导轨。
        var payload = entity.getGunData(0, 1);
        int count = payload == null ? 0 : payload.ammo.get();
        for (int i = 1; i <= 4; i++) {
            var part = instance.getBone("move_bay_payload_" + i);
            if (part != null) part.visible = i <= count;
        }

        float doors = entity.getBayProgress(partialTicks);
        float outer = 90f * stage(doors, 0f, 0.87f);
        float inner = 84f * stage(doors, 0.14f, 1f);
        rotateZ(instance, "move_bay_outer_r", outer);
        rotateZ(instance, "move_bay_outer_l", -outer);
        rotateZ(instance, "move_bay_inner_r", -inner);
        rotateZ(instance, "move_bay_inner_l", inner);

        // SBW 固定翼引擎提供上一刻和当前舵角。切入悬停时逐步消除固定翼残留舵角。
        float hover = stage(progress, 0.15f, 0.85f);
        float cruise = 1f - hover;
        rotateX(instance, "move_aileron_l", cruise * Mth.lerp(partialTicks, entity.getFlap1LRotO(), entity.getFlap1LRot()));
        rotateX(instance, "move_aileron_r", cruise * Mth.lerp(partialTicks, entity.getFlap1RRotO(), entity.getFlap1RRot()));
        rotateX(instance, "move_stabilator_l", cruise * Mth.lerp(partialTicks, entity.getFlap2LRotO(), entity.getFlap2LRot()));
        rotateX(instance, "move_stabilator_r", cruise * Mth.lerp(partialTicks, entity.getFlap2RRotO(), entity.getFlap2RRot()));
        rotateX(instance, "move_flap_l", 23f * hover + cruise * Mth.lerp(partialTicks, entity.getFlap1L2RotO(), entity.getFlap1L2Rot()));
        rotateX(instance, "move_flap_r", 23f * hover + cruise * Mth.lerp(partialTicks, entity.getFlap1R2RotO(), entity.getFlap1R2Rot()));

        // 倾斜垂尾的铰线从 (±23,30,79) 指向 (±36,66,94)，直接绕模型空间的铰线转动。
        float rudder = cruise * Mth.clamp(Mth.lerp(partialTicks, entity.getFlap3RotO(), entity.getFlap3Rot()), -20f, 20f);
        var left = instance.getBone("move_rudder_l");
        var right = instance.getBone("move_rudder_r");
        if (left != null) left.rotation.rotateAxis(rudder * Mth.DEG_TO_RAD, -13f, 36f, 15f);
        if (right != null) right.rotation.rotateAxis(rudder * Mth.DEG_TO_RAD, 13f, 36f, 15f);
    }

    private static float stage(float progress, float start, float end) {
        float t = Mth.clamp((progress - start) / (end - start), 0f, 1f);
        return t * t * (3f - 2f * t);
    }

    private static void rotateX(VehicleModelInstance instance, String name, float degrees) {
        var bone = instance.getBone(name);
        if (bone != null) bone.rotation.rotateX(degrees * Mth.DEG_TO_RAD);
    }

    private static void rotateZ(VehicleModelInstance instance, String name, float degrees) {
        var bone = instance.getBone(name);
        if (bone != null) bone.rotation.rotateZ(degrees * Mth.DEG_TO_RAD);
    }
}
