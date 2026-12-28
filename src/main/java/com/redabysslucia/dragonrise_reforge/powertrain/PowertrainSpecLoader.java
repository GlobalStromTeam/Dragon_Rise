package com.redabysslucia.dragonrise_reforge.powertrain;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;

import java.util.HashMap;
import java.util.Map;

/**
 * 从载具数据包（{@code data/<ns>/sbw/vehicles/*.json}）读取发动机、变速箱和声音参数，覆盖 {@link PowertrainSpec} 的默认值。
 *
 * <p>SBW 0.8.10 在载具 {@code EngineInfo} 对象中加入以下可选字段：
 * <pre>
 *   "EngineAudio": {
 *     "idle_rpm": 1000,          // 可选，怠速转速
 *     "max_rpm": 3000,           // 可选，红线转速
 *     "forward_gears": 6,        // 可选，前进挡数
 *     "reverse_gears": 1,        // 可选，倒挡数
 *     "pitch_idle": 0.8,         // 可选，怠速音高
 *     "pitch_max": 2.0,          // 可选，红线音高
 *     "throttle_rpm_boost": 300, // 可选，带挡时的油门补偿基准
 *     "shift_down_rpm": 1500,    // 可选，保留旧参数，实际转速按挡位表计算
 *     "shift_down_rpm_step": 225,// 可选，旧落点步长，保留协议兼容
 *     "steer_droop": 0.35,       // 可选，满舵吃掉多少红线区间（0 = 转向不影响转速）
 *     "steer_speed_floor": 0.25, // 可选，显示转向负载时的归一化下限
 *     "sound": "dragonrise_reforge:tank_engine_high"   // 可选，引擎循环音事件
 *   }
 * </pre>
 * 全部可选：缺项沿用该传动类型的默认值（履带 1000~3000/6 前 1 倒，轮式 800~7000/5 前 1 倒）。
 * 地面极速由 EngineInfo 的 MaxForwardSpeed 和 MaxReverseSpeed 定义，单位为米/秒。
 */
@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID)
public final class PowertrainSpecLoader extends SimpleJsonResourceReloadListener {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().setLenient().create();
    private static final String DIRECTORY = "sbw/vehicles";
    private static final String LOG_TAG = "[DR-POWERTRAIN]";

    public record Profile(PowertrainSpec spec, VehicleGearTable.Entry[] forward,
                          VehicleGearTable.Entry[] reverse, float[] ratios) {}

    private static volatile Map<ResourceLocation, Profile> profiles = Map.of();
    private static volatile int revision;

    public PowertrainSpecLoader() {
        super(GSON, DIRECTORY);
    }

    @SubscribeEvent
    public static void onAddReloadListener(AddReloadListenerEvent event) {
        event.addListener(new PowertrainSpecLoader());
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> data, ResourceManager resourceManager,
                         ProfilerFiller profiler) {
        Map<ResourceLocation, Profile> parsed = new HashMap<>();
        int invalid = 0;

        for (Map.Entry<ResourceLocation, JsonElement> entry : data.entrySet()) {
            JsonElement element = entry.getValue();
            if (element == null || !element.isJsonObject()) {
                continue;
            }
            JsonObject json = element.getAsJsonObject();
            JsonObject block = engineAudio(json);
            if (block == null) {
                continue;
            }

            ResourceLocation id = vehicleId(json, entry.getKey());
            try {
                var forward = parseGears(block, false);
                var reverse = parseGears(block, true);
                PowertrainSpec spec = parse(json, block, forward, reverse);
                parsed.put(id, new Profile(spec, forward, reverse, parseRatios(block, spec.forwardGears())));
            } catch (RuntimeException ex) {
                invalid++;
                LOGGER.warn("{} 载具 {} 的 EngineAudio 配置无效，回退该传动类型的默认参数：{}",
                        LOG_TAG, id, ex.getMessage());
            }
        }

        replaceAll(parsed);
        LOGGER.info("{} 载具动力配置已加载，自定义 {} 辆，无效 {} 份", LOG_TAG, parsed.size(), invalid);
    }

