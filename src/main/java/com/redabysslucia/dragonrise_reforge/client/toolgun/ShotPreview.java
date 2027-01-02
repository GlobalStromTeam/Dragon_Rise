package com.redabysslucia.dragonrise_reforge.client.toolgun;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.redabysslucia.dragonrise_reforge.toolgun.Recoil;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Map;
import java.util.Random;

/** A render-only shot timeline. No level events, entity animation calls, network or ammunition writes. */
final class ShotPreview {
    private static final double RELEASE=.085, SPARKS=.23, SMOKE=.68;
    private final RangePhysics range=new RangePhysics();
    private double time, interval, duration;
    private RangePhysics.Frame sample;
    String physicsLabel() { return range.label(); }
    void close() { reset();range.close(); }
    float depthScale(float factor) { return Math.min(1,140f/(factor*range.radius()*1.5f)); }
    void floor(GuiGraphics graphics,VehicleEntity v,float span) {
        RangeFloor.draw(graphics,range.radius(),v.getYRot(),span,sample==null?Vec3.ZERO:sample.origin());
    }
    private long last;
    private int count, heard;
    private boolean slow, paused, audible=true;
    private String key="";
    private double travel;
    private Vec3 axis=Vec3.ZERO;
    private final java.util.List<SimpleSoundInstance> sounds=new java.util.ArrayList<>(3);
    boolean burst() { return count==3; }
    double age() { return time-Math.max(0,heard-1)*interval; }

    boolean slow() { return slow; }
    boolean paused() { return paused; }
    boolean audible() { return audible; }
    double progress() { return duration>0 ? time/duration : 0; }
    double travel() { return travel; }
    double time() { return time; }
    boolean running() { return count>0 && time<duration; }
    void speed() { slow=!slow; }
    void pause() { if (running()) paused=!paused; }
    void audio() { audible=!audible; if (!audible) silence(); }
    private void silence() {
        if (sounds.isEmpty()) return;
        var manager=Minecraft.getInstance().getSoundManager();
        sounds.forEach(manager::stop);
        sounds.clear();
    }
    void reset() {
        silence(); count=heard=0; time=duration=travel=0; paused=false;
    }

    void fire(String ammo,int shots,double rpm) {
        reset();
        key=ammo;
        count=shots;
        interval=Mth.clamp(60/Math.max(1,rpm),.05,1);
        duration=(count-1)*interval+1.6;
        last=0;
    }

    void seek(double fraction) {
        if (count==0) return;
        time=Mth.clamp(fraction,0,1)*duration;
        heard=Math.min(count,1+(int)(time/interval));
        paused=true;
        silence();
    }

    private static double n(Map<String,Double> values,String key) { return values.getOrDefault(key,0d); }

