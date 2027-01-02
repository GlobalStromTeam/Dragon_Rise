package com.redabysslucia.dragonrise_reforge.toolgun;

import com.atsuishio.superbwarfare.data.vehicle.DefaultVehicleData;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.physics.VehiclePhysics;
import com.google.gson.*;
import com.redabysslucia.dragonrise_reforge.powertrain.*;
import kotlinx.serialization.json.Json;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/** The overlay belongs to an entity instance, never to the shared SBW registry. */
public final class Tuning {
    public interface Holder {
        Tuning dr$getTuning();
        void dr$setTuning(Tuning tuning);
        Float dr$takeHealth();
    }

    public final Map<String, Double> values;
    private DefaultVehicleData source, result;
    private PowertrainSpec base, spec;
    private final boolean physical, guns, changesData;

    public Tuning(Map<String, Double> values) {
        this.values = Map.copyOf(values);
        physical = values.keySet().stream().anyMatch(k -> k.startsWith("e.") || k.startsWith("p.") || k.equals("mass"));
        guns = values.keySet().stream().anyMatch(k -> k.startsWith("gun."));
        changesData = physical || values.containsKey("maxHp") || values.keySet().stream()
                .anyMatch(k -> k.startsWith("armor.") || k.contains(".control.") || k.contains(".chase"));
    }

    public static Tuning of(VehicleEntity v) { return ((Holder)v).dr$getTuning(); }
    public static Map<String, Double> values(VehicleEntity v) {
        var t = of(v);
        return t == null ? Map.of() : t.values;
    }
    public static double read(VehicleEntity v, String key, double fallback) {
        return values(v).getOrDefault(key, fallback);
    }
    public boolean hasWeapons() { return guns; }
    public static void install(VehicleEntity v, Map<String, Double> map) {
        Tuning old = of(v);
        if (values(v).equals(map)) return;
        Tuning next = map.isEmpty() ? null : new Tuning(map);
        // Build first. Malformed data must never reach a physics step or poison the shared cache.
        if (next != null) next.apply(original(v));
        if (old != null && old.guns) Weapons.clear(v);
        ((Holder)v).dr$setTuning(next);
        VehicleGearTable.invalidate(v);
        if (next != null && next.guns) v.getGunDataMap();
        if (!v.level().isClientSide && (old != null && old.physical || next != null && next.physical)
                && !physicalValues(old).equals(physicalValues(next))) {
            GroundDrive.unbind(v);
            if (VehiclePhysics.INSTANCE.isManaged(v)) VehiclePhysics.INSTANCE.releaseEntity(v);
            // VehicleEntity.tick calls begin() on the next tick using the new OBB and EngineInfo.
        }
    }

    private static Map<String,Double> physicalValues(Tuning t) {
        if (t==null || !t.physical) return Map.of();
        Map<String,Double> result=new HashMap<>();
        // VehiclePhysics.fireRecoil reads this multiplier per shot. Do not detach moving bodies for it.
        t.values.forEach((k,n)->{
            if (!k.equals(Recoil.VEHICLE) && (k.startsWith("e.") || k.startsWith("p.") || k.equals("mass")))
                result.put(k,n);
        });
        return result;
    }

    public static DefaultVehicleData original(VehicleEntity v) {
        var data = v.computed();
        Tuning t = of(v);
        return t != null && data == t.result ? t.source : data;
    }

    private static JsonObject section(JsonObject obj, String key) {
        if (!obj.has(key)) obj.add(key, new JsonObject());
        return obj.getAsJsonObject(key);
    }

