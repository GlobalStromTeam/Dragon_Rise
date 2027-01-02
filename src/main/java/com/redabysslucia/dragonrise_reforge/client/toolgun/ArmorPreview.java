package com.redabysslucia.dragonrise_reforge.client.toolgun;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.tools.OBB;
import com.redabysslucia.dragonrise_reforge.toolgun.Parameters;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

/** Orthographic picking in the same world-relative coordinates as the renderer. No hurt() or packets. */
final class ArmorPreview {
    record Hit(OBB box,Vector3d local,String zone,int angle) {
        String part() {
            return switch (box.part) {
                case TURRET -> "炮塔"+(box.turretId==null?"":" "+box.turretId);
                case WHEEL_LEFT -> "左行走机构";
                case WHEEL_RIGHT -> "右行走机构";
                case MAIN_ENGINE -> "主引擎";
                case SUB_ENGINE -> "副引擎";
                default -> "车体";
            };
        }
        double health(VehicleEntity vehicle) {
            return switch(box.part) {
                case TURRET -> {
                    var turret=box.turretId==null?vehicle.getTurret(0):vehicle.turretRuntime(box.turretId);
                    yield turret==null?0:turret.getHealth();
                }
                case WHEEL_LEFT -> vehicle.getLeftWheelHealth();
                case WHEEL_RIGHT -> vehicle.getRightWheelHealth();
                case MAIN_ENGINE -> vehicle.getMainEngineHealth();
                case SUB_ENGINE -> vehicle.getSubEngineHealth();
                default -> 0;
            };
        }
    }

    private final Map<String,Double> parts=new HashMap<>();
    private Matrix4f projection;
    private float scale;
    private int left,top,right,bottom;
    private double startHp=Double.NaN;
    private long impact;
    private int shots;
    private String effect;
    Hit last,hover;
    double remaining,damage;
    boolean audible=true;

    void reset(double hp) {
        last=null;
        remaining=startHp=hp;
        shots=0;
        damage=0;
        parts.clear();
    }
    boolean contains(double x,double y) {
        return projection!=null && x>=left && x<right && y>=top && y<bottom;
    }
    private Hit pick(VehicleEntity v,double x,double y) {
        if (!contains(x,y)) return null;
        var inverse=new Matrix4f(projection).invert();
        Vector3f center=inverse.transformPosition((float)x*scale,(float)y*scale,projection.m32(),new Vector3f());
        Vector3f direction=inverse.transformDirection(0,0,-1,new Vector3f()).normalize();
        Vec3 origin=v.position();
        var middle=new Vector3d(origin.x+center.x,origin.y+center.y,origin.z+center.z);
        var dir=new Vector3d(direction.x,direction.y,direction.z);
        var from=new Vector3d(middle).fma(-512,dir);
        var to=new Vector3d(middle).fma(512,dir);
        OBB nearest=null;
        Vector3d point=null;
        double distance=Double.POSITIVE_INFINITY;
        var boxes=v.getOBBs();
        for (var box:boxes) {
            if (box.part==OBB.Part.INTERACTIVE || box.extents().lengthSquared()<1e-10) continue;
            var hit=box.clip(from,to).orElse(null);
            if (hit==null) continue;
            double d=hit.distanceSquared(from);
            if (d<distance) { distance=d;nearest=box;point=hit; }
        }
        if (boxes.isEmpty()) {
            var b=v.getBoundingBox();
            var c=b.getCenter();
            nearest=new OBB(new Vector3d(c.x,c.y,c.z),new Vector3d(b.getXsize(),b.getYsize(),b.getZsize()).mul(.5),
                    new org.joml.Quaterniond(),OBB.Part.BODY,null);
            point=nearest.clip(from,to).orElse(null);
        }
        if (point==null) return null;
        int face=nearest.getEmbeddingFace(new Vec3(point.x,point.y,point.z));
        double cos=Math.min(1,Math.abs(dir.dot(nearest.getAxes()[Math.abs(face)-1])));
        var toEye=new Vec3(-dir.x,-dir.y,-dir.z);
        double dot=toEye.dot(v.getViewVector(1));
        String side=toEye.y>.7?"roof":dot>.707?"front":dot<-.707?"rear":"side";
        Vector3d local=nearest.rotation().transformInverse(new Vector3d(point).sub(nearest.center));
        return new Hit(nearest,local,side,(int)Math.round(Math.toDegrees(Math.acos(cos))));
    }

