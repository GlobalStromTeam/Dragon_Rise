package com.redabysslucia.dragonrise_reforge.client.audio;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.toolgun.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraftforge.registries.ForgeRegistries;
import java.util.*;

public final class ToolAudio {
    private static final Map<VehicleEntity,Boolean> RUNNING=new IdentityHashMap<>();
    private static final Map<VehicleEntity,Integer> SLEW=new IdentityHashMap<>();
    private SimpleSoundInstance audition;

    static SoundEvent event(Map<String,Double> values,String layer,SoundEvent fallback) {
        int id=values.getOrDefault(Equipment.audio(layer)+"source",0d).intValue();
        if(id<=0 || id>=Equipment.SOUNDS.size()) return fallback;
        var key=new ResourceLocation("dragonrise_reforge",Equipment.SOUNDS.get(id));
        return ForgeRegistries.SOUND_EVENTS.containsKey(key)?ForgeRegistries.SOUND_EVENTS.getValue(key):fallback;
    }
    public static float attenuation(Map<String,Double> map,boolean inside) {
        return inside?1-map.getOrDefault("audio.inside",0d).floatValue()*.01f:1;
    }
    static float cabin(VehicleEntity v) {
        var player=Minecraft.getInstance().player;
        return attenuation(Tuning.values(v),player!=null && player.getVehicle()==v);
    }
    static float read(VehicleEntity v,String key,float fallback) {return (float)Tuning.read(v,"audio."+key,fallback);}
    static void clear() { RUNNING.clear(); SLEW.clear(); }
    static void tick(Minecraft mc,Set<Integer> budget) {
        RUNNING.keySet().removeIf(v->v.isRemoved() || v.level()!=mc.level || !budget.contains(v.getId()));
        SLEW.keySet().removeIf(v->v.isRemoved() || v.level()!=mc.level || v.distanceToSqr(mc.player)>48*48);
        for(var id:budget) if(mc.level.getEntity(id) instanceof VehicleEntity v) {
            boolean now=VehicleAudioManager.shouldBeHeard(v);
            Boolean old=RUNNING.put(v,now);
            if(old!=null && old!=now) cue(v,now?"start":"stop");
        }
        if(mc.player==null) return;
        for(var e:mc.level.entitiesForRendering()) if(e instanceof VehicleEntity v && !v.isWreck()
                && Tuning.read(v,"audio.turret.source",0)>0 && v.distanceToSqr(mc.player)<48*48
                && v.tickCount>=SLEW.getOrDefault(v,0)) {
            for(int i=0;i<v.getTurrets().size();i++){
                if (Math.abs(Mth.wrapDegrees(v.getTurretYaw(i)-v.getTurretYawO(i)))>.08
                        || Math.abs(v.getTurretPitch(i)-v.getTurretPitchO(i))>.08){
                    cue(v,"turret");
                    SLEW.put(v,v.tickCount+15);
                    break;
                }
            }
        }
    }
    private static void cue(VehicleEntity v,String layer) {
        SoundEvent event=event(Tuning.values(v),layer,null);
        float volume=read(v,layer+".gain",.55f)*cabin(v);
        if(event!=null && volume>0) Minecraft.getInstance().getSoundManager().play(
                new VehicleOneShotSound(v,event,volume,read(v,layer+".pitch",1)));
    }

    public void stop() {
        if(audition!=null) Minecraft.getInstance().getSoundManager().stop(audition);
        audition=null;
    }
    public String preview(VehicleEntity v, String layer, Map<String,Double> draft,boolean inside) {
        stop();
        var fallback=switch(layer) {
            case "idle" -> EngineLoopSound.original(v);
            case "high" -> event(draft,"idle",EngineLoopSound.original(v));
            case "track" -> MovementLoopSound.original(v);
            case "shift" -> ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation("dragonrise_reforge","gearbox_shift"));
            default -> null;
        };
        var sample=event(draft,layer,fallback);
        if(sample==null) return "此层已关闭，请选择音源";
        String prefix=Equipment.audio(layer);
        float volume=draft.get(prefix+"gain").floatValue()*attenuation(draft,inside);
        if(volume<=0) return "当前音量为零";
        var manager=Minecraft.getInstance().getSoundManager();
        var resolved=manager.getSoundEvent(sample.getLocation());
        if(resolved==null || resolved.getWeight()==0) return "客户端缺少音源";
        audition=SimpleSoundInstance.forUI(sample,draft.get(prefix+"pitch").floatValue(),volume);
        manager.play(audition);
        return (inside?"车内":"车外")+"试听 · "+sample.getLocation().getPath();
    }
}
