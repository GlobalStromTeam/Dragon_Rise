package com.redabysslucia.dragonrise_reforge.client.audio;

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
import java.util.concurrent.ConcurrentHashMap;

/**
 * 从载具数据包（{@code data/<ns>/sbw/vehicles/*.json}）读「转速 → 音高」参数，覆盖 {@link VehicleAudioSpec} 的默认值。
 *
 * <p>接口（放在载具 JSON 顶层，与 {@code EngineInfo} 同级）：
 * <pre>
 *   "EngineAudio": {
 *     "idle_rpm": 1000,          // 可选，怠速转速
 *     "max_rpm": 3000,           // 可选，红线转速
 *     "forward_gears": 6,        // 可选，前进挡数
 *     "reverse_gears": 1,        // 可选，倒挡数
 *     "pitch_idle": 0.8,         // 可选，怠速音高
 *     "pitch_max": 2.0,          // 可选，红线音高
 *     "throttle_rpm_boost": 300, // 可选，停车轰油能抬起的转速
 *     "shift_down_rpm": 1500,    // 可选，换挡落点基准（2 挡落在这里）
 *     "shift_down_rpm_step": 225,// 可选，每升一挡落点抬高多少
 *     "steer_droop": 0.35,       // 可选，满舵吃掉多少红线区间（0 = 转向不影响转速）
 *     "steer_speed_floor": 0.25, // 可选，怠速时的转向速度倍率（1 = 转速不影响转向）
 *     "sound": "dragonrise_reforge:tank_engine_high"   // 可选，引擎循环音事件
 *   }
 * </pre>
 * 全部可选：缺项沿用该传动类型的默认值（履带 1000~3000/6 前 1 倒，轮式 800~4000/5 前 1 倒）。
 * 顶速基准永远取载具自己的 {@code EngineInfo.MaxForwardSpeedRate}，不在这里配。
 */
@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID)
public final class VehicleAudioSpecLoader extends SimpleJsonResourceReloadListener {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().setLenient().create();
    private static final String DIRECTORY = "sbw/vehicles";
    private static final String LOG_TAG = "[DR-AUDIO]";

    private static final Map<ResourceLocation, VehicleAudioSpec> SPECS = new ConcurrentHashMap<>();
    /** 齿比表（可选，长度 = 前进挡数；缺省按 forward_gears 生成等比） */
    private static final Map<ResourceLocation, float[]> RATIOS = new ConcurrentHashMap<>();
    /** 每挡速度/转速表（可选，长度就是挡数；优先于 ratios 与 forward_gears） */
    private static final Map<ResourceLocation, com.redabysslucia.dragonrise_reforge.util.VehicleGearTable.Entry[]> GEARS =
            new ConcurrentHashMap<>();
    /** 整体红线（可选，EngineAudio.max_rpm） */
    private static final Map<ResourceLocation, Float> HARD_MAX_RPM = new ConcurrentHashMap<>();
    private static volatile int revision;
    private static volatile int customCount;

    public VehicleAudioSpecLoader() {
        super(GSON, DIRECTORY);
    }

    /**
     * 服务端也加载一份：转向速度倍率参与物理，两端必须拿到同一套参数
     * （客户端那份由 {@code ClientEventHandler#registerReloadListeners} 注册）。
     */
    @SubscribeEvent
    public static void onAddReloadListener(AddReloadListenerEvent event) {
        event.addListener(new VehicleAudioSpecLoader());
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> data, ResourceManager resourceManager,
                         ProfilerFiller profiler) {
        Map<ResourceLocation, VehicleAudioSpec> parsed = new HashMap<>();
        Map<ResourceLocation, float[]> parsedRatios = new HashMap<>();
        Map<ResourceLocation, com.redabysslucia.dragonrise_reforge.util.VehicleGearTable.Entry[]> parsedGears = new HashMap<>();
        Map<ResourceLocation, Float> parsedHardMax = new HashMap<>();
        int invalid = 0;

        for (Map.Entry<ResourceLocation, JsonElement> entry : data.entrySet()) {
            JsonElement element = entry.getValue();
            if (element == null || !element.isJsonObject()) {
                continue;
            }
            JsonObject json = element.getAsJsonObject();
            JsonObject block = asObject(json, "EngineAudio", "engine_audio");
            if (block == null) {
                continue;
            }

            ResourceLocation id = vehicleId(json, entry.getKey());
            try {
                VehicleAudioSpec spec = parse(json, block);
                parsed.put(id, spec);
                float[] ratios = parseRatios(block, spec.forwardGears());
                if (ratios != null) {
                    parsedRatios.put(id, ratios);
                }
                var gears = parseGears(block);
                if (gears != null) {
                    parsedGears.put(id, gears);
                    float hardMax = number(block, 0f, "max_rpm", "MaxRpm", "maxRpm");
                    if (hardMax > 100f) {
                        parsedHardMax.put(id, hardMax);
                    }
                }
            } catch (RuntimeException ex) {
                invalid++;
                LOGGER.warn("{} 载具 {} 的 EngineAudio 配置无效，回退该传动类型的默认参数：{}",
                        LOG_TAG, id, ex.getMessage());
            }
        }

        SPECS.clear();
        SPECS.putAll(parsed);
        RATIOS.clear();
        RATIOS.putAll(parsedRatios);
        GEARS.clear();
        GEARS.putAll(parsedGears);
        HARD_MAX_RPM.clear();
        HARD_MAX_RPM.putAll(parsedHardMax);
        customCount = parsed.size();
        revision++;

        LOGGER.info("{} 引擎音参数：{} 辆自定义，其余走默认（履带 {} 转 / {} 前 {} 倒，轮式 {} 转 / {} 前 {} 倒）{}",
                LOG_TAG, customCount,
                (int) VehicleAudioSpec.TRACK.idleRpm(), VehicleAudioSpec.TRACK.forwardGears(), VehicleAudioSpec.TRACK.reverseGears(),
                (int) VehicleAudioSpec.WHEEL.idleRpm(), VehicleAudioSpec.WHEEL.forwardGears(), VehicleAudioSpec.WHEEL.reverseGears(),
                invalid > 0 ? "（" + invalid + " 份无效已回退）" : "");
    }

