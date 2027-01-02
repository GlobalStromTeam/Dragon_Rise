package com.redabysslucia.dragonrise_reforge.client.toolgun;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.mojang.blaze3d.vertex.*;
import com.redabysslucia.dragonrise_reforge.powertrain.VehiclePowertrain;
import com.redabysslucia.dragonrise_reforge.toolgun.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3d;
import java.util.Map;

@Mod.EventBusSubscriber(modid="dragonrise_reforge",value=Dist.CLIENT)
public final class ToolLights {
    private ToolLights() {}
    public record Lamp(int type,boolean enabled,double x,double y,double z,int rgb,float gain,float size,double hz,boolean night) {
        private static double value(Map<String,Double> m,String k,double def) {return m.getOrDefault(k,def);}
        static Lamp read(VehicleEntity v,Map<String,Double> m,int index) {
            String k=Equipment.lamp(index);
            boolean front=index<2;
            int r=(int)value(m,k+"r",255),g=(int)value(m,k+"g",front?241:index>=6?255:45),b=(int)value(m,k+"b",front?200:index>=6?255:25);
            return new Lamp((int)value(m,k+"type",index/2),value(m,k+"enabled",0)==1,
                    value(m,k+"x",((index&1)==0?1:-1)*v.getBbWidth()*.32),value(m,k+"y",v.getBbHeight()*.4),
                    value(m,k+"z",(front?1:-1)*v.getBbWidth()*.5),r<<16|g<<8|b,(float)value(m,k+"gain",1),
                    (float)value(m,k+"size",.12),value(m,k+"hz",0),value(m,k+"night",0)==1);
        }
        boolean active(boolean dark,boolean powered,boolean brake,boolean reverse,long time){
            if (!enabled || night && !dark || gain<=0 || hz>0 && (time*hz/20)%1>=.5) return false;
            return switch(type){
                case 0,1 -> powered;
                case 2 -> brake;
                case 3 -> reverse;
                default -> true;
            };
        }
        Vec3 position(VehicleEntity v,float tick){
            var pos=v.getVehicleTransform(tick).transformPosition(new Vector3d(x,y,z));
            return new Vec3(pos.x,pos.y,pos.z);
        }
    }

    @SubscribeEvent public static void draw(RenderLevelStageEvent e) {
        if(e.getStage()!=RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        var mc=Minecraft.getInstance();
        if(mc.level==null) return;
        var eye=e.getCamera().getPosition();
        var stack=e.getPoseStack();
        var out=mc.renderBuffers().bufferSource();
        var type=RenderType.debugQuads();
        VertexConsumer vertices=null;
        for(var entity:mc.level.entitiesForRendering()) {
            if(!(entity instanceof VehicleEntity v) || Tuning.of(v)==null || v.isWreck() || v.distanceToSqr(eye)>128*128) continue;
            var map=Tuning.values(v);
            for(int i=0;i<Equipment.LIGHTS;i++) {
                if(map.getOrDefault(Equipment.lamp(i)+"enabled",0d)!=1) continue;
                var lamp=Lamp.read(v,map,i);
                if(!lamp.active(mc.level.isNight(),VehiclePowertrain.engineRunning(v),VehiclePowertrain.braking(v),
                        VehiclePowertrain.signedMps(v)<-.15 || VehiclePowertrain.isReverse(v),mc.level.getGameTime())) continue;
                var delta=lamp.position(v,e.getPartialTick()).subtract(eye);
                stack.pushPose();
                stack.translate(delta.x,delta.y,delta.z);
                stack.mulPose(e.getCamera().rotation());
                if(vertices==null) vertices=out.getBuffer(type);
                for(int n=3;n>=0;n--){
                    float radius=lamp.size*(1+n*.62f);
                    int alpha=Mth.clamp((int)(lamp.gain*(n==0?196:40/n)),0,255);
                    disc(vertices,stack.last(),radius,lamp.rgb,alpha);
                }
                stack.popPose();
            }
        }
        if(vertices!=null)out.endBatch(type);
    }
    private static void disc(VertexConsumer out,PoseStack.Pose pose,float radius,int color,int alpha) {
        int r=color>>16,g=color>>8&255,b=color&255;
        for(int j=0;j<12;j++) {
            double a=Math.PI*j/6, next=Math.PI*(j+1)/6;
            out.vertex(pose.pose(),0,0,0).color(r,g,b,alpha).endVertex();
            out.vertex(pose.pose(),(float)Math.cos(a)*radius,(float)Math.sin(a)*radius,0).color(r,g,b,alpha/3).endVertex();
            out.vertex(pose.pose(),(float)Math.cos(next)*radius,(float)Math.sin(next)*radius,0).color(r,g,b,alpha/3).endVertex();
            out.vertex(pose.pose(),0,0,0).color(r,g,b,alpha).endVertex();
        }
    }
}
