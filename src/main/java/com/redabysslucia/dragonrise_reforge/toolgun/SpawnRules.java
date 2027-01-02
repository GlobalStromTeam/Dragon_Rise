package com.redabysslucia.dragonrise_reforge.toolgun;

import com.redabysslucia.dragonrise_reforge.entities.ArmedNpc;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraftforge.registries.ForgeRegistries;
import java.util.*;

/** The wire format contains only scalar edits. The entity itself supplies every container, its types and its limits. */
public final class SpawnRules {
    private SpawnRules() {}
    public static final int MAX_EDITS=48, MAX_TEXT=96;
    public static final List<String> FLAGS=List.of("dr_hold","dr_passive","dr_aggressive","dr_no_retreat","dr_no_reinforcement","dr_no_drop");
    public static final List<String> TERRORIST=List.of("DrSpreadMultiplier","DrDamageMultiplier","DrAvoidAircraft");
    public static final List<String> COMMON=List.of("CustomName","Health","NoAI","PersistenceRequired","Silent","Glowing",
            "Invulnerable","NoGravity","CustomNameVisible","CanPickUpLoot","Age","IsBaby","LeftHanded","IsChickenJockey","IsSitting","LeftWheelHealth","RightWheelHealth","MainEngineHealth","SubEngineHealth","Locked");
    public record Rule(int type,double min,double max,boolean toggle) {
        public Tag parse(String s) {
            if (s.length()>MAX_TEXT || s.codePoints().anyMatch(Character::isISOControl)) throw new IllegalArgumentException("文字过长或有控制字符");
            if(type==Tag.TAG_STRING) return StringTag.valueOf(s);
            double n;
            try { n=Double.parseDouble(s); } catch(NumberFormatException ex) {throw new IllegalArgumentException("请输入数字");}
            if (!Double.isFinite(n) || n<min || n>max || type<=Tag.TAG_LONG && n!=Math.rint(n))
                throw new IllegalArgumentException("范围 "+min+" ~ "+max+(type<=Tag.TAG_LONG?"，仅整数":""));
            return switch(type) {
                case Tag.TAG_BYTE -> ByteTag.valueOf((byte)n);
                case Tag.TAG_SHORT -> ShortTag.valueOf((short)n);
                case Tag.TAG_INT -> IntTag.valueOf((int)n);
                case Tag.TAG_LONG -> LongTag.valueOf((long)n);
                case Tag.TAG_FLOAT -> FloatTag.valueOf((float)n);
                case Tag.TAG_DOUBLE -> DoubleTag.valueOf(n);
                default -> throw new IllegalArgumentException("类型不支持");
            };
        }
    }

    public static String unavailable(EntityType<?> type) {
        if (type==null || type==EntityType.PLAYER || type==EntityType.FISHING_BOBBER) return "此类型需要已有玩家或持有者";
        if (type==EntityType.COMMAND_BLOCK_MINECART) return "指令实体禁止生成";
        if (!type.canSummon()) return "此类型禁止独立召唤";
        return "";
    }