    public static Map<ResourceLocation, Profile> snapshot() {
        return profiles;
    }

    public static void replaceAll(Map<ResourceLocation, Profile> next) {
        profiles = Map.copyOf(next);
        revision++;
    }

    public static PowertrainSpec find(ResourceLocation id) {
        Profile profile = profiles.get(id);
        return profile == null ? null : profile.spec();
    }

    public static float[] ratios(ResourceLocation id) {
        Profile profile = profiles.get(id);
        return profile == null ? null : profile.ratios();
    }

    public static VehicleGearTable.Entry[] gearTable(ResourceLocation id, boolean reverse) {
        Profile profile = profiles.get(id);
        return profile == null ? null : reverse ? profile.reverse() : profile.forward();
    }

    public static int revision() {
        return revision;
    }

    public static int customCount() {
        return profiles.size();
    }

    private static VehicleGearTable.Entry[] parseGears(JsonObject block, boolean reverse) {
        JsonElement element = reverse ? getAny(block, "reverse_gear_table", "ReverseGearTable")
                : getAny(block, "gears", "Gears", "gear_table", "GearTable");
        if (element == null || !element.isJsonArray()) {
            return null;
        }
        java.util.List<VehicleGearTable.Entry> list = new java.util.ArrayList<>();
        for (JsonElement item : element.getAsJsonArray()) {
            if (item == null || !item.isJsonObject()) {
                continue;
            }
            JsonObject gear = item.getAsJsonObject();
            float topSpeed = number(gear, 0f, "top_speed", "TopSpeed", "topSpeed", "speed");
            // shift_rpm = 最佳换挡转速；max_rpm 作为旧别名兼容
            float shiftRpm = number(gear, 0f, "shift_rpm", "ShiftRpm", "shiftRpm", "max_rpm", "MaxRpm", "rpm");
            // 0 = 未填，交给 VehicleGearTable 按 shift_rpm/top_speed 的比例推导
            float rawTorque = number(gear, 0f, "torque", "Torque");
            float torque = rawTorque > 0f ? Math.max(0.1f, Math.min(3.0f, rawTorque)) : 0f;
            float rpmRate = Math.max(0.1f, Math.min(3.0f, number(gear, 1.0f, "rpm_rate", "RpmRate", "rpmRate")));
            if (topSpeed > 0.5f && shiftRpm > 100f) {
                if (!list.isEmpty() && topSpeed <= list.get(list.size() - 1).topSpeed()) {
                    throw new IllegalArgumentException("各挡 top_speed 必须递增");
                }
                list.add(new VehicleGearTable.Entry(
                        topSpeed, shiftRpm, torque, rpmRate));
            }
        }
        if (list.isEmpty()) {
            LOGGER.warn("{} EngineAudio.gears 没有有效挡位，改用兜底表", LOG_TAG);
            return null;
        }
        return list.toArray(new VehicleGearTable.Entry[0]);
    }

    private static float[] parseRatios(JsonObject block, int forwardGears) {
        JsonElement element = getAny(block, "ratios", "Ratios", "gear_ratios", "GearRatios");
        if (element == null || !element.isJsonArray()) {
            return null;
        }
        int gears = Math.max(1, forwardGears);
        float[] raw = new float[element.getAsJsonArray().size()];
        int count = 0;
        for (JsonElement item : element.getAsJsonArray()) {
            if (item != null && item.isJsonPrimitive() && item.getAsJsonPrimitive().isNumber()) {
                float value = Math.abs(item.getAsFloat());
                if (Float.isFinite(value) && value > 0.05f) {
                    raw[count++] = value;
                }
            }
        }
        if (count < gears) {
            LOGGER.warn("{} EngineAudio.ratios 只有 {} 个有效值，少于前进挡数 {}，改用等比兜底", LOG_TAG, count, gears);
            return null;
        }
        return java.util.Arrays.copyOf(raw, gears);
    }

    // ------------------------------------------------------------------ 解析

