package com.redabysslucia.dragonrise_reforge.client.model.entity;

import com.atsuishio.superbwarfare.client.PoseTool;
import com.atsuishio.superbwarfare.item.gun.GunItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.redabysslucia.dragonrise_reforge.client.particle.FragmentMotion.Part;
import com.redabysslucia.dragonrise_reforge.client.particle.FractureMesh.Face;
import com.redabysslucia.dragonrise_reforge.client.particle.PeacekeeperMesh;
import com.redabysslucia.dragonrise_reforge.client.particle.PeacekeeperMesh.Style;
import com.redabysslucia.dragonrise_reforge.client.particle.TerroristFragments;
import com.redabysslucia.dragonrise_reforge.entities.ArmedNpc;
import com.redabysslucia.dragonrise_reforge.entities.PeacekeeperEntity;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.PathfinderMob;

import java.util.EnumMap;
import java.util.List;

public class TerroristModel<T extends PathfinderMob & ArmedNpc> extends PlayerModel<T> {
    private static final EnumMap<Style, EnumMap<Part, List<Face>>> UNIFORMS = new EnumMap<>(Style.class);
    static {
        for (var style : List.of(Style.BARE, Style.BLUE_HELMET)) {
            var mesh = new EnumMap<Part, List<Face>>(Part.class);
            for (var part : List.of(Part.HEAD, Part.BODY, Part.LEFT_ARM, Part.RIGHT_ARM, Part.LEFT_LEG, Part.RIGHT_LEG))
                mesh.put(part, PeacekeeperMesh.whole(part, style));
            UNIFORMS.put(style, mesh);
        }
    }
    private Style style = Style.CLASSIC;

    public TerroristModel(ModelPart root) {
        super(root, false);
    }

    @Override
    public void prepareMobModel(T mob, float limbSwing, float amount, float partialTick) {
        super.prepareMobModel(mob, limbSwing, amount, partialTick);
        style = mob instanceof PeacekeeperEntity soldier
                ? (soldier.uniform.helmet ? Style.BLUE_HELMET : Style.BARE) : Style.CLASSIC;
        if (!mob.canUseHands()) {
            rightArmPose = leftArmPose = ArmPose.EMPTY;
            return;
        }
        var stack = mob.getMainHandItem();
        ArmPose pose = stack.getItem() instanceof GunItem
                ? PoseTool.pose(mob, InteractionHand.MAIN_HAND, stack)
                : stack.isEmpty() ? ArmPose.EMPTY : ArmPose.ITEM;
        boolean right = mob.getMainArm() == HumanoidArm.RIGHT;
        rightArmPose = right ? pose : ArmPose.EMPTY;
        leftArmPose = right ? ArmPose.EMPTY : pose;
    }

    @Override
    public void renderToBuffer(PoseStack pose, VertexConsumer out, int light, int overlay,
                               float r, float g, float b, float a) {
        if (style == Style.CLASSIC) {
            super.renderToBuffer(pose, out, light, overlay, r, g, b, a);
            return;
        }
        // Reuse vanilla and SBW joint rotations, including the offset between the arm pivot and sleeve.
        int rgb = (int) (r * 255) << 16 | (int) (g * 255) << 8 | (int) (b * 255);
        for (var entry : UNIFORMS.get(style).entrySet()) {
            Part part = entry.getKey();
            ModelPart joint = switch (part) {
                case HEAD -> head;
                case BODY -> body;
                case LEFT_ARM -> leftArm;
                case RIGHT_ARM -> rightArm;
                case LEFT_LEG -> leftLeg;
                case RIGHT_LEG -> rightLeg;
                default -> throw new IllegalStateException("Unexpected uniform part " + part);
            };
            if (!joint.visible || joint.skipDraw) continue;
            pose.pushPose();
            joint.translateAndRotate(pose);
            pose.scale(1f/16, 1f/16, 1f/16);
            switch (part) {
                case HEAD -> pose.translate(0, -4, 0);
                case RIGHT_ARM -> pose.translate(-1, 4, 0);
                case LEFT_ARM -> pose.translate(1, 4, 0);
                default -> pose.translate(0, 6, 0);
            }
            for (var face : entry.getValue())
                TerroristFragments.drawFace(pose.last(), out, face, light, overlay, rgb, (int) (a * 255), 32);
            pose.popPose();
        }
    }
}
