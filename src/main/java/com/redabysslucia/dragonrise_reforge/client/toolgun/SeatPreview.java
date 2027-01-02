package com.redabysslucia.dragonrise_reforge.client.toolgun;

import com.atsuishio.superbwarfare.client.camera.VehicleBoneCamera;
import com.atsuishio.superbwarfare.config.server.VehicleConfig;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.toolgun.Tuning;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.Map;

/** A client-only camera. The player, passenger map and real camera entity are never moved. */
@Mod.EventBusSubscriber(modid="dragonrise_reforge",value=Dist.CLIENT)
public final class SeatPreview {
    public record View(Vec3 eye,float yaw,float pitch) {}
    boolean active,hideHull;
    int mode;
    float yaw,pitch;
    String source="";
    void enter(int view) {
        active=true;
        mode=view;
        reset();
    }
    void reset() { yaw=0; pitch=0; }
    void drag(double dx,double dy) {
        yaw=Mth.wrapDegrees(yaw+(float)dx*.48f);
        pitch=Mth.clamp(pitch+(float)dy*.48f,-89,89);
    }
    private static Vec3 difference(VehicleEntity v,Map<String,Double> draft,String key,float tick) {
        var local=new Vector3d();
        for (int i=0;i<3;i++) {
            String axis=key+"XYZ".charAt(i);
            local.setComponent(i,draft.getOrDefault(axis,0d)-Tuning.read(v,axis,0));
        }
        v.getVehicleTransform(tick).transformDirection(local);
        return new Vec3(local.x,local.y,local.z);
    }
    View view(VehicleEntity vehicle,int seat,float tick,Map<String,Double> draft) {
        var mc=Minecraft.getInstance();
        if (!active || mc.player==null || vehicle.isRemoved() || vehicle.level()!=mc.level || vehicle.getSeat(seat)==null) return null;
        String key="s"+seat+".";
        var camera=vehicle.getSeat(seat).getCameraPos();
        boolean zoom=mode==1, third=mode==2;
        var rigid=third?VehicleBoneCamera.resolveThirdPerson(vehicle,seat,tick)
                :VehicleBoneCamera.resolve(vehicle,seat,tick,zoom);
        Vec3 eye,forward;
        if (rigid!=null) {
            eye=rigid.getPosition().add(difference(vehicle,draft,key+(third?"chase":"view"),tick));
            Vector3f axis=rigid.getOrientation().transformPositiveZ(new Vector3f());
            forward=new Vec3(axis.x,axis.y,axis.z);
            source=third?"第三人称骨骼":zoom?"瞄准骨骼":"第一人称骨骼";
        } else {
            var transform=vehicle.getSeatTransform(seat,tick);
            var pos=transform.getTranslation(new Vector3d());
            var look=transform.transformDirection(new Vector3d(0,0,1)).normalize();
            forward=new Vec3(look.x,look.y,look.z);
            eye=new Vec3(pos.x,pos.y,pos.z).add(difference(vehicle,draft,key+"seat",tick))
                    .add(0,VehicleConfig.getPassengerYOffset(EntityType.PLAYER)+mc.player.getEyeHeight(),0);
            source="乘客眼位";
            if (camera!=null && !third) {
                String direction=zoom && !camera.getZoomDirection().isBlank()?camera.getZoomDirection():camera.getDirection();
                if (!direction.isBlank() && !direction.equalsIgnoreCase("Bone")) {
                    Vec3 resolved=vehicle.resolveShootDirection(direction,tick,seat);
                    if (resolved!=null && resolved.lengthSqr()>.001) forward=resolved.normalize();
                }
            }
            if (third) {
                var base=Tuning.original(vehicle).seats().get(seat).getThirdPersonCameraPos();
                var offset=new Vector3d(base.x+draft.getOrDefault(key+"chaseX",0d),
                        base.y+draft.getOrDefault(key+"chaseY",0d),-base.z-draft.getOrDefault(key+"chaseZ",0d));
                transform.transformDirection(offset);
                eye=eye.add(offset.x,offset.y,offset.z);
                source="第三人称偏移";
            }
        }
        if (!Double.isFinite(eye.lengthSqr()) || !Double.isFinite(forward.lengthSqr())) return null;
        return new View(eye,(float)Math.toDegrees(Math.atan2(-forward.x,forward.z))+yaw,
                Mth.clamp((float)Math.toDegrees(-Math.asin(Mth.clamp(forward.y,-1,1)))+pitch,-90,90));
    }
    private static boolean activeScreen() {
        return Minecraft.getInstance().screen instanceof ToolScreen editor && editor.insideSeat();
    }
    @SubscribeEvent public static void hand(RenderHandEvent event) { if (activeScreen()) event.setCanceled(true); }
    @SubscribeEvent public static void overlay(RenderGuiOverlayEvent.Pre event) { if (activeScreen()) event.setCanceled(true); }
}
