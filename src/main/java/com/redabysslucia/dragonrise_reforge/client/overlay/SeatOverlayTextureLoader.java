package com.redabysslucia.dragonrise_reforge.client.overlay;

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
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;

import java.util.BitSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 座位级 HUD 覆盖贴图加载器：把 {@link VehicleBackgroundOverlay} 从硬编码改成<b>数据包驱动</b>。
 *
 * <p>字段位置：载具数据包（{@code data/<ns>/sbw/vehicles/*.json}）的 {@code Seats} 数组，
 * 每个座位对象里插一个字符串字段（和 {@code Transform} / {@code Weapons} 同级）：</p>
 * <pre>
 *   "Seats": [
 *     {
 *       "HidePassenger": true,
 *       "CameraPos": { ... },
 *       "OverlayTexture": "dragonrise_reforge:textures/overlay/vehicle/hud/normalcroos1.png",
 *       "Transform": "Turret",
 *       "Position": [0.0, -1.010193, 1.811999],
 *       "Weapons": ["Cannon", "MachineGun"],
 *       "CanRotateHead": false,
 *       "MinPitch": -5,
 *       "MaxPitch": 25,
 *       "Sensitivity": [0.42, 0.7, 0.9],
 *       "HasThermalImaging": true,
 *       "HasNightVision": true
 *     }
 *   ]
 * </pre>
 *
 * <p>取值三种写法：</p>
 * <ul>
 *   <li>完整 ResourceLocation：{@code "ns:textures/overlay/vehicle/hud/xxx.png"}（推荐，批量脚本写的就是这种）</li>
 *   <li>只写文件名：{@code "normalcroos1"} / {@code "normalcroos1.png"} —— 自动补成
 *       {@code dragonrise_reforge:textures/overlay/vehicle/hud/normalcroos1.png"}</li>
 *   <li>{@code ""} / {@code "none"} / {@code "off"} / {@code "false"} —— <b>显式关闭</b>该座位的覆盖贴图
 *       （写出来是为了让"这个座位故意不要叠层"一眼可见；不写字段效果一样，都是没有叠层）</li>
 * </ul>
 *
 * <p><b>没有默认规则</b>：只有写了 {@code OverlayTexture} 的座位才会显示叠层，新载具必须手填字段，
 * 不填 = 没有。常用两张：{@code normalcroos1.png}（第 1 武器位圆镜）、{@code testcroos2.png}（第 2 武器位观察窗）。</p>
 *
 * <p>飞行载具默认不配置该字段；如果飞行载具的某个座位显式写了 {@code OverlayTexture}，
 * 同样会正常显示。</p>
 *
 * <p>数据在哪一侧：{@code data/} 属于<b>服务端</b>资源包，客户端资源管理器只看 {@code assets/}，
 * 所以这里按卓越前线 {@code DataLoader} 的做法注册在服务端资源重载上，再用
 * {@code SeatOverlaySyncMessage} 把"载具 → 座位 → 贴图"表同步给客户端
 * （进服 / {@code /reload} 时由 {@link OnDatapackSyncEvent} 触发）。这样服务端数据包改了就能热生效。</p>
 *
 * <p>未知字段不会影响卓越前线的反序列化：SBW 的 {@code DataLoader.JSON} 开了
 * {@code ignoreUnknownKeys = true}（与顶层 {@code EngineAudio} 同一条通路）。</p>
 */
@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID)
public final class SeatOverlayTextureLoader extends SimpleJsonResourceReloadListener {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().setLenient().create();
    private static final String DIRECTORY = "sbw/vehicles";
    private static final String LOG_TAG = "[DR-SEAT-HUD]";

    /** 座位字段名（第一个为准，其余是兼容写法） */
    private static final String[] FIELD_ALIASES = {
            "OverlayTexture", "overlay_texture", "OverlayTex", "BackgroundOverlay", "Overlay"
    };

    /** 只写文件名时补全用的目录 */
    private static final String HUD_DIR = "textures/overlay/vehicle/hud/";

    /** 显式关闭的标记值（大小写不敏感） */
    private static final String[] DISABLED_MARKERS = {"", "none", "off", "false", "null", "-"};

    /** 载具 ID → （座位号 → 贴图 ResourceLocation 字符串；空串 = 显式关闭） */
    private static final Map<ResourceLocation, Map<Integer, String>> RAW = new ConcurrentHashMap<>();

    // 只在服务端重载时构造。夜视独立于 HUD 贴图，飞机等没有叠层的座位也可配置。
    private static volatile Map<ResourceLocation, BitSet> nightVision = Map.of();

