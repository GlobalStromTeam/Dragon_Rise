package com.redabysslucia.dragonrise_reforge.toolgun;

import com.redabysslucia.dragonrise_reforge.client.toolgun.DriveCourse;
import com.redabysslucia.dragonrise_reforge.powertrain.PowertrainSpec;
import com.redabysslucia.dragonrise_reforge.powertrain.SprintTelemetry;
import com.redabysslucia.dragonrise_reforge.powertrain.VehicleGearTable;
import net.minecraft.nbt.CompoundTag;
import java.util.Map;
import java.util.UUID;

public final class ToolGunTest {
    public static void run() {
        var original=new VehicleGearTable.Entry[]{new VehicleGearTable.Entry(22,2200,1,1)};
        var tune=new Tuning(Map.of("F",3d,"F2.speed",43d,"F2.torque",1.6,"red",4200d));
        var spec=tune.powertrain(PowertrainSpec.TRACK);
        assert spec.forwardGears()==3 && spec.maxRpm()==4200;
        assert PowertrainSpec.TRACK.maxRpm()==3000;
        var gears=tune.gears(false,original,3,60);
        assert gears.length==3 && gears[0].topSpeed()==20 && gears[1].topSpeed()==43;
        assert gears[1].torque()==1.6f && gears[2].topSpeed()==60;
        assert original[0].topSpeed()==22 && original[0].torque()==1;
        assert Tuning.damage(Map.of("fixed",20d,"resist",50d,"front",25d,"blast",50d),100,"front","blast")==15;
        assert Tuning.damage(Map.of("fixed",100d),25,"side","fire")==0;
        var f=new Parameters.Field("F","count","",1,"",1,1,12,1);
        assert !f.accepts(Double.NaN) && !f.accepts(Double.POSITIVE_INFINITY);
        assert !f.accepts(1.5) && !f.accepts(0) && !f.accepts(13) && f.accepts(12);

        history();
        recoil();
        driveCourses();
        sprint();
        String type="dragonrise_reforge:t72b3";
        var id=UUID.randomUUID();
        var save=new ToolStore();
        save.fleet(type).common=Map.of("maxHp",750d);
        save.fleet(type).singles.put(id,Map.of("maxHp",900d));
        var excluded=UUID.randomUUID();
        save.fleet(type).singles.put(excluded,Map.of());
        var stored=save.save(new CompoundTag());
        var loaded=ToolStore.load(stored);
        assert loaded.fleet(type).get(id).get("maxHp")==900;
        assert loaded.fleet(type).get(UUID.randomUUID()).get("maxHp")==750;
        assert loaded.fleet(type).get(excluded).isEmpty();
        assert loaded.fleet("dragonrise_reforge:santana").get(id).isEmpty();
        assert new ToolStore().fleet(type).get(id).isEmpty();
        loaded.fleet(type).singles.clear();
        assert save.fleet(type).get(id).get("maxHp")==900;
    }

    private static void history() {
        var store=new ToolStore();
        var fleet=store.fleet("test:tank");
        var player=UUID.randomUUID();
        var id=UUID.randomUUID();
        for(int i=0;i<26;i++) {
            fleet.commit(new ToolStore.Change(id,player,"editor",100+i,"APPLY",false,
                    fleet.singles.get(id),Map.of("maxHp",500d+i),fleet.common,null,Map.of(),Map.of()));
        }
        assert fleet.revision==26 && fleet.cursor==20 && fleet.history.size()==20;
        assert fleet.get(id).get("maxHp")==525;
        for(int i=0;i<20;i++)fleet.move(false);
        assert fleet.peek(false)==null && fleet.get(id).get("maxHp")==505;
        var loaded=ToolStore.load(store.save(new CompoundTag()));
        var replay=loaded.fleet("test:tank");
        assert replay.revision==46 && replay.cursor==0;
        for(int i=0;i<20;i++)replay.move(true);
        assert replay.peek(true)==null && replay.get(id).get("maxHp")==525;
        replay.commit(new ToolStore.Change(id,player,"editor",200,"KEEP",true,Map.of(),
                Map.of("maxHp",800d),Map.of(),null,Map.of(),Map.of()));
        assert replay.get(id).get("maxHp")==525 && replay.get(UUID.randomUUID()).get("maxHp")==800;
        replay.commit(new ToolStore.Change(id,player,"editor",201,"TYPE",true,replay.common,
                Map.of("maxHp",300d),Map.of(),replay.singles,Map.of(),Map.of()));
        var fresh=ToolStore.load(loaded.save(new CompoundTag())).fleet("test:tank");
        assert fresh.get(id).get("maxHp")==300;
        fresh.move(false);
        assert fresh.get(id).get("maxHp")==525 && fresh.common.get("maxHp")==800;
        fresh.commit(new ToolStore.Change(id,player,"editor",202,"CLEAR",false,fresh.singles.get(id),
                null,fresh.common,null,Map.of(),Map.of()));
        assert fresh.peek(true)==null && fresh.get(id).get("maxHp")==800;
        fresh.move(false);
        assert fresh.get(id).get("maxHp")==525;
        assert Equipment.NAMES.size()==Equipment.SOUNDS.size();
    }

