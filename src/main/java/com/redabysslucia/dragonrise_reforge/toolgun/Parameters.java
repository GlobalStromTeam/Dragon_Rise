package com.redabysslucia.dragonrise_reforge.toolgun;

import com.atsuishio.superbwarfare.data.gun.GunData;
import com.atsuishio.superbwarfare.data.vehicle.DefaultVehicleData;
import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineType;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.physics.ground.GroundDriveConfig;
import com.redabysslucia.dragonrise_reforge.powertrain.*;
import net.minecraft.world.entity.EntityType;
import java.util.*;
import static com.atsuishio.superbwarfare.data.gun.GunProp.*;

/** Both sides derive the allowlist from the same vehicle. Units here are the units the editor shows. */
public final class Parameters {
    public static final String[] CATEGORIES={"动力系统","变速箱","底盘操控","装甲与生命","车载武器","座位与视角","载具音效","载具灯光","修改记录"};
    public static final String FORWARD="e.MaxForwardSpeed", REVERSE="e.MaxReverseSpeed";
    public record Field(String key,String label,String unit,int category,String group,double initial,
                        double min,double max,double step) {
        public boolean derived() { return key.startsWith("calc."); }
        public boolean integral() { return step==1; }
        public boolean live() { return key.equals("hp") || key.startsWith("reserve."); }
        public boolean accepts(double n) {
            return Double.isFinite(n) && n>=min && n<=max && (!integral() || n==Math.rint(n));
        }
    }
    public final Map<String,Field> fields=new LinkedHashMap<>();
    public final Map<String,Double> defaults=new LinkedHashMap<>();
    public final Map<String,String> ammoLabels=new LinkedHashMap<>();
    public final Map<String,List<String>> mountNames=new LinkedHashMap<>();
    public final Map<String,Recoil.Profile> shots=new LinkedHashMap<>();
    private int category;
    private String group;

