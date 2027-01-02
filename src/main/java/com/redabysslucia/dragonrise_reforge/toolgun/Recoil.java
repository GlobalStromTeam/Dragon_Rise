package com.redabysslucia.dragonrise_reforge.toolgun;

import com.atsuishio.superbwarfare.data.gun.GunData;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.physics.WeaponBallisticsInput;
import com.atsuishio.superbwarfare.physics.WeaponRecoilFormula;
import net.minecraft.sounds.SoundEvent;

import java.util.*;
import static com.atsuishio.superbwarfare.data.gun.GunProp.*;

/** Snapshot only. Never change the actual gun's ammo selector to inspect another round. */
public final class Recoil {
    private Recoil() {}
    public static final String VEHICLE = "p.RecoilFactor";
    public static final String SLIDE = "p.slide.";

    public record Profile(List<String> muzzles, String bone, SoundEvent sound, double velocity,
                          int count, double rate, boolean physicalSlide, boolean shakeTrigger) {
        public double impulse(Map<String,Double> values, String prefix) {
            var input = new WeaponBallisticsInput(values.get(prefix+"damage"),values.get(prefix+"blast"),
                    values.get(prefix+"radius"),values.getOrDefault(prefix+"velocity",velocity*20)/20,
                    count,values.get(prefix+"recoil"),0);
            return WeaponRecoilFormula.computeShotImpulseNs(input,values.getOrDefault(VEHICLE,1d));
        }
    }

    public static double factor(GunData data) {
        float n=data.get(RECOIL_FACTOR);
        return n>=0 ? n : Math.max(0f,data.get(RECOIL_FORCE));
    }

    /** Only slide the pitch group belonging to this muzzle. Dedicated recoil bones take priority. */
    public static String bone(VehicleEntity v, GunData gun, int index) {
        var shot=gun.get(SHOOT_POS);
        if (shot.getPositions().isEmpty()) return "";
        String name=shot.getPositions().get(Math.floorMod(index,shot.getPositions().size()));
        if (name.isBlank()) return "";
        var physics=v.computed().getPhysics();
        var slide=physics.getStaticTurret().getRecoil();
        if (slide!=null) return slide.getRecoilBone();
        var candidates=new ArrayList<String>();
        for (var turret:v.computed().getTurrets())
            if (!turret.getPitchBone().isBlank()) candidates.add(turret.getPitchBone());
        var tracked=physics.getTracked();
        if (tracked!=null && tracked.getBarrelRecoil()!=null)
            candidates.add(tracked.getBarrelRecoil().getRecoilBone());
        if (candidates.isEmpty()) return "";
        String ancestor=v.getBoneRuntime().closestBoneAncestor(name,candidates);
        return ancestor==null?"":ancestor;
    }

    public static Profile profile(VehicleEntity v,GunData gun) {
        var info=gun.get(SOUND_INFO);
        SoundEvent sound=info==null?null:(info.fire3P!=null?info.fire3P:info.getFire1P());
        return new Profile(List.copyOf(gun.get(SHOOT_POS).getPositions()),bone(v,gun,0),sound,
                gun.get(VELOCITY),gun.get(PROJECTILE_AMOUNT),gun.get(RPM_MULTIPLIER),
                v.computed().getPhysics().getStaticTurret().getRecoil()!=null,gun.get(RECOIL_FORCE)>0);
    }

    /** Damped spring displacement for a unit initial velocity, in seconds. */
    public static double response(double time,double hz,double damping) {
        if (time<=0) return 0;
        double omega=2*Math.PI*hz;
        double d=omega*Math.sqrt(Math.abs(1-damping*damping));
        if (d<1e-5) return time*Math.exp(-omega*time);
        if (damping>1) return (Math.exp((-omega*damping+d)*time)-Math.exp((-omega*damping-d)*time))/(2*d);
        return Math.max(0,Math.exp(-omega*damping*time)*Math.sin(d*time)/d);
    }

    /** Optional cosmetic travel. Does not change the physical impulse or the authoritative muzzle position. */
    public record Slide(double stroke,double frequency,double damping) {
        public static Slide read(Map<String,Double> values,String key) {
            return new Slide(values.getOrDefault(key+"stroke",0d)/100,
                    values.getOrDefault(key+"frequency",2.4),values.getOrDefault(key+"damping",.85));
        }
        public double peakTime() {
            double peak= Math.abs(damping-1)<1e-6 ? 1 : damping<1
                    ? Math.acos(damping)/Math.sqrt(1-damping*damping)
                    : Math.log(damping+Math.sqrt(damping*damping-1))/Math.sqrt(damping*damping-1);
            return peak/(2*Math.PI*frequency);
        }
        public double travel(double seconds) {
            if (seconds<=0 || stroke<=0) return 0;
            return stroke*response(seconds,frequency,damping)/response(peakTime(),frequency,damping);
        }
    }
}