    String attack(VehicleEntity v,Parameters params,Map<String,Double> draft,double x,double y,int amount,String kind) {
        var hit=pick(v,x,y);
        if (hit==null) return "未命中载具碰撞体";
        if (remaining<=0) return "模拟车已损毁，请重置演示";
        last=hit;
        effect=kind;
        impact=Util.getMillis();
        shots++;
        damage=params.simulate(draft,amount,hit.zone,kind);
        remaining=Math.max(0,remaining-damage);
        double hp=hit.health(v);
        if (kind.equals("projectile") && hp>0)
            parts.put(hit.part(),Math.max(0,parts.getOrDefault(hit.part(),hp)-damage));
        if (audible) {
            var sound=switch(kind) {
                case "blast" -> SoundEvents.GENERIC_EXPLODE;
                case "fire" -> SoundEvents.FIRECHARGE_USE;
                default -> SoundEvents.SHIELD_BLOCK;
            };
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound,1.2f,.23f));
        }
        return "预览第 "+shots+" 发 · "+hit.part()+" · 法线夹角 "+hit.angle+"°";
    }

    String componentInfo() {
        if (last==null) return "";
        var hp=parts.get(last.part());
        return hp==null?"":"   部件剩余 "+Math.round(hp)+" HP";
    }

    void draw(GuiGraphics g,VehicleEntity v,Matrix4f matrix,float uiScale,int x,int endX,int endY,int mx,int my,double hp) {
        if (hp!=startHp) reset(hp);
        scale=uiScale;projection=matrix;left=x;top=44;right=endX;bottom=endY;
        hover=pick(v,mx,my);
        var p=g.pose();
        p.pushPose();
        p.translate(0,0,520);
        if (last!=null) {
            var pos=last.box.rotation().transform(new Vector3d(last.local)).add(last.box.center);
            var pixel=matrix.transformPosition((float)(pos.x-v.getX()),(float)(pos.y-v.getY()),(float)(pos.z-v.getZ()),new Vector3f());
            int px=Math.round(pixel.x/scale),py=Math.round(pixel.y/scale);
            double age=(Util.getMillis()-impact)/1000d;
            var front=pick(v,px,py);
            if (front!=null && front.box.part==last.box.part && front.local.distance(last.local)<.35) {
                g.fill(px-3,py-3,px+4,py+4,0xff572318);
                g.fill(px-1,py-1,px+2,py+2,0xffffb13d);
                if (age<.54) {
                    int size=effect.equals("blast")?36:effect.equals("fire")?26:18;
                    var rng=new java.util.Random(shots);
                    for (int i=0;i<21;i++) {
                        double a=i*2.4,r=size*(.7+rng.nextDouble())*Math.sqrt(age*2);
                        int sx=px+(int)(Math.cos(a)*r),sy=py+(int)(Math.sin(a)*r+age*age*34);
                        int alpha=(int)(255*(1-age/.54));
                        g.fill(sx-1,sy-1,sx+2,sy+2,(alpha<<24)|(i%2==0?0xff942b:0xffea86));
                    }
                    if (age<.14) {
                        int radius=(int)(size*.52*(1-age/.14))+1;
                        g.fill(px-radius,py-radius,px+radius,py+radius,0xeaffda57);
                        g.fill(px-radius/2,py-radius/2,px+radius/2+1,py+radius/2+1,0xfffffaea);
                    }
                    g.drawString(Minecraft.getInstance().font,"-"+Math.round(damage*10)/10d+" HP",px-16,py-16-(int)(age*38),0xffffdb91,true);
                }
            }
        }
        if (hover!=null) {
            int color=0xffffd447;
            for (int d:new int[]{-1,1}) {
                g.fill(mx+3*d,my,mx+9*d,my+1,color);
                g.fill(mx,my+3*d,mx+1,my+9*d,color);
            }
        }
        p.popPose();
    }
}