    private void add(String key,String label,String unit,double n,double min,double max,double step) {
        if (!Double.isFinite(n) || key.length()>100) return;
        fields.put(key,new Field(key,label,unit,category,group,n,min,max,step));
        defaults.put(key,n);
    }
    private void group(int tab,String title) { category=tab; group=title; }
    public Parameters(VehicleEntity v) {
        var raw=Tuning.original(v);
        equipment(v,raw);
        if (AdvancedDriving.ground(v)) ground(v,raw);
        else if (raw.getEngineType()==EngineType.SHIP) {
            group(0,"水上推进");
            var d=GroundDriveConfig.Companion.resolve(raw.getEngineInfo(),1000,9.81,false,null,null);
            add(FORWARD,"前进极速","km/h",d.getMaxForwardSpeedMps()*3.6,1,300,.5);
            add(REVERSE,"倒车极速","km/h",d.getMaxReverseSpeedMps()*3.6,1,150,.5);
            add("e.AccelerationMps2","加速度","m/s²",engine(raw,"AccelerationMps2",8),.5,32,.1);
            group(2,"船舵");
            add("e.SteeringSpeed","转向系数","",engine(raw,"SteeringSpeed",.15),.052,.362,.01);
        }
        else if (EnumSet.of(EngineType.AIRCRAFT,EngineType.DRONE,EngineType.FPV_DRONE,EngineType.HELICOPTER,
                EngineType.AIRSHIP,EngineType.TOM6).contains(raw.getEngineType())) {
            boolean ship=raw.getEngineType()==EngineType.AIRSHIP;
            group(0,"飞行器");
            if (raw.getMass()>0) add("mass","机体质量","t",raw.getMass(),raw.getMass()*.5,raw.getMass()*2,.01);
            var air=raw.getPhysics().getAir();
            if (air!=null && air.getMaxSpeedMps()!=null)
                add("p.Air.MaxSpeedMps","最大空速","km/h",air.getMaxSpeedMps()*3.6,10,1200,.5);
            if (air==null && raw.getEngineInfo().containsKey("SpeedRate"))
                add("e.SpeedRate","动力速度倍率","",engine(raw,"SpeedRate",1),.1,3,.05);
            group(2,"飞行操纵");
            String yaw=ship?"SteeringSpeed":"YawSpeed";
            add("e."+yaw,"偏航速度","倍",engine(raw,yaw,1),.1,3,.05);
            add("e.RollSpeed","滚转速度","倍",engine(raw,"RollSpeed",1),.1,3,.05);
            if (air==null || air.getMaxPitchRateDegPerS()==null)
                add("e.PitchSpeed","俯仰速度","倍",engine(raw,"PitchSpeed",1),.1,3,.05);
        }
        group(3,"车体");
        add("hp","当前生命","HP",v.getHealth(),1,100000,0.5);
        add("maxHp","生命上限","HP",raw.getMaxHealth(),1,100000,5);
        add("fixed","附加固定减伤","HP",0,0,10000,0.5);
        add("resist","附加通用抗性","%",0,-100,100,1);
        group(3,"方向附加抗性");
        String[] zones={"front","side","rear","roof","projectile","blast","fire"};
        String[] names={"正面","侧面","背面","顶部","弹丸","爆炸","火焰"};
        for (int i=0;i<zones.length;i++) {
            if (i==4) group(3,"伤害类型");
            add(zones[i],names[i],"%",0,-100,100,1);
        }
        for (int i=0;i<raw.damageModifiers.list.size();i++) {
            var rule=raw.damageModifiers.list.get(i).value;
            boolean reduce=rule.getType()==com.atsuishio.superbwarfare.entity.vehicle.damage.DamageModify.ModifyType.REDUCE;
            if (!reduce && rule.getType()!=com.atsuishio.superbwarfare.entity.vehicle.damage.DamageModify.ModifyType.MULTIPLY) continue;
            String source=rule.getSource();
            group(3,"原车规则 · "+(reduce?"固定扣减":"伤害倍率"));
            String label=source.equalsIgnoreCase("All")?"所有伤害":source.replace("superbwarfare:","").replace("minecraft:","");
            add(ruleKey(i,rule),label,reduce?"HP":"倍",rule.getValue(),reduce?-1000:0,reduce?10000:25,reduce?.5:.05);
        }
        for (int i=0;i<raw.seats().size();i++) {
            var seat=raw.seats().get(i);
            String prefix="s"+i+".";
            String title="座位 "+(i+1);
            group(5,title+" · "+seat.getPosition());
            xyz(prefix+"seat","乘坐",3);
            var camera=seat.getCameraPos();
            if (camera!=null && (!camera.getPosition().isBlank() || !camera.getZoomPosition().isBlank()))
                xyz(prefix+"view","眼位",4);
            xyz(prefix+"chase","第三人称",8);
            group(5,title+" · 上下车");
            add(prefix+"boarding","就近上车点","开关",0,0,1,1);
            xyz(prefix+"entry","上车点",10);
            xyz(prefix+"exit","下车偏移",4);
            group(5,title+" · 可控武器");
            for (var key:new TreeSet<>(raw.weaponKeys()))
                add(prefix+"control."+key,key,"开关",seat.weapons().contains(key)?1:0,0,1,1);
        }
        if (!raw.weaponKeys().isEmpty()) {
            group(4,"物理后坐 · 整车共用");
            add(Recoil.VEHICLE,"整车倍率","倍",
                    com.atsuishio.superbwarfare.physics.WeaponRecoilFormula.resolveVehicleFactor(raw.getPhysics()),0,10,.05);
            var slide=raw.getPhysics().getStaticTurret().getRecoil();
            if (slide!=null) {
                group(4,"物理滑轨 · 主炮共用");
                add(Recoil.SLIDE+"MaxStrokeM","最大行程","cm",slide.getMaxStrokeM()*100,.5,120,.5);
                add(Recoil.SLIDE+"StiffnessNPerM","复进刚度","kN/m",slide.getStiffnessNPerM()/1000d,1,1500,5);
                add(Recoil.SLIDE+"DampingNsPerM","阻尼","kN·s/m",slide.getDampingNsPerM()/1000d,.1,200,.5);
            }
        }
        for (var pair:new TreeMap<>(v.getGunDataMap()).entrySet()) {
            String name=pair.getKey();
            var gun=pair.getValue();
            List<String> mounts=new ArrayList<>();
            for (int i=0;i<raw.seats().size();i++) if (raw.seats().get(i).weapons().contains(name)) mounts.add("座"+(i+1));
            mountNames.put(name,mounts);
            var consumers=gun.get(AMMO_CONSUMER);
            for (int i=0;i<Math.max(1,consumers.size());i++) {
                GunData sample=GunData.from(gun.stack.copy());
                sample.selectedAmmoType.set(i);
                String key="gun."+name+"/"+i+".";
                String label="弹种 "+(i+1);
                if (!consumers.isEmpty()) label+=" "+String.join(",",consumers.get(i).getAmmo().list).replace("superbwarfare:","").replace("dragonrise_reforge:","");
                ammoLabels.put(key,label);
                var shot=Recoil.profile(v,sample);
                shots.put(key,shot);
                group(4,"物理后坐 · 当前弹种");
                add(key+"recoil","后坐倍率","倍",Recoil.factor(sample),0,10,.05);
                if (!shot.physicalSlide() && !shot.bone().isEmpty()) {
                    group(4,"炮管动画 · 行程为 0 沿用原动画");
                    add(key+"stroke","后退行程","cm",0,0,100,2);
                    add(key+"frequency","复进频率","Hz",2.4,.75,8,.1);
                    add(key+"damping","阻尼比","",.85,.5,1.8,.05);
                }
                group(4,"镜头震动 · 当前弹种");
                var shake=sample.get(SHOOT_SHAKE);
                if (shake!=null) {
                    add(key+"shake","开火震动","开关",1,0,1,1);
                    add(key+"shakeRadius","影响范围","m",shake.x,0,64,.5);
                    add(key+"shakeTime","持续参数","",shake.y,0,20,.5);
                    add(key+"shakePower","震动强度","",shake.z,0,100,2);
                }
                group(4,name+" · 弹道与装填");
                if (shot.velocity()>0 && shot.velocity()<=150)
                    add(key+"velocity","弹丸初速","m/s",shot.velocity()*20,1,3000,5);
                add(key+"spread","散布","",sample.get(SPREAD),0,25,.01);
                if (sample.get(EXPLOSION_RADIUS)>0)
                    add(key+"penetration","爆炸穿透比例","%",sample.get(EXPLOSION_PENETRATION_RATIO),0,100,1);
                add(key+"damage","直击伤害","HP",sample.get(DAMAGE),0,100000,0.5);
                add(key+"blast","爆炸伤害","HP",sample.get(EXPLOSION_DAMAGE),0,10000,0.5);
                add(key+"radius","爆炸半径","m",sample.get(EXPLOSION_RADIUS),0,16,0.1);
                add(key+"rpm","基础射速","RPM",sample.get(RPM),1,6000,1);
                if (sample.get(MAGAZINE)>0) {
                    add(key+"mag","弹容","发",sample.get(MAGAZINE),1,4096,1);
                    add(key+"reload","常规装填","s",sample.get(NORMAL_RELOAD_TIME)/20d,0,300,0.05);
                    add(key+"empty","空仓装填","s",sample.get(EMPTY_RELOAD_TIME)/20d,0.05,300,0.05);
                    if (i==0) add("reserve."+name,"虚拟备弹","发",gun.virtualAmmo.get(),0,4096,1);
                }
                group(4,"热量与反馈");
                add(key+"heat","单发热量","",sample.get(HEAT_PER_SHOOT),0,100,0.1);
                add(key+"cool","自然冷却","/tick",sample.get(NATURAL_COOLDOWN),0,100,0.05);
                add(key+"delay","冷却延时","tick",sample.get(HEAT_COOLDOWN_DELAY),0,1200,1);
                group(4,"炮口与声音");
                if (sample.get(SHOOT_POS).hasBonePositions()) {
                    add(key+"flash","炮口火光","开关",sample.get(HAS_MUZZLE_FLASH)?1:0,0,1,1);
                    add(key+"flashSize","火光尺寸","倍",sample.get(MUZZLE_FLASH_SIZE),.05,12,.1);
                }
                if (shot.sound()!=null) add(key+"soundRadius","开火声范围参数","",sample.get(SOUND_RADIUS),1,256,1);
                if (sample.get(SOUND_INFO)!=null) add(key+"sound","武器音效","开关",1,0,1,1);
            }
        }
    }

