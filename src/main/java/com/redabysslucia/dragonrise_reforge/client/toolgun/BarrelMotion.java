package com.redabysslucia.dragonrise_reforge.client.toolgun;

import com.atsuishio.superbwarfare.api.event.ClientVehicleFireEvent;
import com.atsuishio.superbwarfare.client.model.entity.VehicleModelInstance;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.runtime.BoneState;
import com.google.common.collect.MapMaker;
import com.redabysslucia.dragonrise_reforge.toolgun.Recoil;
import com.redabysslucia.dragonrise_reforge.toolgun.Tuning;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import java.util.*;

/** Local presentation after SBW has recorded authoritative bone transforms. */
@Mod.EventBusSubscriber(modid="dragonrise_reforge", value=Dist.CLIENT)
public final class BarrelMotion {
    private BarrelMotion() {}
    private record Kick(double start,Recoil.Slide slide) {}
    private record Offset(BoneState bone,float x,float y,float z) {
        void restore() { bone.x=x; bone.y=y; bone.z=z; }
    }
    private static final Map<VehicleEntity, Map<String,Kick>> live=new MapMaker().weakKeys().makeMap();
    private static final List<Offset> restore=new ArrayList<>();
    private static Map<String,Float> suspension=Map.of();
    private static VehicleEntity preview;
    private static com.atsuishio.superbwarfare.physics.VehiclePhysicsRenderState driving;
    static void drive(VehicleEntity v,com.atsuishio.superbwarfare.physics.VehiclePhysicsRenderState state) {
        preview(v,"",0);
        driving=state;
    }
    public static com.atsuishio.superbwarfare.physics.VehiclePhysicsRenderState runningGear(VehicleEntity v) {
        return preview==v ? driving : null;
    }
    private static String previewBone;
    private static double previewTravel;

    static void preview(VehicleEntity vehicle,String bone,double travel) {
        preview=vehicle;
        previewBone=bone;
        previewTravel=travel;
    }
    static void suspension(Map<String,Float> offsets) { suspension=offsets; }
    static void endPreview() {
        restore.forEach(Offset::restore);
        restore.clear();
        suspension=Map.of();
        driving=null;
        preview=null;
        previewBone=null;
    }

    @SubscribeEvent public static void fire(ClientVehicleFireEvent event) {
        VehicleEntity v=event.getVehicle();
        if (Tuning.of(v)==null || v.computed().getPhysics().getStaticTurret().getRecoil()!=null) return;
        String name=event.getWeaponName();
        if (name==null) name=v.getGunName(v.getSeatIndex(event.getShooter()));
        if (name==null) return;
        var gun=v.getGunData(name);
        if (gun==null) return;
        var slide=Recoil.Slide.read(Tuning.values(v),"gun."+name+"/"+gun.selectedAmmoType.get()+".");
        if (slide.stroke()==0) return;
        String bone=Recoil.bone(v,gun,event.getIndex());
        if (!bone.isEmpty()) live.computeIfAbsent(v,k->new HashMap<>()).put(bone,new Kick(v.tickCount,slide));
    }

    public static void pose(VehicleEntity v, VehicleModelInstance model, float tick) {
        if (v==preview) {
            suspension.forEach((name,delta)->{
                var bone=model.getBone(name);
                if (bone==null || Math.abs(delta)<.00001) return;
                restore.add(new Offset(bone,bone.x,bone.y,bone.z));
                bone.y+=16*delta;
            });
            move(v,model,previewBone,previewTravel);
            return;
        }
        var kicks=live.get(v);
        if (kicks==null) return;
        kicks.entrySet().removeIf(e->{
            var kick=e.getValue();
            double age=(v.tickCount+tick-kick.start)/20;
            if (age>3 || age<0 || Tuning.of(v)==null) return true;
            move(v,model,e.getKey(),kick.slide.travel(age));
            return false;
        });
        if (kicks.isEmpty()) live.remove(v);
    }

    private static void move(VehicleEntity v,VehicleModelInstance model,String name,double travel) {
        if (travel<.00001 || name==null || name.isEmpty()) return;
        var b=model.getBone(name);
        if (b==null) return;
        // Normal poseModel starts with resetPose(). GUI passes also restore before returning to world rendering.
        if (v==preview) restore.add(new Offset(b,b.x,b.y,b.z));
        // Bedrock local +Z points toward the breech. Translation is authored in parent-space pixels.
        var delta=b.rotation.transform(new Vector3f(0,0,(float)(16*travel)));
        b.x=b.definition().bindX()+delta.x;
        b.y=b.definition().bindY()+delta.y;
        b.z=b.definition().bindZ()+delta.z;
    }

}
