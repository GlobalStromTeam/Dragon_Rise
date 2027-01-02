package com.redabysslucia.dragonrise_reforge.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.redabysslucia.dragonrise_reforge.client.toolgun.ToolClient;
import com.redabysslucia.dragonrise_reforge.init.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemRenderer.class)
abstract class ToolDisplayMixin {
    // OBJ quad 625..628: upper edge at y=.7361 z=.5968, tilted 45 degrees.
    @Inject(method="render",at=@At(value="INVOKE",target="Lnet/minecraft/client/renderer/entity/ItemRenderer;renderModelLists(Lnet/minecraft/client/resources/model/BakedModel;Lnet/minecraft/world/item/ItemStack;IILcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;)V",shift=At.Shift.AFTER))
    private void dr$screen(ItemStack stack,ItemDisplayContext mode,boolean left,PoseStack pose,MultiBufferSource buffers,
                           int light,int overlay,BakedModel model,CallbackInfo ci) {
        if (!mode.firstPerson() || !stack.is(ModItems.TOOL_GUN.get())) return;
        var font=Minecraft.getInstance().font;
        pose.pushPose();
        pose.translate(.50703,.7385,.5992);
        pose.mulPose(Axis.XP.rotationDegrees(-45));
        pose.scale(.0031f,-.0031f,.0031f);
        for (int y=1;y<=40;y+=9) font.drawInBatch("            ",-24,y,0xffffffff,false,
                pose.last().pose(),buffers,Font.DisplayMode.NORMAL,0xff102a41,15728880);
        pose.translate(0,0,.8);
        String[] rows={ToolClient.mode(),ToolClient.data()};
        for (int i=0;i<2;i++) font.drawInBatch(rows[i],-font.width(rows[i])*.5f,9+i*19,
                i==0?0xff94eeff:0xffffffff,false,pose.last().pose(),buffers,Font.DisplayMode.NORMAL,0,15728880);
        pose.popPose();
    }
}
