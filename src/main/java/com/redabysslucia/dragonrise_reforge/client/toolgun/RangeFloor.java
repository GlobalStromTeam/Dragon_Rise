package com.redabysslucia.dragonrise_reforge.client.toolgun;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.Blocks;

/** Full-sized lime concrete tiles, sharing a single flat collision surface at y=0. */
final class RangeFloor {
    private RangeFloor() {}
    static void draw(GuiGraphics graphics, int r,float yaw,float span,net.minecraft.world.phys.Vec3 offset) {
        var stack=graphics.pose();
        var pose=stack.last();
        var block=Blocks.LIME_CONCRETE.defaultBlockState();
        var sprite=Minecraft.getInstance().getBlockRenderer().getBlockModel(block).getParticleIcon();
        var type=RenderType.text(InventoryMenu.BLOCK_ATLAS);
        var buffer=graphics.bufferSource().getBuffer(type);
        double c=Math.cos(Math.toRadians(yaw)),s=Math.sin(Math.toRadians(yaw));
        for (int z=-r;z<r;z++) for (int x=-r;x<r;x++) {
            float u=sprite.getU0(),v=sprite.getV0(),u1=sprite.getU1(),v1=sprite.getV1();
            int color=((x+z)&1)==0?255:248;
            vertex(buffer,pose,x,z,u,v,color,offset,c,s,span);
            vertex(buffer,pose,x,z+1,u,v1,color,offset,c,s,span);
            vertex(buffer,pose,x+1,z+1,u1,v1,color,offset,c,s,span);
            vertex(buffer,pose,x+1,z,u1,v,color,offset,c,s,span);
        }
        graphics.bufferSource().endBatch(type);
        stack.pushPose();
        stack.translate(0,.012,0);
        stack.mulPose(Axis.XP.rotationDegrees(90));
        stack.scale(.01f,.01f,.01f);
        int line=r*100;
        for (int p=-line;p<=line;p+=100) {
            graphics.fill(p,-line,p+2,line,0x3326440c);
            graphics.fill(-line,p,line,p+2,0x3326440c);
        }
        stack.popPose();

    }
    private static void vertex(VertexConsumer out,PoseStack.Pose pose,float x,float z,float u,float v,int light,
                               net.minecraft.world.phys.Vec3 offset,double c,double s,double span) {
        // Shade the floor vertices instead of stacking coplanar transparent quads under the tracks.
        double dx=x-offset.x,dz=z-offset.z;
        double across=(c*dx+s*dz)/(.21*span),along=(c*dz-s*dx)/(.42*span);
        light-=Math.round(135*Math.max(0,1-across*across-along*along));
        out.vertex(pose.pose(),x,0,z).color(light,light,light,255).uv(u,v)
                .uv2(LightTexture.FULL_BRIGHT).endVertex();
    }
}