    void pose(PoseStack pose, VehicleEntity v,String name,String ammo,Recoil.Profile gun,
              Map<String,Double> values,float partial) {
        if (count!=0 && !ammo.equals(key)) reset();
        double impulse=gun.impulse(values,ammo);
        double gap=Mth.clamp(60/Math.max(1,n(values,ammo+"rpm")*gun.rate()),.05,1);
        if (count>0 && interval!=gap) {
            interval=gap;
            duration=(count-1)*interval+1.6;
        }
        range.prepare(v,name,ammo,values,Math.max(1,count),gap,impulse);
        travel=0;
        sample=range.frame(time);
        if (sample==null && !range.failed()) { last=0; return; }
        if (!running()) {
            if (sample!=null) followGround(pose,v,sample);
            return;
        }
        long now=Util.getMillis();
        if (!paused && last!=0) time=Math.min(duration,time+Math.min(100,now-last)*(slow?.00025:.001));
        last=now;
        sample=range.frame(time);
        if (sample!=null) followGround(pose,v,sample);
        if (!running()) return;
        var manager=Minecraft.getInstance().getSoundManager();
        int fired=Math.min(count,1+(int)(time/interval));
        if (heard<fired && audible && !paused && n(values,ammo+"sound")>0 && gun.sound()!=null) {
            var sound=SimpleSoundInstance.forUI(gun.sound(),1f,.22f);
            sounds.add(sound);
            manager.play(sound);
        }
        heard=fired;
        axis=v.getShootVec(name,partial).normalize();
        if (!Double.isFinite(axis.lengthSqr()) || axis.lengthSqr()<.5) axis=v.getViewVector(partial);
        double mass=Math.max(100,values.getOrDefault("mass",(double)v.computed().getMass())*1000);
        var slide=Recoil.Slide.read(values,ammo);
        double shift=0, pitch=0, tremor=0;
        // Only use the analytic fallback for vehicles without a usable native assembly.
        for (int i=0;i<fired;i++) {
            double age=time-i*interval;
            if (sample==null) {
                shift+=impulse/mass*Recoil.response(age,1.35,.55);
                pitch+=impulse/mass*Recoil.response(age,1.85,.47)*.75;
            }
            double strength=n(values,ammo+"shakePower");
            double life=n(values,ammo+"shakeTime");
            if (n(values,ammo+"shake")>0 && life>0 && n(values,ammo+"shakeRadius")>0
                    && (gun.shakeTrigger() || n(values,ammo+"recoil")>0))
                tremor+=strength*.00022*Math.sin(92*age)*Math.exp(-45*age/life);
        }
        double age=time-(fired-1)*interval;
        if (gun.physicalSlide() && sample!=null) travel=sample.slide();
        else if (gun.physicalSlide()) {
            double movingMass=Math.max(10,mass*.03);
            double stiffness=n(values,Recoil.SLIDE+"StiffnessNPerM")*1000;
            double damping=n(values,Recoil.SLIDE+"DampingNsPerM")*1000;
            double hz=Math.sqrt(stiffness/movingMass)/(2*Math.PI);
            travel=Math.min(n(values,Recoil.SLIDE+"MaxStrokeM")/100,impulse/movingMass*
                    Recoil.response(age,hz,damping/(2*Math.sqrt(stiffness*movingMass))));
        } else travel=slide.travel(age);
        BarrelMotion.preview(v,gun.bone(),travel);
        if (sample==null) {
            var back=axis.scale(-Math.min(.55,shift));
            pose.translate(back.x,back.y,back.z);
            var pivot=axis.cross(new Vec3(0,1,0)).normalize();
            if (pivot.lengthSqr()>.5) pose.mulPose(new Quaternionf().rotationAxis((float)Math.min(.13,pitch),
                    (float)pivot.x,0,(float)pivot.z));
        }
        pose.mulPose(new Quaternionf().rotationXYZ((float)tremor,(float)(-.6*tremor),(float)(tremor*.45)));
    }

    private static void followGround(PoseStack pose,VehicleEntity v,RangePhysics.Frame frame) {
        var p=frame.origin();
        pose.translate(p.x,p.y,p.z);
        var correction=new Quaternionf().rotationYXZ((float)Math.toRadians(-v.getYRot()),
                (float)Math.toRadians(v.getXRot()),(float)Math.toRadians(v.getRoll())).invert();
        pose.mulPose(new Quaternionf(frame.attitude()).rotateY((float)Math.toRadians(-v.getYRot())).mul(correction));
        BarrelMotion.preview(v,"",0);
        BarrelMotion.suspension(frame.wheels());
    }

