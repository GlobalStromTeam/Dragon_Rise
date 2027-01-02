package com.redabysslucia.dragonrise_reforge.powertrain;

import com.redabysslucia.dragonrise_reforge.toolgun.Tuning;
import java.util.Map;

/** The same automatic shift thresholds and RPM calculation used by the driving HUD. */
public final class SprintTelemetry {
    public static final int LIMIT_SECONDS=60;
    private final PowertrainSpec spec;
    private final VehicleGearTable.Entry[] gears;
    private int slot=Transmission.NONE;
    private int lastShift=-100;
    private int tick=-1;
    public SprintTelemetry(PowertrainSpec original, Map<String,Double> values) {
        spec=new Tuning(values).powertrain(original);
        gears=new VehicleGearTable.Entry[spec.forwardGears()];
        for (int i=0;i<gears.length;i++) {
            String key="F"+(i+1);
            gears[i]=new VehicleGearTable.Entry(values.get(key+".speed").floatValue(),
                    values.get(key+".rpm").floatValue(),values.get(key+".torque").floatValue(),1);
        }
    }
    public record Gauge(int gear,int rpm,boolean shifting) {}

    public Gauge sample(double time,double kmh) {
        float speed=(float)Math.abs(kmh);
        int now=(int)Math.floor(time*20);
        if (tick!=now) {
            int target=0;
            while (target<gears.length-1 && speed>gears[target].topSpeed()) target++;
            int next=Transmission.automatic(slot,target,speed,VehicleGearTable.at(gears,slot<=0?0:slot-1).topSpeed(),now-lastShift,false);
            if (slot!=Transmission.NONE && slot!=next) lastShift=now;
            slot=next;
            tick=now;
        }
        float rpm=Engine.rpm(spec,gears,slot,DrivingState.Mode.AUTO,speed,time==0?0:1);
        return new Gauge(slot+1,Math.round(Math.max(spec.idleRpm(),rpm)),now-lastShift<Transmission.SHIFT_TICKS);
    }

    /** Interpolate a fixed track plane crossing, ignoring vertical travel, lateral slip and reverse crossings. */
    public static double crossing(double before,double after,double line,int step,int hz) {
        if (!(before<line && line<=after)) return Double.NaN;
        return (step-1+(line-before)/(after-before))/hz;
    }
}