    // ------------------------------------------------------------------ 查询

    public static VehicleAudioSpec find(ResourceLocation vehicleId) {
        return vehicleId == null ? null : SPECS.get(vehicleId);
    }

    /** 载具自定义齿比（JSON 的 {@code EngineAudio.ratios}）；没写返回 {@code null}。 */
    public static float[] ratios(ResourceLocation vehicleId) {
        return vehicleId == null ? null : RATIOS.get(vehicleId);
    }

    /** 载具自定义每挡速度/转速表（JSON 的 {@code EngineAudio.gears}）；没写返回 {@code null}。 */
    public static com.redabysslucia.dragonrise_reforge.util.VehicleGearTable.Entry[] gearTable(ResourceLocation vehicleId) {
        return vehicleId == null ? null : GEARS.get(vehicleId);
    }

    /** 整体红线（JSON 的 {@code EngineAudio.max_rpm}，与 gears 同级）；没写返回 {@code null}。 */
    public static Float hardMaxRpm(ResourceLocation vehicleId) {
        return vehicleId == null ? null : HARD_MAX_RPM.get(vehicleId);
    }

    public static int revision() {
        return revision;
    }

    public static int customCount() {
        return customCount;
    }

    public static void clear() {
        SPECS.clear();
        RATIOS.clear();
        GEARS.clear();
        HARD_MAX_RPM.clear();
        customCount = 0;
        revision++;
    }

    /**
     * 解析 {@code ratios} 数组：只取前 {@code forwardGears} 个正数，长度不足或非法返回 {@code null}
     * （让调用方走等比兜底）。
     */
    /**
     * 解析 {@code gears} 数组：每项 {@code { "top_speed": 12.6, "max_rpm": 6300 }}。
     * 至少要有 1 项，否则返回 {@code null} 走兜底。
     */
    private static com.redabysslucia.dragonrise_reforge.util.VehicleGearTable.Entry[] parseGears(JsonObject block) {
        JsonElement element = getAny(block, "gears", "Gears", "gear_table", "GearTable");
        if (element == null || !element.isJsonArray()) {
            return null;
        }
        java.util.List<com.redabysslucia.dragonrise_reforge.util.VehicleGearTable.Entry> list = new java.util.ArrayList<>();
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
                list.add(new com.redabysslucia.dragonrise_reforge.util.VehicleGearTable.Entry(
                        topSpeed, shiftRpm, torque, rpmRate));
            }
        }
        if (list.isEmpty()) {
            LOGGER.warn("{} EngineAudio.gears 没有有效挡位，改用兜底表", LOG_TAG);
            return null;
        }
        return list.toArray(new com.redabysslucia.dragonrise_reforge.util.VehicleGearTable.Entry[0]);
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

    private static VehicleAudioSpec parse(JsonObject vehicleJson, JsonObject block) {
        VehicleAudioSpec base = defaultFor(vehicleJson);
        return new VehicleAudioSpec(
                number(block, base.idleRpm(), "idle_rpm", "IdleRpm", "idleRpm"),
                number(block, base.maxRpm(), "max_rpm", "MaxRpm", "maxRpm"),
                integer(block, base.forwardGears(), "forward_gears", "ForwardGears", "forwardGears"),
                integer(block, base.reverseGears(), "reverse_gears", "ReverseGears", "reverseGears"),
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
    private static VehicleAudioSpec defaultFor(JsonObject vehicleJson) {
        JsonElement type = getAny(vehicleJson, "EngineType", "engine_type");
        if (type != null && type.isJsonPrimitive() && type.getAsJsonPrimitive().isString()) {
            String value = type.getAsString();
            if (value != null && value.equalsIgnoreCase("TRACK")) {
                return VehicleAudioSpec.TRACK;
            }
            if (value != null && (value.equalsIgnoreCase("WHEEL") || value.equalsIgnoreCase("WHEELCHAIR"))) {
                return VehicleAudioSpec.WHEEL;
            }
        }
        return VehicleAudioSpec.TRACK;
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