    public static CompoundTag snapshot(Entity entity) {
        CompoundTag tag=entity.saveWithoutId(new CompoundTag());
        tag.putString("id",Objects.requireNonNull(ForgeRegistries.ENTITY_TYPES.getKey(entity.getType())).toString());
        return tag;
    }
    private static final Rule BIT=new Rule(Tag.TAG_BYTE,0,1,true);
    // Follow only known vanilla scalar paths. Never interpret a submitted string as SNBT or an NBT path.
    private static Tag nested(CompoundTag root,String path,Tag replacement) {
        if(path.startsWith("Attributes.")){
            var attributes=root.getList("Attributes",Tag.TAG_COMPOUND);
            for(int i=0;i<attributes.size();i++) {
                var a=attributes.getCompound(i);
                if(!path.equals("Attributes."+a.getString("Name")) || !a.contains("Base",Tag.TAG_DOUBLE))continue;
                Tag result=a.get("Base");
                if(replacement!=null)a.put("Base",replacement);
                return result;
            }
            return null;
        }
        int dot=path.lastIndexOf('.');
        if(dot<1 || dot>48 || path.length()-dot>4)return null;
        int index;
        try { index=Integer.parseInt(path.substring(dot+1)); }catch(NumberFormatException ex){return null;}
        String parent=path.substring(0,dot);
        if(index<0 || !path.equals(parent+"."+index))return null;
        ListTag list;
        if(parent.equals("HandDropChances") || parent.equals("ArmorDropChances"))list=root.getList(parent,Tag.TAG_FLOAT);
        else if(parent.startsWith("Pose.") && Set.of("Head","Body","LeftArm","RightArm","LeftLeg","RightLeg").contains(parent.substring(5)))
            list=root.getCompound("Pose").getList(parent.substring(5),Tag.TAG_FLOAT);
        else return null;
        if(index>=list.size())return null;
        Tag result=list.get(index);
        if(replacement!=null)list.set(index,replacement);
        return result;
    }

