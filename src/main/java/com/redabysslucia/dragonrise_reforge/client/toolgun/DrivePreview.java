package com.redabysslucia.dragonrise_reforge.client.toolgun;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.Util;
import com.redabysslucia.dragonrise_reforge.powertrain.SprintTelemetry;
import com.redabysslucia.dragonrise_reforge.powertrain.VehiclePowertrain;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import java.util.HashMap;
import java.util.Map;

import static com.redabysslucia.dragonrise_reforge.client.toolgun.DriveCourse.*;

/** Owns just the editor's isolated run. No input packets, changes to vehicle state or saved blocks. */
final class DrivePreview {
    private final RangePhysics physics=new RangePhysics();
    DriveCourse course=HILLS;
    int strength=course.standard, speed=40;
    boolean paused,slow;
    private DriveRun run,reference;
    private boolean invalid;
    DrivePreview() {}
    DrivePreview(DriveCourse scenario) { course=scenario;strength=scenario.standard; }
    private boolean sprint() { return course==SPRINT; }
    double split(int index) { return run==null || invalid?Double.NaN:run.split(index); }
    double stockTime() { return reference==null?Double.NaN:reference.split(3); }
    double stockDistance() {
        if (reference==null || (reference.finish.isEmpty() && reference.published<time*DriveRun.FPS)) return Double.NaN;
        var sample=reference.read(time);
        return sample==null?Double.NaN:sample.distance();
    }
    DriveRun.Frame frame;
    private double time;
    private long last;
    private int limit=90;

    void close() {
        if (run!=null) run.cancelled=true;
        if (reference!=null) reference.cancelled=true;
        run=reference=null;
        frame=null;
        physics.close();
        last=0;
    }
    void restart() { time=0;last=0;paused=false; }
    void changeCourse(DriveCourse next) {
        if (next!=course) { course=next;strength=next.standard; }
        restart();
    }
    void speedBy(int n) { speed=Mth.clamp(speed+n,Math.min(5,limit),limit); }
    void levelBy(int n) { strength=Mth.clamp(strength+n*course.increment,course.min,course.max); }
    void toggle() { if (ended()) restart();else paused=!paused; }
    void seek(double fraction) {
        time=Mth.clamp(fraction,0,1)*duration();
        paused=true;
    }
    boolean ended() { return run!=null && !run.finish.isEmpty() && time>=duration(); }
    double duration() { return run==null?DriveRun.SECONDS:run.limit(); }
    double progress() { return time/duration(); }
    double position() { return time; }
    DriveRun.Frame at(double fraction) {
        double t=duration()*fraction;
        return run==null || run.published<t*DriveRun.FPS ? null:run.read(t);
    }
    double maximumSpeed() { return run==null?0:run.maximumSpeed; }
    String overview() {
        if (run==null || run.published<0) return "";
        var latest=run.read(duration());
        return latest.brakingDistance()>=0?"制动距离  "+metric(latest.brakingDistance())+" m"
                :"行驶距离  "+metric(latest.distance())+" m";
    }
    private static double metric(double number) { return Math.round(number*10)/10d; }
    int wheelCount() { return frame==null?0:frame.gear().getWheels().size(); }
    String message() {
        if (invalid) return "检查挡表";
        if (run==null) return "";
        if (frame==null && !run.finish.isEmpty()) return "无法演算";
        if (frame==null || run.finish.isEmpty() && run.published<time*DriveRun.FPS-1) return "演算中";
        if (ended()) return run.finish;
        if (paused) return "暂停";
        if (frame.brakingDistance()>=0) return "制动";
        return "行驶中";
    }

