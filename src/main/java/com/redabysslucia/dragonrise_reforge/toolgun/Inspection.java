package com.redabysslucia.dragonrise_reforge.toolgun;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.google.gson.*;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.entity.EntityType;
import java.io.IOException;
import java.util.*;

final class Inspection {
    static CompoundTag describe(VehicleEntity v,int selected) {
        var info=new CompoundTag();
        var level=(ServerLevel)v.level();
        var f=ToolStore.get(level).fleet(v);
        var id=v.getUUID();
        info.put("Type",ToolStore.tag(f.common));
        if(f.singles.containsKey(id)) info.put("Single",ToolStore.tag(f.singles.get(id)));
        info.putLong("Revision",f.revision);
        info.putInt("Cursor",f.cursor);
        var list=new ListTag();
        for(var edit:f.history) list.add(edit.description());
        info.put("History",list);
        int index=selected<0?f.history.size()-1:selected;
        if(index>=0 && index<f.history.size()){
            var edit=f.history.get(index);
            info.putInt("Index",index);
            info.put("From",ToolStore.tag(edit.effective(false)));
            info.put("To",ToolStore.tag(edit.effective(true)));
        }
        var key=EntityType.getKey(v.getType());
        var path=new ResourceLocation(key.getNamespace(),"sbw/vehicles/"+key.getPath()+".json");
        var resources=level.getServer().getResourceManager().getResourceStack(path);
        if(!resources.isEmpty()){
            info.putString("Pack",resources.get(resources.size()-1).sourcePackId());
            info.putInt("Count",resources.size());
            var mod=net.minecraftforge.fml.ModList.get().getModFileById(key.getNamespace());
            if(mod!=null) {
                var original=mod.getFile().findResource("data",key.getNamespace(),path.getPath());
                if(java.nio.file.Files.isRegularFile(original)){
                    try(var reader=java.nio.file.Files.newBufferedReader(original)){
                        info.put("Raw",numbers(reader));
                    }catch(IOException | RuntimeException ignored){ /* No verified original. */ }
                }
            }
            info.put("Loaded",numbers(resources.get(resources.size()-1)));
        }
        info.putBoolean("Override",v.getOverride()!=null && !v.getOverride().isEmpty());
        return info;
    }

    // Only map direct numeric entries whose schema and units are known. Templates and derived fields remain unknown.
    private static CompoundTag numbers(Resource resource) {
        try(var reader=resource.openAsReader()){return numbers(reader);}
        catch(IOException | RuntimeException ignored){return new CompoundTag();}
    }
    private static CompoundTag numbers(java.io.Reader reader) {
        var result=new CompoundTag();
        var root=JsonParser.parseReader(reader).getAsJsonObject();
        number(result,root,"Mass","mass",1);
        number(result,root,"MaxHealth","maxHp",1);
        if(root.has("EngineInfo") && root.get("EngineInfo").isJsonObject()){
            var engine=root.getAsJsonObject("EngineInfo");
            for(String k:List.of("MaxForwardSpeed","MaxReverseSpeed","MaxWaterSpeed","PivotSpeed",
                    "Acceleration","AccelerationMps2","BrakePower","SteeringResponse","WaterAcceleration","Traction","SteeringSpeed",
                    "SpeedRate","RollSpeed","PitchSpeed","YawSpeed"))
                number(result,engine,k,"e."+k,k.endsWith("Speed") && !k.equals("SteeringSpeed") && !k.equals("PitchSpeed")
                        && !k.equals("RollSpeed") && !k.equals("YawSpeed")?3.6:1);
        }
        var audio=audioBlock(root.get("EngineInfo"));
        if(audio==null) audio=audioBlock(root);
        if(audio!=null) {
            first(result,audio,"idle","idle_rpm","IdleRpm","idleRpm");
            first(result,audio,"red","max_rpm","MaxRpm","maxRpm");
            first(result,audio,"floor","steer_speed_floor","SteerSpeedFloor","steerSpeedFloor");
            first(result,audio,"audio.idle.pitch","pitch_idle","PitchIdle","pitchIdle");
            first(result,audio,"audio.high.pitch","pitch_max","PitchMax","pitchMax");
        }
        if(root.has("Physics") && root.get("Physics").isJsonObject()) {
            var physics=root.getAsJsonObject("Physics");
            if(physics.has("Air") && physics.get("Air").isJsonObject())
                number(result,physics.getAsJsonObject("Air"),"MaxSpeedMps","p.Air.MaxSpeedMps",3.6);
            if(physics.has("CenterOfMassOffset") && physics.get("CenterOfMassOffset").isJsonArray()) {
                var offset=physics.getAsJsonArray("CenterOfMassOffset");
                if(offset.size()==3) for(int axis=0;axis<3;axis++) {
                    var n=offset.get(axis);
                    if(n.isJsonPrimitive() && n.getAsJsonPrimitive().isNumber() && Double.isFinite(n.getAsDouble()))
                        result.putDouble("p.c"+"xyz".charAt(axis),n.getAsDouble());
                }
            }
            for(String k:List.of("WheelSteeringAngle","TrackFriction","WheelTyreFriction","WheelSuspensionFrequency",
                    "WheelSuspensionDampingRatio","SuspensionTravelUp","SuspensionTravelDown","RecoilFactor"))
                number(result,physics,k,"p."+k,1);
        }
        return result;
    }
    private static JsonObject audioBlock(JsonElement e) {
        if(e==null || !e.isJsonObject()) return null;
        for(String key:List.of("EngineAudio","engine_audio")){
            var child=e.getAsJsonObject().get(key);
            if(child!=null && child.isJsonObject()) return child.getAsJsonObject();
        }
        return null;
    }
    private static void first(CompoundTag out,JsonObject audio,String target,String... keys) {
        for(String key:keys) if(audio.has(key)){number(out,audio,key,target,1);return;}
    }
    private static void number(CompoundTag out,JsonObject obj,String k,String target,double scale){
        var e=obj.get(k);
        if(e!=null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber() && Double.isFinite(e.getAsDouble()))
            out.putDouble(target,e.getAsDouble()*scale);
    }
}