    private static void sprint() {
        assert DriveCourse.SPRINT.height(0,100,0)==0;
        assert Math.abs(SprintTelemetry.crossing(99.9,100.1,100,1201,120)-10.0041666667)<1e-8;
        assert Double.isNaN(SprintTelemetry.crossing(25.2,24.9,25,150,120));
        assert Double.isNaN(SprintTelemetry.crossing(24.9,24.99,25,150,120));
        var gears=Map.of("F",2d,"F1.speed",12d,"F2.speed",30d,"F1.rpm",2400d,
                "F2.rpm",2600d,"F1.torque",1d,"F2.torque",1d);
        var telemetry=new SprintTelemetry(PowertrainSpec.TRACK,gears);
        var launch=telemetry.sample(0,0);
        assert launch.gear()==1 && launch.rpm()==1000;
        var up=telemetry.sample(1,13);
        assert up.gear()==2 && up.shifting() && up.rpm()<2400;
        assert !telemetry.sample(1.5,25).shifting();
    }

    private static void driveCourses() {
        for (DriveCourse course:DriveCourse.values()) {
            assert course.height(2,0,28)==0;
            assert course.height(-2,7,28)==0;
        }
        var hills=DriveCourse.HILLS;
        assert Math.abs(hills.height(0,21,28)-hills.height(0,49,28))<1e-8;
        assert hills.height(0,21,28)>4 && Math.abs(hills.height(0,35,28))<1e-8;
        double slope=(hills.height(0,14.25,28)-hills.height(0,13.75,28))/.5;
        assert Math.abs(Math.toDegrees(Math.atan(slope))-28)<.05;
        assert DriveCourse.TWIST.height(1,10,45)==.45;
        assert DriveCourse.TWIST.height(-1,10,45)==0;
        assert DriveCourse.TWIST.height(-1,16,45)==.45;
        assert DriveCourse.BUMPS.height(0,8,20)==.2;
        assert DriveCourse.BUMPS.height(0,11,20)==0;
        assert DriveCourse.STOP.height(0,36,36)==0;
    }

    private static void recoil() {
        var p=new Recoil.Profile(java.util.List.of("muzzle"),"barrel",null,60,1,1,false,true);
        var values=new java.util.HashMap<>(Map.of("a.damage",500d,"a.blast",80d,"a.radius",4d,"a.recoil",1d));
        double standard=p.impulse(values,"a.");
        assert standard>0;
        values.put("a.velocity",1200d);
        assert p.impulse(values,"a.")==standard;
        values.put("a.recoil",.5);
        values.put(Recoil.VEHICLE,2d);
        assert p.impulse(values,"a.")==standard;
        values.put(Recoil.VEHICLE,0d);
        assert p.impulse(values,"a.")==0;
        values.put(Recoil.VEHICLE,10d);
        values.put("a.recoil",10d);
        assert p.impulse(values,"a.")==500000;
        assert Recoil.Slide.read(values,"a.").travel(.1)==0;
        for (double z:new double[]{.5,.85,1,1.25,1.8}) {
            var slide=new Recoil.Slide(.42,2.4,z);
            assert slide.travel(0)==0 && slide.travel(3)<.0001;
            double max=0;
            for(int i=0;i<=1000;i++) max=Math.max(max,slide.travel(i*.001));
            assert max>.419 && max<=.420001;
        }
    }
}
