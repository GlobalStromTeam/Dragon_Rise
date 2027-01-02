package com.redabysslucia.dragonrise_reforge.client.toolgun;

/** Coordinates in metres. The solver and the preview tessellate these same sample points. */
public enum DriveCourse {
    HILLS("连续陡坡",28,12,38,2,"°"),
    TWIST("交叉轴",45,15,85,5,"cm"),
    BUMPS("减速带",20,5,40,5,"cm"),
    SLALOM("蛇形转向",45,10,90,5,"%"),
    STOP("紧急制动",36,20,70,5,"m"),
    SPRINT("百米加速",0,0,0,0,"");

    static final DriveCourse[] CHASSIS={HILLS,TWIST,BUMPS,SLALOM,STOP};

    static final int HALF_WIDTH=8, START=-16;
    static final double STEP=.5;
    final String title,unit;
    final int standard,min,max,increment;
    DriveCourse(String title,int standard,int min,int max,int increment,String unit) {
        this.title=title;
        this.standard=standard;
        this.min=min;
        this.max=max;
        this.increment=increment;
        this.unit=unit;
    }
    String setting(int value) {
        return switch (this) {
            case HILLS -> "坡角";
            case TWIST,BUMPS -> "高度";
            case SLALOM -> "转向";
            case STOP -> "刹车点";
            case SPRINT -> "";
        }+" "+value+unit;
    }

    public double height(double x,double z,int strength) {
        double u=z-7;
        if (u<=0) return 0;
        return switch (this) {
            // A cosine transition keeps the tyre contact normals continuous at crests and valleys.
            case HILLS -> Math.tan(Math.toRadians(strength))*14/Math.PI*(1-Math.cos(u*Math.PI/14));
            case TWIST -> {
                double phase=u%12;
                double side=phase<6?1:-1;
                double rise=.5-.5*Math.cos(phase*Math.PI/3);
                yield strength*.01*rise*Math.max(0,Math.min(1,.5+x*side*.5));
            }
            case BUMPS -> {
                double phase=u%5;
                yield phase<2?strength*.005*(1-Math.cos(phase*Math.PI)):0;
            }
            default -> 0;
        };
    }

    double rack(double z,int strength) {
        return this==SLALOM && z>7 ? Math.sin((z-7)*Math.PI/14)*strength*.01 : 0;
    }
}