    /** Project actual animated muzzle anchors through the same preview transform as the vehicle. */
    void effects(GuiGraphics g,Matrix4f matrix,float scale,float factor,VehicleEntity v,String name,
                 Recoil.Profile gun,Map<String,Double> values,float partial) {
        if (!running()) return;
        var pose=g.pose();
        pose.pushPose();
        pose.translate(0,0,480);
        for (int i=0;i<count;i++) {
            double age=time-i*interval;
            if (age<0 || age>SMOKE) continue;
            String bone=gun.muzzles().isEmpty()?"":gun.muzzles().get(i%gun.muzzles().size());
            Vec3 muzzle=bone.isBlank()?null:v.getBonePosition(bone,partial);
            if (muzzle==null) muzzle=v.getShootPos(name,partial);
            Vec3 local=muzzle.subtract(v.position()).subtract(axis.scale(travel));
            Vector3f start=matrix.transformPosition(new Vector3f((float)local.x,(float)local.y,(float)local.z)).div(scale);
            Vector3f heading=matrix.transformDirection(new Vector3f((float)axis.x,(float)axis.y,(float)axis.z)).div(scale);
            if (!start.isFinite() || !heading.isFinite()) continue;
            double theta=Math.atan2(heading.y,heading.x);
            double size=Mth.clamp(factor*.82,9,48);
            if (n(values,key+"flash")>0) {
                double radius=Mth.clamp(size*n(values,key+"flashSize"),1,75);
                flash(g,start.x,start.y,theta,radius,age,key.hashCode()+i*17);
            }
            // A short, time-compressed path indicator remains visible for weapons with flash disabled.
            if (age<.16) {
                double spread=n(values,key+"spread");
                double angle=theta+Math.sin(i*15+1)*spread*.01745;
                double distance=(.25+age*12)*size;
                streak(g,start.x,start.y,angle,distance,Math.min(distance,size*.36),0xffffef9d);
            }
        }
        pose.popPose();
    }

    private static void flash(GuiGraphics g,double x,double y,double theta,double r,double age,int seed) {
        Random rng=new Random(seed);
        double dx=Math.cos(theta),dy=Math.sin(theta);
        double drift=Math.sqrt(age)*r;
        for (int j=0;j<9;j++) {
            double d=(.5+rng.nextDouble()*1.3)*drift;
            double width=(rng.nextDouble()-.5)*drift*1.6;
            double a=age/SMOKE;
            if (age>.025) dot(g,x+d*dx-width*dy,y+d*dy+width*dx-a*r*.97,
                    r*(.09+.32*a),alpha(0x857e76,.33*(1-a)));
        }
        if (age<SPARKS) {
            for (int j=0;j<14;j++) {
                double angle=theta+(rng.nextDouble()-.5)*2.65;
                double dist=(.18+rng.nextDouble()*.42+age*(4+rng.nextDouble()*6))*r;
                streak(g,x,y+age*age*r*4,angle,dist,.19*r,alpha(0xffb244,1-age/SPARKS));
            }
        }
        if (age>=RELEASE) return;
        double f=1-age/RELEASE;
        double s=r*Math.sqrt(f);
        for (int j=0;j<5;j++) dot(g,x+.45*s*dx,y+.45*s*dy,(.96-j*.14)*s,alpha(0xff9429,.09*f));
        for (int j=0;j<16;j++) {
            double along=j/15d;
            double w=s*(.07+Math.sin(along*Math.PI)*(.16+rng.nextDouble()*.19));
            double px=x+dx*along*s*1.62,py=y+dy*along*s*1.62;
            dot(g,px,py,w,alpha(0xff791a,.83*f));
            dot(g,px,py,w*.68,alpha(0xffcf47,f));
            dot(g,px,py,w*.32,alpha(0xfff8d2,f));
        }
    }
    private static void streak(GuiGraphics g,double x,double y,double angle,double d,double len,int color) {
        for (int j=0;j<=len;j++) dot(g,x+Math.cos(angle)*(d-j),y+Math.sin(angle)*(d-j),.8,color);
    }
    private static void dot(GuiGraphics g,double x,double y,double r,int color) {
        int i=(int)Math.round(x),j=(int)Math.round(y),s=Math.max(1,(int)Math.round(r));
        g.fill(i-s,j-s,i+s,j+s,color);
    }
    private static int alpha(int rgb,double opacity) {
        return ((int)(255*Mth.clamp(opacity,0,1))<<24)|rgb;
    }
}
