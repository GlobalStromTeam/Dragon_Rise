package com.redabysslucia.dragonrise_reforge.toolgun;

import com.atsuishio.superbwarfare.data.gun.*;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.world.phys.Vec3;
import java.util.*;
import static com.atsuishio.superbwarfare.data.gun.GunProp.*;

/** Final PMC values keyed by weapon and ammo. Never edit the template or a passenger's own weapon. */
public final class Weapons {
    public interface Holder { void dr$weapon(Weapons overlay); }
    private final Map<Integer,Map<GunProp<?,?>,Object>> ammo = new HashMap<>();
    private static final Map<String,GunProp<?,?>> PROPS = Map.ofEntries(
            Map.entry("recoil",RECOIL_FACTOR),Map.entry("velocity",VELOCITY),Map.entry("spread",SPREAD),
            Map.entry("penetration",EXPLOSION_PENETRATION_RATIO),Map.entry("flash",HAS_MUZZLE_FLASH),
            Map.entry("flashSize",MUZZLE_FLASH_SIZE),Map.entry("soundRadius",SOUND_RADIUS),
            Map.entry("damage",DAMAGE),Map.entry("blast",EXPLOSION_DAMAGE),Map.entry("radius",EXPLOSION_RADIUS),
            Map.entry("rpm",RPM),Map.entry("mag",MAGAZINE),Map.entry("reload",NORMAL_RELOAD_TIME),
            Map.entry("empty",EMPTY_RELOAD_TIME),Map.entry("heat",HEAT_PER_SHOOT),Map.entry("cool",NATURAL_COOLDOWN),
            Map.entry("delay",HEAT_COOLDOWN_DELAY),Map.entry("sound",SOUND_INFO));

    private final Map<Integer,Map<String,Double>> shake=new HashMap<>();

    public Object get(int slot,GunProp<?,?> prop,Object original) {
        if (prop==SHOOT_SHAKE && original instanceof Vec3 base) {
            var settings=shake.get(slot);
            if (settings==null) return null;
            if (settings.getOrDefault("shake",1d)==0) return Vec3.ZERO;
            return new Vec3(settings.getOrDefault("shakeRadius",base.x),
                    settings.getOrDefault("shakeTime",base.y),settings.getOrDefault("shakePower",base.z));
        }
        var row=ammo.get(slot);
        return row==null ? null : row.get(prop);
    }

    public static void clear(VehicleEntity v) {
        v.getGunDataMap().values().forEach(g -> ((Holder)(Object)g).dr$weapon(null));
    }

    public static void bind(Map<String,GunData> guns, Map<String,Double> values) {
        guns.forEach((name,g) -> {
            Weapons overlay=new Weapons();
            String prefix="gun."+name+"/";
            values.forEach((key,n) -> {
                if (!key.startsWith(prefix)) return;
                int dot=key.lastIndexOf('.');
                if (dot<=prefix.length()) return;
                String field=key.substring(dot+1);
                var prop=PROPS.get(field);
                if (prop==null && !field.startsWith("shake")) return;
                int index;
                try { index=Integer.parseInt(key.substring(prefix.length(),dot)); }
                catch (NumberFormatException ignored) { return; }
                if (field.startsWith("shake")) {
                    overlay.shake.computeIfAbsent(index,k -> new HashMap<>()).put(field,n);
                    return;
                }
                Object value=switch (field) {
                    case "rpm","mag","delay" -> n.intValue();
                    case "reload","empty" -> (int)Math.round(n*20);
                    case "recoil","flashSize" -> n.floatValue();
                    case "flash" -> n==1;
                    case "velocity" -> n/20;
                    case "sound" -> n==0 ? new SoundInfo() : null;
                    default -> n;
                };
                if (value!=null) overlay.ammo.computeIfAbsent(index,k -> new IdentityHashMap<>()).put(prop,value);
            });
            ((Holder)(Object)g).dr$weapon(overlay.ammo.isEmpty() && overlay.shake.isEmpty()?null:overlay);
        });
    }
}