    private void equipment(VehicleEntity v,DefaultVehicleData raw) {
        boolean ground=AdvancedDriving.ground(v);
        boolean turret=!raw.getTurrets().isEmpty();
        if (ground || turret) {
            group(6,"听音位置");
            add("audio.inside","车内衰减","%",0,0,100,1);
            var spec=VehiclePowertrain.originalSpec(v);
            double volume=engine(raw,"EngineSoundVolume",.6);
            for(int i=0;i<Equipment.LAYERS.length;i++){
                if(i==6?!turret:!ground || i==5 && raw.getEngineType()!=EngineType.TRACK) continue;
                group(6,Equipment.TITLES[i]);
                String k=Equipment.audio(Equipment.LAYERS[i]);
                add(k+"source","音源","",0,0,Equipment.SOUNDS.size()-1,1);
                add(k+"gain","音量","",i<2?volume:i==5?.9:.55,0,2,.05);
                add(k+"pitch","音调","倍",i==0?spec.pitchIdle():i==1?spec.pitchMax():1,.5,2,.05);
            }
        }
        for(int i=0;i<Equipment.LIGHTS;i++) {
            String k=Equipment.lamp(i);
            boolean front=i<2;
            group(7,"灯位 "+(i+1));
            add(k+"enabled","启用","开关",0,0,1,1);
            add(k+"type","类型","",i/2,0,Equipment.TYPES.length-1,1);
            add(k+"x","横向 X","m",((i&1)==0?1:-1)*v.getBbWidth()*.32,-24,24,.05);
            add(k+"y","高度 Y","m",v.getBbHeight()*.4,-12,24,.05);
            add(k+"z","纵向 Z","m",(front?1:-1)*v.getBbWidth()*.5,-48,48,.05);
            group(7,"发光与闪烁");
            add(k+"r","红","",255,0,255,1);
            add(k+"g","绿","",front?241:i>=6?255:45,0,255,1);
            add(k+"b","蓝","",front?200:i>=6?255:25,0,255,1);
            add(k+"gain","亮度","",1,0,3,.1);
            add(k+"size","光斑半径","m",.12,.03,.8,.01);
            add(k+"hz","闪烁频率","Hz",0,0,4,.1);
            add(k+"night","仅夜间","开关",0,0,1,1);
        }
    }

