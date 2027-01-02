package com.redabysslucia.dragonrise_reforge.toolgun;

import java.util.List;

/** Stable save IDs. Append only. Zero keeps the native layer (or silences an optional layer). */
public final class Equipment {
    public static final List<String> SOUNDS=List.of("","tank_engine_high","tank_engine_loop3","m2a3_engine_loop",
            "m1a2_engine","t80_engine","type100_engine","ztz99a_engine","gas_turbine_engine","wheel_engine_3057",
            "wheel_loop1","track_roll","gearbox_shift","vehicle_engine_start","engine/bradley/exterior_start",
            "engine/bradley/exterior_stop","engine/bradley/exterior_idle","engine/bradley/exterior_throttle",
            "m3a3_tow_raise_3p","m3a3_tow_lower_3p","r6_drone_moving","jet_engine_start","jet_engine");
    public static final List<String> NAMES=List.of("原车","坦克高转","坦克循环","M2A3","M1A2","T-80","100 式","99A",
            "燃气轮机","轮式 3057","轮式循环","履带滚动","换挡","引擎启动","布雷德利启动","布雷德利熄火",
            "布雷德利怠速","布雷德利高转","升起机构","收回机构","无人机电机","喷气启动","喷气引擎");
    public static final String[] LAYERS={"idle","high","start","stop","shift","track","turret"};
    public static final String[] TITLES={"怠速","高转","启动","熄火","换挡","履带","炮塔转动"};
    public static final String[] TYPES={"前照","尾灯","刹车","倒车","警示","左舷","右舷","航行","常亮"};
    public static final int LIGHTS=8;
    public static String lamp(int index) { return "lamp."+index+"."; }
    public static String audio(String layer) { return "audio."+layer+"."; }
    public static String name(String key,int id){
        if(id==0 && (key.contains(".start.")||key.contains(".stop.")||key.contains(".turret.")))return "关闭";
        if(id==0 && key.contains(".high."))return "随怠速";
        if (id<0 || id>=NAMES.size()) return "未知";
        return NAMES.get(id);
    }
    private Equipment(){}
}