    private Map<String,Double> settings(Map<String,Double> values) {
        var settings=new HashMap<String,Double>();
        values.forEach((key,value)->{
            if (sprint() && (key.startsWith("F") || key.equals("idle") || key.equals("red"))) settings.put(key,value);
            if (key.equals("floor") || key.startsWith("e.") || key.startsWith("p.") || key.equals("mass")) settings.put(key,value);
        });
        return settings;
    }
    void update(VehicleEntity v,Map<String,Double> values) { update(v,values,null); }
    void update(VehicleEntity v,Map<String,Double> values,Map<String,Double> defaults) {
        if (sprint()) {
            invalid=values.get("idle")>=values.get("red");
            double prev=0;
            for (int i=1;i<=values.get("F");i++) {
                double next=values.get("F"+i+".speed");
                if (next<=prev) invalid=true;
                prev=next;
            }
            if (invalid) {frame=null;last=0;return;}
            if (reference==null) {
                reference=new DriveRun(SPRINT,0,0,settings(defaults),new SprintTelemetry(VehiclePowertrain.originalSpec(v),defaults));
                physics.drive(v,reference);
            }
        }
        var settings=settings(values);
        limit=Math.max(1,Math.min(100,(int)Math.floor(values.get("e.MaxForwardSpeed")+.0001)));
        speedBy(0);
        if (run==null || run.course!=course || run.strength!=strength || run.speed!=speed || !run.settings.equals(settings)) {
            if (run!=null) run.cancelled=true;
            run=new DriveRun(course,strength,speed,settings,sprint()?new SprintTelemetry(VehiclePowertrain.originalSpec(v),settings):null);
            physics.drive(v,run);
            last=0;
        }
        long now=Util.getMillis();
        if (!paused && last!=0 && run.published>=time*DriveRun.FPS-1)
            time+=Math.min(100,now-last)*(slow?.0005:.001);
        time=Math.min(time,duration());
        last=now;
        frame=run.read(time);
    }

    // The camera follows the chassis position, never its pitch or roll. A level horizon shows body motion.
    void draw(GuiGraphics g,VehicleEntity v,int x,int size,int end,float span,float zoom,float pitch,float yaw,float tick) {
        float factor=Math.min(size*(sprint()?.415f:.48f),(end-44)*.68f)/Math.max(span,4)*zoom;
        Vec3 root=frame==null?Vec3.ZERO:frame.root();
        var pose=g.pose();
        float unit=pose.last().pose().m00();
        pose.pushPose();
        try {
            pose.translate(x+size*.414f,68+(end-68)*(sprint()?.61f:.54f),230);
            pose.last().pose().scale(1,1,Math.min(1,180/(factor*45)));
            PreviewLighting.scale(pose,factor);
            boolean overhead=course==SLALOM;
            pose.mulPose(Axis.XP.rotationDegrees(Mth.clamp(pitch+(overhead?35:sprint()?4:0),4,80)));
            pose.mulPose(Axis.YP.rotationDegrees(yaw+(overhead?48:sprint()?42:33)));
            pose.translate(overhead?0:-root.x,-root.y-v.getBbHeight()*.48,-root.z);
            road(g,root,span);
            if (sprint()) SprintMarkers.draw(g,root.z,unit,yaw+42);
            if (frame==null) return;
            pose.translate(root.x,root.y,root.z);
            var inverse=new Quaternionf().rotationYXZ((float)Math.toRadians(-v.getYRot()),
                    (float)Math.toRadians(v.getXRot()),(float)Math.toRadians(v.getRoll())).invert();
            pose.mulPose(new Quaternionf(frame.rotation()).mul(inverse));
            BarrelMotion.drive(v,frame.gear());
            PreviewLighting.render(g,v,pose,tick,LightTexture.FULL_BRIGHT);
        } finally {
            BarrelMotion.endPreview();
            pose.popPose();
        }
    }

