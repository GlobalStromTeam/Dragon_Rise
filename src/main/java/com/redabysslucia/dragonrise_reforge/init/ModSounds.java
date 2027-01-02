package com.redabysslucia.dragonrise_reforge.init;

import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModSounds {
    public static final DeferredRegister<SoundEvent> REGISTRY = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, Dragonrise_reforge.MODID);

    public static final RegistryObject<SoundEvent> TERRORIST_IDLE = REGISTRY.register("terrorist_idle", () -> 
        SoundEvent.createVariableRangeEvent(new ResourceLocation(Dragonrise_reforge.MODID, "terrorist_idle")));
    
    public static final RegistryObject<SoundEvent> TERRORIST_STEP = REGISTRY.register("terrorist_step", () -> 
        SoundEvent.createVariableRangeEvent(new ResourceLocation(Dragonrise_reforge.MODID, "terrorist_step")));
    
    public static final RegistryObject<SoundEvent> TERRORIST_HURT = REGISTRY.register("terrorist_hurt", () -> 
        SoundEvent.createVariableRangeEvent(new ResourceLocation(Dragonrise_reforge.MODID, "terrorist_hurt")));
    
    public static final RegistryObject<SoundEvent> TERRORIST_DEATH = REGISTRY.register("terrorist_death", () -> 
        SoundEvent.createVariableRangeEvent(new ResourceLocation(Dragonrise_reforge.MODID, "terrorist_death")));
    
    public static final RegistryObject<SoundEvent> TERRORIST_SHOOT = REGISTRY.register("terrorist_shoot", () -> 
        SoundEvent.createVariableRangeEvent(new ResourceLocation(Dragonrise_reforge.MODID, "terrorist_shoot")));

    /** 桑塔纳「点灯」循环音（V 键开关） */
    public static final RegistryObject<SoundEvent> SANTANA_LOOP = REGISTRY.register("santana_loop", () ->
        SoundEvent.createVariableRangeEvent(new ResourceLocation(Dragonrise_reforge.MODID, "santana_loop")));

    public static final RegistryObject<SoundEvent> SUPPLY_STATION_CHARGING = REGISTRY.register("supply_station_charging", () ->
        SoundEvent.createVariableRangeEvent(new ResourceLocation(Dragonrise_reforge.MODID, "supply_station_charging")));

    public static final RegistryObject<SoundEvent> SUPPLY_STATION_COMPLETE = REGISTRY.register("supply_station_complete", () ->
        SoundEvent.createVariableRangeEvent(new ResourceLocation(Dragonrise_reforge.MODID, "supply_station_complete")));

    // 侦察无人车音效
    public static final RegistryObject<SoundEvent> R6_DRONE_MOVING = REGISTRY.register("r6_drone_moving", () ->
        SoundEvent.createVariableRangeEvent(new ResourceLocation(Dragonrise_reforge.MODID, "r6_drone_moving")));
    public static final RegistryObject<SoundEvent> R6_DRONE_FAST = REGISTRY.register("r6_drone_fast", () ->
        SoundEvent.createVariableRangeEvent(new ResourceLocation(Dragonrise_reforge.MODID, "r6_drone_fast")));
    public static final RegistryObject<SoundEvent> R6_DRONE_JUMP = REGISTRY.register("r6_drone_jump", () ->
        SoundEvent.createVariableRangeEvent(new ResourceLocation(Dragonrise_reforge.MODID, "r6_drone_jump")));
    public static final RegistryObject<SoundEvent> R6_DRONE_DOWN = REGISTRY.register("r6_drone_down", () ->
        SoundEvent.createVariableRangeEvent(new ResourceLocation(Dragonrise_reforge.MODID, "r6_drone_down")));

    public static final RegistryObject<SoundEvent> M3A3_TOW_RAISE_1P = REGISTRY.register("m3a3_tow_raise_1p", () ->
        SoundEvent.createVariableRangeEvent(new ResourceLocation(Dragonrise_reforge.MODID, "m3a3_tow_raise_1p")));
    public static final RegistryObject<SoundEvent> M3A3_TOW_RAISE_3P = REGISTRY.register("m3a3_tow_raise_3p", () ->
        SoundEvent.createVariableRangeEvent(new ResourceLocation(Dragonrise_reforge.MODID, "m3a3_tow_raise_3p")));
    public static final RegistryObject<SoundEvent> M3A3_TOW_LOWER_1P = REGISTRY.register("m3a3_tow_lower_1p", () ->
        SoundEvent.createVariableRangeEvent(new ResourceLocation(Dragonrise_reforge.MODID, "m3a3_tow_lower_1p")));
    public static final RegistryObject<SoundEvent> M3A3_TOW_LOWER_3P = REGISTRY.register("m3a3_tow_lower_3p", () ->
        SoundEvent.createVariableRangeEvent(new ResourceLocation(Dragonrise_reforge.MODID, "m3a3_tow_lower_3p")));
        public static final RegistryObject<SoundEvent> IED = REGISTRY.register("ied", () ->
                SoundEvent.createVariableRangeEvent(new ResourceLocation(Dragonrise_reforge.MODID, "ied")));

    /** 载具音效（开火/装填/引擎等）。仅写 sounds.json 不会被注册进 ForgeRegistries.SOUND_EVENTS，
     *  1.20.1 里 Level.playSound 需要 Holder<SoundEvent>，未注册的事件会静默失败。 */
    private static final String[] VEHICLE_SOUNDS = {
        "2a42_fire_1p",
        "2a42_fire_3p",
        "2a42_fire_3p_far",
        "2a42_fire_3p_very_far",
        "9m113_fire_1p",
        "9m113_fire_3p",
        "9m113_fire_3p_far",
        "9m113_fire_3p_very_far",
        "auto_loader",
        "breech_reload_4s",
        "cannon_25mm_fire_1p",
        "cannon_25mm_fire_3p",
        "cannon_25mm_fire_3p_far",
        "cannon_25mm_fire_3p_very_far",
        "coax_reload_5s",
        "coax_reload_8s",
        "dshk12_7_fire_1p",
        "dshk12_7_fire_3p",
        "dshk12_7_fire_3p_far",
        "engine/bradley/exterior_throttle",
        "hj73c_fire_1p",
        "hj73c_fire_3p",
        "hmg_reload_5s",
        "kord_fire_3p",
        "kord_fire_3p_far",
        "kord_fire_3p_very_far",
        "m240_fire_1p",
        "m240_fire_3p",
        "m240_fire_3p_far",
        "m240_fire_3p_very_far",
        "m256_fire_1p",
        "m256_fire_3p",
        "m256_fire_3p_far",
        "m256_fire_3p_very_far",
        "m2_fire_1p",
        "m2_fire_3p",
        "m2_fire_3p_far",
        "m2_fire_3p_very_far",
        "m2hb_fire_1p",
        "m2hb_fire_3p",
        "m2hb_fire_3p_far",
        "m2hb_fire_3p_very_far",
        "manual_reload_5s",
        "milan_f1_fire_1p",
        "milan_f1_fire_3p",
        "missile_delay_sbw_bmp_2_missile_fire_1p_fire1p",
        "missile_delay_sbw_bmp_2_missile_fire_3p_fire3p",
        "nsvt_fire_1p",
        "pkt_fire_1p",
        "pkt_fire_3p",
        "pkt_fire_3p_far",
        "pkt_fire_3p_very_far",
        "plane_start1",
        "qjt_fire_1p",
        "qjt_fire_3p",
        "qjt_fire_3p_far",
        "qjt_fire_3p_very_far",
        "ru_hmg_reload_8s",
        "tow_fire_1p",
        "tow_fire_3p",
        "zbd04a_100mm_cannon_fire_1p",
        "zbd04a_100mm_cannon_fire_3p",
        "zbd04a_100mm_cannon_fire_3p_far",
        "zbd04a_100mm_cannon_fire_3p_very_far",
        "zpt98_fire_1p",
        "zpt98_fire_3p",
        "zpt98_fire_3p_far",
        "zpt98_fire_3p_very_far",
        "zpt99_fire_1p",
        "zpt99_fire_3p",
        "zpt99_fire_3p_far",
        "zpt99_fire_3p_very_far",
        "change_weapon",
        "cyborg_tank_engine",
        "cyborg_tank_fire_1p",
        "cyborg_tank_fire_3p",
        "cyborg_tank_fire_3p_far",
        "cyborg_tank_fire_3p_very_far",
        "cyborg_tank_fire_coax",
        "cyborg_tank_fire_coax_far",
        "cyborg_tank_fire_station",
        "cyborg_tank_fire_station_far",
        "cyborg_tank_reload",
        "fire_sound_30mm",
        "fire_sound_57mm",
        "fire_sound_57mm_far",
        "hand_reload3s",
        "hand_reload5s",
        "jet_engine",
        "jet_engine_start",
        "m1a2_engine",
        "m1a2_fire_1p",
        "m1a2_fire_3p",
        "m1a2_fire_3p_far",
        "engine_damage",
        "gas_turbine_engine",
        "gearbox_shift",
        "m1a2_reload",
        "m2a3_engine_loop",
        "mgfire1",
        "mgfire11",
        "plane_loop",
        "t80_engine",
        "t80_fire_1p",
        "t80_fire_3p",
        "t80_fire_3p_far",
        "t80_reload",
        "tank_engine_high",
        "tank_engine_loop3",
        "track_roll",
        "type100_engine",
        "us_105_shoot",
        "us_37_shoot",
        "us_76_shoot",
        "vehicle_engine_start",
        "wheel_engine_3057",
        "wheel_loop1",
        "zbd04a_100mm_fire_1p",
        "zbd04a_100mm_fire_3p",
        "zbd04a_100mm_fire_3p_far",
        "zbd04a_100mm_reload",
        "zbd04a_30mm_fire_1p",
        "zbd04a_30mm_fire_3p",
        "zbd04a_30mm_fire_3p_far",
        "ztz59_fire_1p",
        "ztz59_fire_3p_far",
        "ztz99a_engine",
        "ztz99a_reload"
    };

    static {
        for (String soundName : VEHICLE_SOUNDS) {
            REGISTRY.register(soundName, () ->
                SoundEvent.createVariableRangeEvent(new ResourceLocation(Dragonrise_reforge.MODID, soundName)));
        }
    }
}