    public DefaultVehicleData apply(DefaultVehicleData raw) {
        if (source == raw) return result;
        if (!changesData) return raw;
        JsonObject obj = JsonParser.parseString(raw.toJson().toString()).getAsJsonObject();
        if (values.containsKey("maxHp")) obj.addProperty("MaxHealth", values.get("maxHp"));
        if (physical) {
            values.forEach((key, n) -> {
                if (key.startsWith("e.")) section(obj,"EngineInfo").addProperty(key.substring(2),
                        switch (key) {
                            case Parameters.FORWARD, Parameters.REVERSE, "e.PivotSpeed", "e.MaxWaterSpeed" -> n / 3.6;
                            default -> n;
                        });
                if (key.startsWith("p.")) {
                    var settings=section(obj,"Physics");
                    if (key.startsWith(Recoil.SLIDE)) {
                        String field=key.substring(Recoil.SLIDE.length());
                        section(section(settings,"StaticTurret"),"Recoil").addProperty(field,
                                field.equals("MaxStrokeM")?n/100:n*1000);
                    } else if (key.equals("p.Air.MaxSpeedMps")) section(settings,"Air").addProperty("MaxSpeedMps",n/3.6);
                    else if (key.indexOf('.',2)>0) {
                        int end=key.indexOf('.',2);
                        section(section(section(settings,"Tracked"),key.substring(2,end)),"Suspension").addProperty(key.substring(end+1),n);
                    } else settings.addProperty(key.substring(2),n);
                }
            });
            if (values.containsKey("mass") && raw.getMass() > 0) {
                double ratio = values.get("mass") / raw.getMass();
                for (var node : obj.getAsJsonArray("OBB")) {
                    var part = node.getAsJsonObject();
                    if (part.has("Mass")) part.addProperty("Mass", part.get("Mass").getAsDouble() * ratio);
                }
            }
            var c = raw.getPhysics().getCenterOfMassOffset();
            if (values.containsKey("p.cx") || values.containsKey("p.cy") || values.containsKey("p.cz")) {
                JsonArray xyz = new JsonArray();
                xyz.add(values.getOrDefault("p.cx",c.x));
                xyz.add(values.getOrDefault("p.cy",c.y));
                xyz.add(values.getOrDefault("p.cz",c.z));
                var physics = section(obj,"Physics");
                for (String key : List.of("cx","cy","cz")) physics.remove(key);
                physics.add("CenterOfMassOffset",xyz);
            }
        }
        var copy = raw.fromJson((kotlinx.serialization.json.JsonObject) Json.Default.parseToJsonElement(obj.toString()));
        copy.setId(raw.getId());
        copy.isDefaultData=raw.isDefaultData;
        for (int i=0;i<copy.damageModifiers.list.size();i++) {
            var rule=copy.damageModifiers.list.get(i).value;
            var before=raw.damageModifiers.list.get(i).value;
            rule.setModifyFunction(before.getModifyFunction());
            var n=values.get(Parameters.ruleKey(i,before));
            if (n!=null) rule.setValue(n.floatValue());
        }
        for (int i = 0; i < copy.seats().size(); i++) {
            var seat = copy.seats().get(i);
            var cam = seat.getCameraPos();
            if (cam==null || cam.getThirdPersonPosition().isBlank()) {
                String k="s"+i+".chase";
                seat.setThirdPersonCameraPos(seat.getThirdPersonCameraPos().add(num(k+"X",0),num(k+"Y",0),num(k+"Z",0)));
            }
            var weapons = seat.weapons();
            for (String name : new TreeSet<>(copy.weaponKeys())) {
                Double control = values.get("s"+i+".control."+name);
                if (control == null) continue;
                if (control == 0) weapons.remove(name);
                else if (!weapons.contains(name)) weapons.add(name);
            }
        }
        copy.limit();
        result = copy;
        source = raw;
        return copy;
    }

    public PowertrainSpec powertrain(PowertrainSpec b) {
        if (base != b) {
            spec = new PowertrainSpec(num("idle", b.idleRpm()), num("red", b.maxRpm()),
                    (int)num("F", b.forwardGears()), (int)num("R", b.reverseGears()), num("audio.idle.pitch",b.pitchIdle()), num("audio.high.pitch",b.pitchMax()),
                    b.throttleRpmBoost(), b.shiftDownRpm(), b.shiftDownRpmStep(), num("droop",b.steerDroop()),
                    num("floor",b.steerSpeedFloor()), b.sound());
            base = b;
        }
        return spec;
    }
    private float num(String key, float fallback) { return values.getOrDefault(key,(double)fallback).floatValue(); }

    public VehicleGearTable.Entry[] gears(boolean reverse, VehicleGearTable.Entry[] originals, int count, double top) {
        String dir = reverse ? "R" : "F";
        var table = new VehicleGearTable.Entry[Math.max(1,count)];
        for (int i=0; i<table.length; i++) {
            String key = dir+(i+1);
            var entry = originals[Math.min(i,originals.length-1)];
            float speed = count == originals.length ? entry.topSpeed() : (float)(top*(i+1)/table.length);
            table[i] = new VehicleGearTable.Entry(num(key+".speed",speed), num(key+".rpm",entry.shiftRpm()),
                    num(key+".torque",entry.torque()), num(key+".rate",entry.rpmRate()));
        }
        return table;
    }

    public Vec3 offset(VehicleEntity v, int seat, String kind, float partial) {
        String k = "s"+seat+"."+kind;
        var vec = v.getVehicleTransform(partial).transformDirection(new org.joml.Vector3d(
                num(k+"X",0), num(k+"Y",0), num(k+"Z",0)));
        return new Vec3(vec.x,vec.y,vec.z);
    }

    public static double damage(Map<String,Double> m, double incoming, String zone, String kind) {
        return Math.max(0,incoming - m.getOrDefault("fixed",0d)) * (1-m.getOrDefault("resist",0d)/100)
                * (1-m.getOrDefault(zone,0d)/100) * (1-m.getOrDefault(kind,0d)/100);
    }
    public static float armor(VehicleEntity v, DamageSource source, float amount) {
        if (of(v)==null || amount<=0 || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return amount;
        Vec3 pos = source.getSourcePosition();
        String zone = "";
        if (pos != null) {
            Vec3 ray = pos.subtract(v.getBoundingBox().getCenter()).normalize();
            double dot = ray.dot(v.getViewVector(1));
            zone = ray.y > .7 ? "roof" : dot > .707 ? "front" : dot < -.707 ? "rear" : "side";
        }
        String kind = source.is(DamageTypeTags.IS_EXPLOSION) ? "blast" :
                source.is(DamageTypeTags.IS_PROJECTILE) || source.getDirectEntity() instanceof net.minecraft.world.entity.projectile.Projectile
                ? "projectile" : source.is(DamageTypeTags.IS_FIRE) ? "fire" : "";
        return (float)damage(values(v),amount,zone,kind);
    }
}
