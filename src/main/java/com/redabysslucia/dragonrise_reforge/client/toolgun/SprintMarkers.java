package com.redabysslucia.dragonrise_reforge.client.toolgun;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Roadside markers are world anchored. Only the faces turn to keep the metre labels legible. */
final class SprintMarkers {
    private SprintMarkers() {}
    static void draw(GuiGraphics g,double travel,float scale,float yaw) {
        var stack=g.pose();
        var matrix=new Matrix4f(stack.last().pose());
        int far=Math.sin(Math.toRadians(yaw))>=0?1:-1;
        int lo=Math.max(0,(int)Math.floor((travel-32)/5)*5);
        int hi=Math.min(100,(int)travel+40);
        for (int z=lo;z<=hi;z+=5) {
            Vector3f anchor=matrix.transformPosition(new Vector3f(far*5.5f,0,z));
            stack.pushPose();
            stack.last().pose().identity().translate(anchor).scale(scale,scale,1);
            g.fill(-5,-2,6,1,0x660e1d0e);
            if (z%10==0) {
                int color=z==0?0xff137851:z==100?0xffb53d22:0xff225981;
                int w=z==100?19:16;
                g.fill(-2,-28,2,0,0xff3d4549);
                g.fill(-1,-28,1,0,0xffd8dede);
                g.fill(-w,-39,w,-23,0xff193344);
                g.fill(1-w,-38,w-1,-24,0xfff8fbfe);
                g.fill(2-w,-37,w-2,-25,color);
                String label=z+" m";
                var font=Minecraft.getInstance().font;
                g.drawString(font,label,-font.width(label)/2,-35,0xffffffff,false);
            } else {
                g.fill(-2,-11,2,0,0xff34404a);
                g.fill(-2,-10,2,-4,0xfff6f4e8);
                g.fill(-2,-9,2,-7,0xffdd471f);
            }
            stack.popPose();
            var cone=matrix.transformPosition(new Vector3f(-far*5.5f,0,z));
            stack.pushPose();
            stack.last().pose().identity().translate(cone).scale(scale,scale,1);
            g.fill(-6,-2,6,1,0x6632291d);
            g.fill(-5,-3,5,0,0xff44342d);
            g.fill(-4,-4,4,-2,0xffed6019);
            g.fill(-3,-7,3,-4,0xffff771d);
            g.fill(-2,-9,2,-7,0xfffff1ce);
            g.fill(-1,-12,1,-9,0xfff57022);
            stack.popPose();
        }
    }
}
