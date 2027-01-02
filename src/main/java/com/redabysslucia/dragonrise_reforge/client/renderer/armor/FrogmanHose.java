package com.redabysslucia.dragonrise_reforge.client.renderer.armor;

import com.redabysslucia.dragonrise_reforge.init.ModItems;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Pose the short centre hose between the chest junction and the mask socket. */
public final class FrogmanHose {
    private FrogmanHose() {}

    // In model units relative to the shared head/body pivot at (0, 24, 0).
    private static final float REST_LENGTH = 1.62F;

    public static void pose(SbmArmorRenderer renderer, LivingEntity entity, HumanoidModel<?> original) {
        if (!entity.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.RU_FROGMAN_HELMET.get())) return;
        var hose = renderer.getInstance().getBone("mouthpieceHose");
        if (hose == null) return; // Allow resource packs without this joint.

        var head = original.head;
        var body = original.body;
        var rotation = new Quaternionf().rotationZYX(head.zRot, head.yRot, head.xRot);
        var socket = new Vector3f(0, -0.06F * head.yScale, -5.69F * head.zScale)
                .rotate(rotation).add(head.x - body.x, head.y - body.y, head.z - body.z);

        // Undo the torso transform, including the two flipped axes in SBM's armor pose.
        rotation.rotationZYX(body.zRot, body.yRot, body.xRot).conjugate();
        socket.rotate(rotation).div(-body.xScale, -body.yScale, body.zScale).sub(0, -1.6F, -5.58F);
        float length = socket.length();
        if (!Float.isFinite(length) || length < 0.01F) return;
        hose.rotation.rotationTo(0, 1, 0, socket.x, socket.y, socket.z);
        hose.yScale = length / REST_LENGTH;
    }
}