    private static double engine(DefaultVehicleData raw,String key,double fallback) {
        var element=raw.getEngineInfo().get(key);
        if (element instanceof kotlinx.serialization.json.JsonPrimitive p) {
            try { return Double.parseDouble(p.getContent()); } catch (NumberFormatException ignored) {}
        }
        return fallback;
    }

    public double simulate(Map<String,Double> draft,double shot,String zone,String kind) {
        double damage=Tuning.damage(draft,shot,zone,kind);
        String source=switch (kind) {
            case "blast" -> "superbwarfare:custom_explosion";
            case "projectile" -> "superbwarfare:projectile_hit";
            default -> "minecraft:in_fire";
        };
        for (String key:fields.keySet()) if (key.startsWith("armor.") && (key.endsWith(".All") || key.endsWith("."+source))) {
            double n=draft.getOrDefault(key,defaults.get(key));
            damage=key.contains(".REDUCE.")?Math.max(0,damage-n):damage*n;
            if (damage<=0) break;
        }
        return damage;
    }

    static String ruleKey(int i, com.atsuishio.superbwarfare.entity.vehicle.damage.DamageModify rule) {
        return "armor."+i+"."+rule.getType()+"."+rule.getSource();
    }

    private void xyz(String prefix,String name,double limit) {
        for (String axis:List.of("X","Y","Z")) add(prefix+axis,name+" "+axis,"m",0,-limit,limit,.05);
    }
    private void ground(VehicleEntity v, DefaultVehicleData raw) {
        var physics=raw.getPhysics();
        boolean track=raw.getEngineType()==EngineType.TRACK;
        var drive=GroundDriveConfig.Companion.resolve(raw.getEngineInfo(),raw.getMass()*1000,physics.getGravity(),track,
                track?null:v.getGroundTargetSpeedMps(false),track?null:v.getGroundTargetSpeedMps(true));
        var spec=VehiclePowertrain.originalSpec(v);
        group(0,"地面驱动");
        add(FORWARD,"前进极速","km/h",drive.getMaxForwardSpeedMps()*3.6,1,360,0.5);
        add(REVERSE,"倒车极速","km/h",drive.getMaxReverseSpeedMps()*3.6,1,180,0.5);
        add("e.Acceleration","加速度","m/s²",drive.getAcceleration(),.1,40,.1);
        if (raw.getMass()>0) add("mass","整车质量","t",raw.getMass(),Math.max(.01,raw.getMass()*.25),raw.getMass()*4,.1);
        if (raw.getMass()>0) {
            double kw=drive.getRatedPowerW()/1000;
            add("calc.kw","额定功率","kW",kw,.001,1e7,5);
            add("calc.nm","红线等效扭矩","N·m",kw*9549.2966/spec.maxRpm(),.001,1e8,5);
            add("calc.ratio","功重比","kW/t",kw/raw.getMass(),.001,1e5,.5);
        }
        group(0,"发动机");
        add("idle","怠速","RPM",spec.idleRpm(),100,5000,50);
        add("red","转速上限","RPM",spec.maxRpm(),500,20000,50);
        if (Transmission.typeOf(v)==Transmission.Type.MT) add("wear","进阶磨损","倍",1,0,10,.1);
        if (drive.getMaxWaterSpeed()>0 || drive.getBuoyancy()>=1) {
            group(0,"水上推进");
            add("e.MaxWaterSpeed","水上极速","km/h",drive.getMaxWaterSpeed()*3.6,0,120,.5);
            add("e.WaterAcceleration","水上加速","m/s²",drive.getWaterAcceleration(),.01,20,.05);
        }
        group(2,"转向与制动");
        add("e.SteeringResponse","转向响应","s",drive.getSteeringResponseSeconds(),.02,5,.02);
        if (track) add("e.PivotSpeed","原地转向","km/h",drive.getPivotSpeedMps()*3.6,.1,36,.1);
        else add("p.WheelSteeringAngle","转向角","rad",physics.getWheelSteeringAngle(),.06,1.4,.01);
        add("floor","低转转向下限","",spec.steerSpeedFloor(),.05,1,.05);
        add("e.highSpeed","高速额外衰减","",0,0,.95,.05);
        add("e.turnLoss","满舵驱动力损失","",0,0,.95,.05);
        add("e.BrakePower","制动减速度","m/s²",drive.getBrakePower(),.1,40,.1);
        add("e.coast","滑行机刹","倍",1,0,5,.1);
        add("e.Traction","牵引系数","",drive.getTraction(),.1,4,.05);
        if (track) {
            add("p.TrackFriction","履带摩擦","",physics.getTrackFriction(),.1,3,.05);
            if (physics.getTracked()!=null) for (String side:List.of("Left","Right")) {
                var def=physics.getTracked();
                var s=(side.equals("Left")?def.getLeft():def.getRight()).getSuspension();
                group(2,side.equals("Left")?"左侧悬挂":"右侧悬挂");
                String k="p."+side+".";
                add(k+"Frequency","频率 (0 自动)","Hz",s.getFrequency(),0,5,.1);
                add(k+"CompressionDampingRatio","压缩阻尼","",s.getCompressionDampingRatio(),.25,1.5,.05);
                add(k+"ReboundDampingRatio","回弹阻尼","",s.getReboundDampingRatio(),.25,1.5,.05);
                add(k+"TravelUp","上行程","m",s.getTravelUp(),.03,.8,.01);
                add(k+"TravelDown","下行程","m",s.getTravelDown(),.04,.8,.01);
            }
        }
        else {
            add("p.WheelTyreFriction","轮胎抓地","",physics.getWheelTyreFriction(),.4,3,.05);
            if (!physics.getRigidSuspension()) {
                group(2,"悬挂");
                add("p.WheelSuspensionFrequency","固有频率","Hz",physics.getWheelSuspensionFrequency(),.5,6,.1);
                add("p.WheelSuspensionDampingRatio","阻尼比","",physics.getWheelSuspensionDampingRatio(),.2,1.5,.05);
                add("p.SuspensionTravelUp","上行程","m",physics.getSuspensionTravelUp(),.03,.8,.01);
                add("p.SuspensionTravelDown","下行程","m",physics.getSuspensionTravelDown(),.04,.8,.01);
            }
        }
        {
            group(2,"车体重心偏移");
            var c=physics.getCenterOfMassOffset();
            add("p.cx","横向 X","m",c.x,c.x-1,c.x+1,.02);
            add("p.cy","高度 Y","m",c.y,c.y-1,c.y+1,.02);
            add("p.cz","纵向 Z","m",c.z,c.z-1,c.z+1,.02);
        }
        for (boolean reverse:new boolean[]{false,true}) {
            String dir=reverse?"R":"F";
            int count=reverse?spec.reverseGears():spec.forwardGears();
            double speed=defaults.get(reverse?REVERSE:FORWARD);
            var table=VehicleGearTable.build(EntityType.getKey(v.getType()),reverse,count,speed,spec.maxRpm());
            group(1,reverse?"倒挡":"前进挡");
            add(dir,"挡位数量","挡",count,reverse?0:1,Math.max(12,count),1);
            for (int i=1;i<=Math.max(12,count);i++) {
                var e=table[Math.min(i,table.length)-1];
                String k=dir+i;
                group(1,k+" 挡");
                add(k+".speed","换挡车速","km/h",e.topSpeed(),.51,500,.5);
                add(k+".rpm","换挡转速","RPM",e.shiftRpm(),101,20000,50);
                add(k+".torque","拖挡扭矩","倍",e.torque(),.1,3,.05);

            }
        }
    }