    public static Rule rule(Entity e,CompoundTag root,String key) {
        if(key.startsWith("Attributes.") && e instanceof LivingEntity && nested(root,key,null)!=null){
            return switch(key.substring(11)){
                case "minecraft:generic.max_health" -> new Rule(Tag.TAG_DOUBLE,1,1024,false);
                case "minecraft:generic.movement_speed","minecraft:generic.flying_speed" -> new Rule(Tag.TAG_DOUBLE,0,2,false);
                case "minecraft:generic.armor" -> new Rule(Tag.TAG_DOUBLE,0,30,false);
                case "minecraft:generic.attack_damage" -> new Rule(Tag.TAG_DOUBLE,0,100,false);
                case "minecraft:generic.follow_range" -> new Rule(Tag.TAG_DOUBLE,1,128,false);
                case "minecraft:generic.knockback_resistance" -> new Rule(Tag.TAG_DOUBLE,0,1,false);
                default -> null;
            };
        }
        if (e instanceof Mob && (key.startsWith("HandDropChances.") || key.startsWith("ArmorDropChances.")) && nested(root,key,null)!=null)
            return new Rule(Tag.TAG_FLOAT,0,1,false);
        if (key.startsWith("Pose.") && e instanceof ArmorStand && nested(root,key,null)!=null)
            return new Rule(Tag.TAG_FLOAT,-360,360,false);
        if(e instanceof com.redabysslucia.dragonrise_reforge.entities.TerroristEntity && TERRORIST.contains(key)) {
            return switch(key) {
                case "DrSpreadMultiplier" -> new Rule(Tag.TAG_FLOAT,0,10,false);
                case "DrDamageMultiplier" -> new Rule(Tag.TAG_FLOAT,0,100,false);
                default -> BIT;
            };
        }
        if(key.startsWith("Tags.") && e instanceof ArmedNpc && FLAGS.contains(key.substring(5))) return BIT;
        if(key.equals("CustomName"))return new Rule(Tag.TAG_STRING,0,0,false);
        if(e instanceof VehicleEntity v) {
            if(key.equals("Locked") && root.contains(key,Tag.TAG_BYTE))return BIT;
            float max=switch(key) {
                case "Health" -> v.getMaxHealth();
                case "LeftWheelHealth" -> v.getLeftWheelMaxHealth();
                case "RightWheelHealth" -> v.getRightWheelMaxHealth();
                case "MainEngineHealth" -> v.getMainEngineMaxHealth();
                case "SubEngineHealth" -> v.getSubEngineMaxHealth();
                default -> 0;
            };
            if(max>0 && root.contains(key,Tag.TAG_FLOAT))return new Rule(Tag.TAG_FLOAT,.01,Math.min(100000,max),false);
        }
        if(key.equals("Health") && e instanceof LivingEntity living) return new Rule(Tag.TAG_FLOAT,.01,Math.min(100000,living.getMaxHealth()),false);
        if(Set.of("Silent","Glowing","Invulnerable","NoGravity","CustomNameVisible").contains(key)) return BIT;
        if(e instanceof Mob && Set.of("PersistenceRequired","NoAI","CanPickUpLoot","LeftHanded").contains(key))return BIT;
        if(e instanceof ArmorStand && Set.of("ShowArms","Small","NoBasePlate","Invisible","Marker").contains(key))return BIT;
        Tag value=root.get(key);
        if(value instanceof ByteTag && Set.of("IsBaby","Sitting","Sheared","Saddle","IsChickenJockey","IsPatrolLeader",
                "IsSitting","IsTame","PlayerCreated","IsImmuneToZombification","CanBreakDoors","HasPumpkin","Pumpkin","IsFrozen",
                "IsGlowing","IsDancing","IsCharging","HasLeftHorn","HasRightHorn","PersistenceRequired").contains(key))return BIT;
        if(!(value instanceof NumericTag))return null;
        int type=value.getId();
        return switch(key) {
            case "RabbitType" -> new Rule(type,0,5,false);
            case "Variant" -> e instanceof net.minecraft.world.entity.animal.Parrot?new Rule(type,0,4,false):null;
            case "PuffState" -> new Rule(type,0,2,false);
            case "Age" -> e instanceof AgeableMob ? new Rule(type,-24000,6000,false):null;
            case "Air" -> new Rule(type,0,Math.min(32767,e.getMaxAirSupply()),false);
            case "Fire" -> new Rule(type,-20,1200,false);
            case "TicksFrozen" -> new Rule(type,0,300,false);
            case "PortalCooldown","InLove","HurtTime","BreedCooldown","EggLayTime" -> new Rule(type,0,Math.min(12000,type==Tag.TAG_BYTE?127:12000),false);
            case "AbsorptionAmount" -> new Rule(type,0,100,false);
            case "Color","CollarColor" -> new Rule(type,0,15,false);
            case "Size" -> e instanceof net.minecraft.world.entity.monster.Slime ? new Rule(type,0,7,false):null;
            case "Strength" -> new Rule(type,1,5,false);
            case "Temper" -> new Rule(type,0,100,false);
            default -> null;
        };
    }
    public static String initial(Entity entity,CompoundTag root,String key) {
        if (TERRORIST.contains(key) && !root.contains(key))return key.equals("DrAvoidAircraft")?"1":"1.0";
        if (key.startsWith("Tags."))return entity.getTags().contains(key.substring(5))?"1":"0";
        if (key.equals("CustomName"))return entity.hasCustomName()?entity.getCustomName().getString():"";
        var tag=key.contains(".")?nested(root,key,null):root.get(key);
        return tag instanceof NumericTag n?n.getAsNumber().toString():tag==null?"0":tag.getAsString();
    }

    public static void apply(Entity entity,Map<String,String> edits) {
        if(edits.size()>MAX_EDITS) throw new IllegalArgumentException("修改项过多");
        if(edits.isEmpty())return;
        CompoundTag data=snapshot(entity);
        for(var entry:edits.entrySet()){
            String key=entry.getKey();
            var rule=rule(entity,data,key);
            if(rule==null)throw new IllegalArgumentException("受保护或不适用的字段");
            var value=rule.parse(entry.getValue());
            if (key.startsWith("Tags.")) {
                var list=data.getList("Tags",Tag.TAG_STRING);
                String flag=key.substring(5);
                list.removeIf(t->t.getAsString().equals(flag));
                if(((ByteTag)value).getAsByte()!=0)list.add(StringTag.valueOf(flag));
                data.put("Tags",list);
            } else if(key.equals("CustomName")) {
                if(entry.getValue().isEmpty()) data.remove(key);
                else data.putString(key,Component.Serializer.toJson(Component.literal(entry.getValue())));
            } else if(key.contains(".")){
                if(nested(data,key,value)==null)throw new IllegalArgumentException("子字段无效");
            } else data.put(key,value);
        }
        entity.load(data);
    }
}