    private static volatile int revision;
    private static volatile int configuredVehicles;
    private static volatile int configuredSeats;

    public SeatOverlayTextureLoader() {
        super(GSON, DIRECTORY);
    }

    // ------------------------------------------------------------------ 加载

    /** 服务端资源重载（data/ 在这里）：进游戏、{@code /reload} 都会走到 */
    @SubscribeEvent
    public static void onAddReloadListener(AddReloadListenerEvent event) {
        event.addListener(new SeatOverlayTextureLoader());
    }

    /** 数据包重载 / 玩家进服之后把表推给客户端 */
    @SubscribeEvent
    public static void onDatapackSync(OnDatapackSyncEvent event) {
        var message = new com.redabysslucia.dragonrise_reforge.network.message.SeatOverlaySyncMessage(
                snapshot(), nightVision);
        var target = event.getPlayer();
        if (target != null) {
            com.redabysslucia.dragonrise_reforge.network.ModNetwork.PACKET_HANDLER.send(
                    net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> target),
                    message);
        } else {
            com.redabysslucia.dragonrise_reforge.network.ModNetwork.PACKET_HANDLER.send(
                    net.minecraftforge.network.PacketDistributor.ALL.noArg(),
                    message);
        }
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> data, ResourceManager resourceManager,
                         ProfilerFiller profiler) {
        Map<ResourceLocation, Map<Integer, String>> parsed = new HashMap<>();
        Map<ResourceLocation, BitSet> equipped = new HashMap<>();
        int seats = 0;
        int invalid = 0;

        for (Map.Entry<ResourceLocation, JsonElement> entry : data.entrySet()) {
            JsonElement element = entry.getValue();
            if (element == null || !element.isJsonObject()) {
                continue;
            }
            JsonObject json = element.getAsJsonObject();
            // Seats 可能是数组（多座位），也可能是单个对象（单人载具，如 j20 / spg9 / zu23）
            java.util.List<JsonObject> seatArray = seatsOf(json);
            if (seatArray == null) {
                continue;
            }

            // 卓越前线的载具数据以「文件路径」为键，实体注册名与之对应，所以主键必须用文件 ID；
            // JSON 里的 ID 字段只当别名（有文件与文件名不一致：brdm2→cv90、mi24p→mi24v）。
            ResourceLocation fileId = entry.getKey();
            ResourceLocation idField = vehicleId(json, fileId);

            Map<Integer, String> perSeat = new HashMap<>();
            int index = 0;
            for (JsonObject seatObject : seatArray) {
                int seatIndex = index++;
                if (seatObject == null) {
                    continue;
                }
                JsonElement vision = seatObject.get("HasNightVision");
                if (vision != null && Dragonrise_reforge.MODID.equals(fileId.getNamespace())) {
                    if (!vision.isJsonPrimitive() || !vision.getAsJsonPrimitive().isBoolean()) {
                        LOGGER.warn("{} {} Seats[{}].HasNightVision 必须为布尔值，已关闭", LOG_TAG, fileId, seatIndex);
                    } else if (vision.getAsBoolean()) {
                        equipped.computeIfAbsent(fileId, key -> new BitSet()).set(seatIndex);
                    }
                }
                String raw = text(seatObject, FIELD_ALIASES);
                if (raw == null) {
                    continue;
                }
                String resolved = resolveValue(raw);
                if (resolved == null) {
                    invalid++;
                    LOGGER.warn("{} 载具 {} 座位 {} 的 OverlayTexture 取值无法解析：{}",
                            LOG_TAG, fileId, seatIndex, raw);
                    continue;
                }
                perSeat.put(seatIndex, resolved);
                seats++;
            }

            if (perSeat.isEmpty()) {
                continue;
            }
            parsed.put(fileId, perSeat);
            if (!idField.equals(fileId)) {
                parsed.putIfAbsent(idField, perSeat);
            }
        }

        RAW.clear();
        RAW.putAll(parsed);
        nightVision = Map.copyOf(equipped);
        LOGGER.info("{} 载具夜视：{} 辆载具 / {} 个座位", LOG_TAG, equipped.size(),
                equipped.values().stream().mapToInt(BitSet::cardinality).sum());
        configuredVehicles = parsed.size();
        configuredSeats = seats;
        revision++;

        LOGGER.info("{} 座位 HUD 覆盖：{} 辆载具 / {} 个座位由数据包指定{}",
                LOG_TAG, configuredVehicles, configuredSeats,
                invalid > 0 ? "（" + invalid + " 条无效已跳过）" : "");
    }

    // ------------------------------------------------------------------ 查询

    /** 该载具该座位是否在数据包里显式写了 {@code OverlayTexture}（含显式关闭）。 */
    public static boolean isConfigured(ResourceLocation vehicleId, int seat) {
        if (vehicleId == null || seat < 0) {
            return false;
        }
        Map<Integer, String> perSeat = RAW.get(vehicleId);
        return perSeat != null && perSeat.containsKey(seat);
    }

    /**
     * 数据包里给该座位指定的覆盖贴图；{@code null} = 显式关闭 / 没有配置。
     * 调用前先用 {@link #isConfigured} 区分"没配置"（继续走默认规则）和"配置为空"（不显示）。
     */
    public static ResourceLocation texture(ResourceLocation vehicleId, int seat) {
        if (vehicleId == null || seat < 0) {
            return null;
        }
        Map<Integer, String> perSeat = RAW.get(vehicleId);
        if (perSeat == null) {
            return null;
        }
        String raw = perSeat.get(seat);
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        return ResourceLocation.tryParse(raw);
    }

    /** 供网络同步用的快照（深拷贝一份，避免并发改到正在编码的表）。 */
    public static Map<ResourceLocation, Map<Integer, String>> snapshot() {
        Map<ResourceLocation, Map<Integer, String>> copy = new LinkedHashMap<>();
        RAW.forEach((id, perSeat) -> copy.put(id, new HashMap<>(perSeat)));
        return copy;
    }

    /** 客户端收到同步包后整体替换。 */
    public static void replaceAll(Map<ResourceLocation, Map<Integer, String>> table) {
        RAW.clear();
        if (table != null) {
            table.forEach((id, perSeat) -> {
                if (id != null && perSeat != null) {
                    RAW.put(id, new HashMap<>(perSeat));
                }
            });
        }
        configuredVehicles = RAW.size();
        configuredSeats = RAW.values().stream().mapToInt(Map::size).sum();
        revision++;
        LOGGER.info("{} 客户端收到座位 HUD 覆盖表：{} 辆载具 / {} 个座位",
                LOG_TAG, configuredVehicles, configuredSeats);
    }

    public static int revision() {
        return revision;
    }

    public static int configuredVehicles() {
        return configuredVehicles;
    }

    public static int configuredSeats() {
        return configuredSeats;
    }

    public static void clear() {
        RAW.clear();
        nightVision = Map.of();
        configuredVehicles = 0;
        configuredSeats = 0;
        revision++;
    }

    // ------------------------------------------------------------------ 解析

    /**
     * 三种写法统一成 {@code ns:path}；返回 {@code ""} 表示显式关闭，返回 {@code null} 表示解析失败。
     */
    private static String resolveValue(String raw) {
        String value = raw.trim();
        for (String marker : DISABLED_MARKERS) {
            if (value.equalsIgnoreCase(marker)) {
                return "";
            }
        }

        String namespace = Dragonrise_reforge.MODID;
        String path = value;

        int colon = value.indexOf(':');
        if (colon >= 0) {
            namespace = value.substring(0, colon);
            path = value.substring(colon + 1);
        }
        if (namespace.isBlank()) {
            namespace = Dragonrise_reforge.MODID;
        }
        if (path.isBlank()) {
            return null;
        }

        // 只给了文件名：补到本模组的 HUD 目录下
        if (!path.contains("/")) {
            path = HUD_DIR + path;
        }
        if (!path.endsWith(".png")) {
            path = path + ".png";
        }
        // 漏了 textures/ 前缀的写法（如 "overlay/vehicle/hud/x.png"）
        if (!path.startsWith("textures/")) {
            path = "textures/" + path;
        }

        String full = namespace + ":" + path;
        ResourceLocation parsed = ResourceLocation.tryParse(full);
        return parsed == null ? null : parsed.toString();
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

    /**
     * 座位列表：{@code "Seats": [ {...}, {...} ]} 或单人载具的 {@code "Seats": {...}}（视为 0 号座位）。
     */
    private static java.util.List<JsonObject> seatsOf(JsonObject parent) {
        JsonElement element = getAny(parent, "Seats", "seats");
        if (element == null) {
            return null;
        }
        java.util.List<JsonObject> list = new java.util.ArrayList<>();
        if (element.isJsonArray()) {
            for (JsonElement seat : element.getAsJsonArray()) {
                list.add(seat != null && seat.isJsonObject() ? seat.getAsJsonObject() : null);
            }
        } else if (element.isJsonObject()) {
            list.add(element.getAsJsonObject());
        } else {
            return null;
        }
        return list.isEmpty() ? null : list;
    }

    private static String text(JsonObject parent, String... names) {
        JsonElement element = getAny(parent, names);
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            return null;
        }
        return element.getAsString();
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