    public Map<String,Double> checked(Map<String,Double> changes, boolean type) {
        var out=new TreeMap<String,Double>();
        for (var edit:changes.entrySet()) {
            Field f=fields.get(edit.getKey());
            double n=edit.getValue();
            if (f==null || f.derived() || !f.accepts(n) || type && f.live()) throw new IllegalArgumentException("不支持的参数或数值越界");
            if (f.unit.equals("s") && f.category==4 && Math.abs(n*20-Math.rint(n*20))>.00001)
                throw new IllegalArgumentException("装填时间须为 0.05 秒的倍数");
            if (f.key.endsWith(".Frequency") && n>0 && n<.6) throw new IllegalArgumentException("频率为 0 或 0.6–5 Hz");
            if (f.live() || n!=f.initial) out.put(f.key,n);
        }
        Map<String,Double> all=new HashMap<>(defaults);
        all.putAll(out);
        if (out.containsKey("hp") && all.get("hp")>all.get("maxHp")) throw new IllegalArgumentException("生命超过上限");
        if (all.containsKey("red")) {
            if (all.get("idle")>=all.get("red")) throw new IllegalArgumentException("怠速必须低于上限");
            for (String dir:List.of("F","R")) {
                double prev=0;
                for (int i=1;i<=all.get(dir);i++) {
                    double speed=all.get(dir+i+".speed");
                    if (speed<=prev) throw new IllegalArgumentException("各挡速度必须递增");
                    prev=speed;
                }
                for (int i=all.get(dir).intValue()+1;i<=12;i++)
                    for (String suffix:List.of(".speed",".rpm",".rate",".torque")) out.remove(dir+i+suffix);
            }
        }
        return out;
    }
}