    private void road(GuiGraphics g,Vec3 center,float span) {
        var renderer=Minecraft.getInstance().getBlockRenderer();
        var lime=renderer.getBlockModel(Blocks.LIME_CONCRETE.defaultBlockState()).getParticleIcon();
        var white=renderer.getBlockModel(Blocks.WHITE_CONCRETE.defaultBlockState()).getParticleIcon();
        var amber=renderer.getBlockModel(Blocks.YELLOW_CONCRETE.defaultBlockState()).getParticleIcon();
        var edge=renderer.getBlockModel(Blocks.GRAY_CONCRETE.defaultBlockState()).getParticleIcon();
        var type=RenderType.text(InventoryMenu.BLOCK_ATLAS);
        var out=g.bufferSource().getBuffer(type);
        var pose=g.pose().last();
        int here=(int)Math.floor(center.z);
        for (int j=Math.max(START,here-32)*2;j<(here+40)*2;j++) {
            float z=j*.5f;
            float next=z+.5f;
            boolean mark=course==STOP && z==strength;
            for (int side=-HALF_WIDTH;side<=HALF_WIDTH;side+=2*HALF_WIDTH) {
                float a=h(side,z), b=h(side,next);
                float top=side>0?a:b,far=side>0?b:a;
                float z0=side>0?z:next, z1=side>0?next:z;
                for (int row=0;row<=Math.max(a,b)+4;row++) {
                    int shade=row==0?160:135;
                    var wall=row==0?lime:edge;
                    point(out,pose,side,top-row,z0,wall.getU0(),wall.getV0(),shade,center,span);
                    point(out,pose,side,far-row,z1,wall.getU1(),wall.getV0(),shade,center,span);
                    point(out,pose,side,far-row-1,z1,wall.getU1(),wall.getV1(),shade,center,span);
                    point(out,pose,side,top-row-1,z0,wall.getU0(),wall.getV1(),shade,center,span);
                }
            }
            for (int i=-HALF_WIDTH;i<HALF_WIDTH;i++) {
                float a=h(i,z), b=h(i,next), c=h(i+1,next), d=h(i+1,z);
                float slope=(b-a+c-d);
                int light=Mth.clamp((int)(232-56*slope+25*(a-d)),145,255);
                if (((i+Math.floorDiv(j,2))&1)==1) light-=6;
                boolean kerb=i==-5 || i==4;
                boolean stripes=sprint() && z>=0 && z<=100 && ((j<2) || j>=198);
                boolean dash=sprint() && j>=0 && j<200 && (i==-4 || i==3) && Math.floorMod(j,10)<4;
                boolean split=sprint() && j>0 && j<200 && j%50==0;
                TextureAtlasSprite sprite=stripes?((j+i)%2==0?white:edge):dash?white:split||mark?amber:kerb?(Math.floorMod(j,8)<4?white:edge):lime;
                if (Math.abs(i)>5) light-=32;
                float v0=sprite.getV0(),v1=sprite.getV1(),mid=(v0+v1)/2;
                if ((j&1)==0) v1=mid;else v0=mid;
                point(out,pose,i,a,z,sprite.getU0(),v0,light,center,span);
                point(out,pose,i,b,next,sprite.getU0(),v1,light,center,span);
                point(out,pose,i+1,c,next,sprite.getU1(),v1,light,center,span);
                point(out,pose,i+1,d,z,sprite.getU1(),v0,light,center,span);
            }
        }
        g.bufferSource().endBatch(type);
    }

    private float h(int x,float z) { return (float)course.height(x,z,strength); }
    private static void point(VertexConsumer out,PoseStack.Pose pose,float x,float y,float z,
                              float u,float v,int tint,Vec3 center,float span) {
        double across=(x-center.x)/(.22*span),along=(z-center.z)/(.42*span);
        tint-=Math.round(107*Math.max(0,1-across*across-along*along)*Math.max(0,1-Math.max(0,center.y-y)*.6));
        tint=Math.max(18,tint);
        out.vertex(pose.pose(),x,y,z).color(tint,tint,tint,255).uv(u,v).uv2(LightTexture.FULL_BRIGHT).endVertex();
    }
}
