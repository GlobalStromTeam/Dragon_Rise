package com.redabysslucia.dragonrise_reforge.client.renderer.entity;

import com.atsuishio.superbwarfare.client.model.entity.VehicleModelInstance;
import com.mojang.blaze3d.vertex.PoseStack;
import com.redabysslucia.dragonrise_reforge.entities.FieldArtilleryEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import org.joml.Vector3f;

public final class TampellaRenderer extends DragonriseVehicleRenderer<FieldArtilleryEntity> {
    public TampellaRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void transformCustomModelPart(FieldArtilleryEntity entity, VehicleModelInstance instance,
                                         PoseStack stack, float yaw, float partialTick) {
        super.transformCustomModelPart(entity, instance, stack, yaw, partialTick);
        var barrel = instance.getBone("barrel");
        var arm = instance.getBone("move_elevation");
        if (barrel == null || arm == null) return;

        // 炮管和升降杆都挂在 turret 下。将管夹偏移旋转到炮架坐标，再由杆底指向管夹。
        var toClamp = barrel.rotation.transform(new Vector3f(0, -2.8f, -35.1f))
                .add(0, barrel.y - arm.y, barrel.z - arm.z);
        arm.rotation.rotationX((float) Math.atan2(toClamp.z, toClamp.y));
        arm.yScale = toClamp.length() / 12f;
    }
}