    private static PowertrainSpec parse(JsonObject vehicleJson, JsonObject block,
                                          VehicleGearTable.Entry[] forward, VehicleGearTable.Entry[] reverse) {
        PowertrainSpec base = defaultFor(vehicleJson);
        return new PowertrainSpec(
                number(block, base.idleRpm(), "idle_rpm", "IdleRpm", "idleRpm"),
                number(block, base.maxRpm(), "max_rpm", "MaxRpm", "maxRpm"),
                forward != null ? forward.length : integer(block, base.forwardGears(), "forward_gears", "ForwardGears", "forwardGears"),
                reverse != null ? reverse.length : integer(block, base.reverseGears(), "reverse_gears", "ReverseGears", "reverseGears"),
                number(block, base.pitchIdle(), "pitch_idle", "PitchIdle", "pitchIdle"),
                number(block, base.pitchMax(), "pitch_max", "PitchMax", "pitchMax"),
                number(block, base.throttleRpmBoost(), "throttle_rpm_boost", "ThrottleRpmBoost", "throttleRpmBoost"),
                number(block, base.shiftDownRpm(), "shift_down_rpm", "ShiftDownRpm", "shiftDownRpm"),
                number(block, base.shiftDownRpmStep(), "shift_down_rpm_step", "ShiftDownRpmStep", "shiftDownRpmStep"),
                number(block, base.steerDroop(), "steer_droop", "SteerDroop", "steerDroop"),
                number(block, base.steerSpeedFloor(), "steer_speed_floor", "SteerSpeedFloor", "steerSpeedFloor"),
                text(block, base.sound(), "sound", "Sound"));
    }

    /** 该载具 JSON 的传动类型默认值。 */
    private static PowertrainSpec defaultFor(JsonObject vehicleJson) {
        JsonElement type = getAny(vehicleJson, "EngineType", "engine_type");
        if (type != null && type.isJsonPrimitive() && type.getAsJsonPrimitive().isString()) {
            String value = type.getAsString();
            if (value != null && value.equalsIgnoreCase("TRACK")) {
                return PowertrainSpec.TRACK;
            }
            if (value != null && (value.equalsIgnoreCase("WHEEL") || value.equalsIgnoreCase("WHEELCHAIR"))) {
                return PowertrainSpec.WHEEL;
            }
        }
        return PowertrainSpec.TRACK;
    }

    private static ResourceLocation vehicleId(JsonObject json, ResourceLocation fallback) {
        JsonElement idElement = getAny(json, "ID", "id");
        if (idElement != null && idElement.isJsonPrimitive() && idElement.getAsJsonPrimitive().isString()) {
            ResourceLocation parsed = ResourceLocation.tryParse(idElement.getAsString());
            if (parsed != null) {
                return parsed;
            }
        }
        return fallback;
    }

    /** SBW 0.8.10 严格校验载具根字段。旧版数据只作为回退，两份配置不做逐字段合并。 */
    private static JsonObject engineAudio(JsonObject vehicle) {
        var info = asObject(vehicle, "EngineInfo", "engine_info");
        var nested = info == null ? null : asObject(info, "EngineAudio", "engine_audio");
        return nested != null ? nested : asObject(vehicle, "EngineAudio", "engine_audio");
    }

    private static JsonObject asObject(JsonObject parent, String... names) {
        JsonElement element = getAny(parent, names);
        return element != null && element.isJsonObject() ? element.getAsJsonObject() : null;
    }

    private static float number(JsonObject parent, float fallback, String... names) {
        JsonElement element = getAny(parent, names);
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            return fallback;
        }
        float value = element.getAsFloat();
        return Float.isFinite(value) ? value : fallback;
    }

    private static int integer(JsonObject parent, int fallback, String... names) {
        JsonElement element = getAny(parent, names);
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            return fallback;
        }
        return element.getAsInt();
    }

    private static String text(JsonObject parent, String fallback, String... names) {
        JsonElement element = getAny(parent, names);
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            return fallback;
        }
        String value = element.getAsString();
        return value == null || value.isBlank() ? fallback : value;
    }

    private static JsonElement getAny(JsonObject parent, String... names) {
        for (String name : names) {
            JsonElement element = parent.get(name);
            if (element != null && !element.isJsonNull()) {
                return element;
            }
        }
        return null;
    }
}
