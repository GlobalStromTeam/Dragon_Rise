package com.redabysslucia.dragonrise_reforge.init;

import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModSounds {
    public static final DeferredRegister<SoundEvent> REGISTRY = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, Dragonrise_reforge.MODID);

    static {
        for (String name : new String[]{
                "missile_delay_sbw_bmp_2_missile_fire_1p_fire1p",
                "missile_delay_sbw_bmp_2_missile_fire_3p_fire3p",
                "engine/bradley/exterior_start",
                "engine/bradley/exterior_stop",
                "engine/bradley/exterior_idle",
                "engine/bradley/exterior_throttle"
        }) {
            REGISTRY.register(name, () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(Dragonrise_reforge.MODID, name)));
        }
    }

    public static final RegistryObject<SoundEvent> TOOL_GUN_SELECT = REGISTRY.register("tool_gun.select", () ->
            SoundEvent.createVariableRangeEvent(new ResourceLocation(Dragonrise_reforge.MODID, "tool_gun.select")));
    public static final RegistryObject<SoundEvent> TOOL_GUN_COPY = REGISTRY.register("tool_gun.copy", () ->
            SoundEvent.createVariableRangeEvent(new ResourceLocation(Dragonrise_reforge.MODID, "tool_gun.copy")));
    public static final RegistryObject<SoundEvent> TOOL_GUN_PASTE = REGISTRY.register("tool_gun.paste", () ->
            SoundEvent.createVariableRangeEvent(new ResourceLocation(Dragonrise_reforge.MODID, "tool_gun.paste")));

    public static final RegistryObject<SoundEvent> PTSD_UNLOCK = REGISTRY.register("ptsd_unlock", () ->
        SoundEvent.createVariableRangeEvent(new ResourceLocation(Dragonrise_reforge.MODID, "ptsd_unlock")));

    public record CivilianVoice(RegistryObject<SoundEvent> help, RegistryObject<SoundEvent> hurt,
                                RegistryObject<SoundEvent> scream, RegistryObject<SoundEvent> startle) {
        private CivilianVoice(String id) {
            this(cue(id, "help"), cue(id, "hurt"), cue(id, "scream"), cue(id, "startle"));
        }

        private static RegistryObject<SoundEvent> cue(String voice, String action) {
            String key = "civilian." + voice + "." + action;
            return REGISTRY.register(key, () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(Dragonrise_reforge.MODID, key)));
        }
    }

    private static final CivilianVoice[] MALE = { new CivilianVoice("male_1"), new CivilianVoice("male_2") };
    private static final CivilianVoice[] FEMALE = { new CivilianVoice("female_1"), new CivilianVoice("female_2") };

    public static CivilianVoice civilian(boolean female, int variant) {
        return (female ? FEMALE : MALE)[variant - 1];
    }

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
        "milan_f1_fire_1p",
        "milan_f1_fire_3p",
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
