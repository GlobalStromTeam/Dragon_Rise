# 地面载具「发动机转速 + 音效」落地方案

> 本文保留各阶段的设计记录。SBW 0.8.10 将附属的音效与换挡扩展放在 `EngineInfo.EngineAudio`。根层的旧写法会被新版数据校验拒绝。当前驾驶模式、手动倒车、逐挡参数和发动机磨损规则请看[地面载具换挡](ground-vehicle-shifting.md)。

版本：2026-XX（针对 `Dragon_Rise_1201`，Forge 1.20.1 / SBW `superb-warfare-1218165:8689629` / superbwarfare-0.8.9.1-snapshot）

本文只解决**地面载具（EngineType = Track / Wheel）的发动机转速表现与行驶音效**，不涉及武器开火音（那部分遵循 [vehicle-audio-standard.md](vehicle-audio-standard.md)）。

---

## 0. 结论（先看这段）

1. 项目里**轮子/履带的"转动"已经有了**，缺的是**发动机转速这一层概念**：没有 RPM 状态、没有档位/换挡、没有怠速层、没有车速与油门的耦合曲线、没有仪表。
2. 引擎音效**已有但是单薄的**：SBW 用一个循环 SoundInstance，pitch 只跟随 `POWER`（油门插值），范围 0.6 / 0.8 / 1.0~1.5 三段折线；履带摩擦声（TrackSound）pitch 恒 1.0，且只有 `EngineType.TRACK` 才有；`WHEEL`（33 辆轮式）完全没有滚动音。
3. 数据侧覆盖不足：107 辆地面载具共用 **13 种**引擎音效，**30 份**没有 `EngineSoundVolume`，`pak40.json` 没有 `EngineSound`。
4. 全部改动可控制在**客户端**（音效 + 仪表），转速不进入物理，不改载具手感——这是风险最低的路线；如果以后想让 HUD/音效/换挡完全一致，再补一个同步字段即可。
5. 推荐落地顺序：**方案 0（数据补齐）→ 方案 A（pitch/volume 曲线接管）→ 方案 B（RpmEngine 状态机）→ 方案 D（HUD 转速表）→ 方案 C（分层混音）→ 方案 E（视觉增强）**。

---

## 1. 现状核查（代码级证据）

### 1.1 载具类结构

| 事实 | 位置 |
|---|---|
| 地面载具绝大多数**直接继承 SBW `VehicleEntity`**，不经 `DragonriseVehicleBase` | `entities/HumveeEntity.java`、`entities/ZTZ99AEntity.java`、`entities/CavEntity.java` |
| `DragonriseVehicleBase` 只做动画状态机（起落架/防浪板/加力/发射架） | `entities/utils/DragonriseVehicleBase.java` |
| 载具数据 174 份，其中 Track 74 / Wheel 33 / Aircraft 33 / Helicopter 13 / Fixed 12 / AirShip 2 / Ship 1 / WheelChair 1 / 无 5 | `data/dragonrise_reforge/sbw/vehicles/*.json` 统计 |

> 结论：**不存在统一的地面载具基类**，所以音效/转速应以 **mixin + 客户端管理器** 为主，而不是改 107 个实体类。

### 1.2 引擎音效的现有实现（SBW 侧）

| 事实 | 证据 |
|---|---|
| 音效实例由静态字段注入：`VehicleEntity.playEngineSound / playTrackSound / playSwimSound / playHornSound`（`Consumer<VehicleEntity>`） | `VehicleEntity` 字段表；`init/ModSoundInstances.init()` 里 `putstatic` |
| 只在**起机瞬间**生成一次实例：`tick()`（`m_6075_`）客户端分支，`wasEngineRunning == false && engineRunning() == true` 时 `playEngineSound.accept(this)`，随后 `playSwimSound`；`EngineType == TRACK` 时再 `playTrackSound.accept(this)` | `VehicleEntity.m_6075_` 字节码 offset 62~113 |
| `engineRunning()` 判定 = `|power| > 0`（AirShip 例外：血量 > 0） | `VehicleEntity.engineRunning()` |
| `EngineSound.getPitch` **只读 `getPower()`**：`p<0.5 → 0.6+0.4p`；`0.5≤p≤1 → 0.8+0.4(p-0.5)`；`p>1 → min(p,1.5)` | `VehicleSoundInstance$EngineSound.getPitch` |
| `EngineSound.getVolume` = `getEngineSoundVolume()` → `EngineInfo.EngineSoundVolume`，缺失回落到 json 的 `EngineSoundVolume` → 再缺省回落 | `VehicleEntity.getEngineSoundVolume()` |
| `TrackSound`：pitch 恒 `1.0f`；volume = `clamp(speed,0,0.3)/0.3 * 1.4`（`getDeltaMovement().length()`） | `VehicleSoundInstance$TrackSound` |
| 基类 `VehicleSoundInstance`（继承 `AbstractTickableSoundInstance`）：`SoundSource.AMBIENT`，`canPlay()==false` → `die=true` → fade 3 tick 后 `stop()`；音量另有 `clamp(0.01 * player.tickCount, 0, 1)` 的约 2 秒淡入 | `VehicleSoundInstance.m_7788_` |
| 音效事件来自数据：`"EngineSound": "dragonrise_reforge:ztz99a_engine"` | `ztz99a.json` L482 |

### 1.3 "转速"在物理/渲染层是怎么来的

| 事实 | 证据 |
|---|---|
| `EngineInfo$Wheel`：`wheelRotSpeed, wheelDifferential, steeringSpeed, maxForwardSpeedRate, maxBackwardSpeedRate`；`EngineInfo$Track` 追加 `trackRotSpeed, trackDifferential`；公共：`increment, decrement, energyCostRate, buoyancy, engineSoundVolume, sprintMultiply` | `EngineInfo` 字节码 |
| 每 tick 在 `VehicleEngineUtils.trackEngine / wheelEngine` 里：`leftWheelRot -= wheelRotSpeed * speedFactor`、`leftTrack += trackRotSpeed * π * speedFactor`（右履带同理，带转向差分、`clamp(-5,5)` 的转向修正） | `VehicleEngineUtils` offset 1330~1510 |
| 模型层按骨名正则绑定：履带 `^track(Mov\|Rot)(L\|R)`（Rot→RotX，Mov→PosY/PosZ）、轮子 `^wheel(L\|R).*`（`RotX = 1.5 * wheelRot`，可带 Turn 后缀） | `client/model/entity/VehicleModel` 静态块与 `collectTransform$lambda$10..15` |
| 客户端可用于音效的量：`getPower()`（`POWER` 同步字段）、`getDeltaMovement()`、`getAbsoluteSpeedLerp()`（客户端 lerp，τ=0.2）、`getLeftTrack()/getRightTrack()`、`getLeftWheelRot()/getRightWheelRot()`、`getTrackAnimationLength()` | `VehicleEntity` 方法表 |

> 即：**每 tick 的 `ΔleftTrack` 就是"行走系转速"**，可以直接拿来驱动履带音的音调/节奏；`POWER` 是"油门"，两者结合才能造出可信的 RPM。

### 1.4 项目已有的可复用资产

| 资产 | 位置 |
|---|---|
| 自写循环 SoundInstance 三个范例 | `client/sound/SantanaLoopSoundInstance.java`、`R6DroneLoopSoundInstance.java`、`M3A3RackSoundInstance.java` |
| HUD mixin 通道（已盯 `LandVehicleHud.render`） | `mixin/LandVehicleHudMixin.java`，`dragonrise_reforge.mixins.json` 的 `client` 列表 |
| 音效注册：`VEHICLE_SOUNDS` 字符串数组 + 静态注册循环 | `init/ModSounds.java` |
| 已注册的引擎类事件：`tank_engine_loop3 / wheel_loop1 / m2a3_engine_loop / t80_engine / ztz99a_engine / m1a2_engine / type100_engine / cyborg_tank_engine / jet_engine / plane_loop` | `init/ModSounds.java` + `assets/dragonrise_reforge/sounds.json` |
| 载具数据校验器（只读、生成报告） | `datagen/VehicleDataCompletenessChecker.java` |

### 1.5 数据层承载力

- `DataLoader` 的 kotlinx `Json` 配置为 **lenient + ignoreUnknownKeys**（`DataLoader.JSON$lambda$0`）→ **载具 json 里可以加自定义字段**，SBW 会静默忽略，我们用 Gson 自读。
- `DefaultVehicleData` 只把 `EngineInfo` 保留为原始 `JsonObject`，自定义字段不落进数据类，因此要么自己写 `SimpleJsonResourceReloadListener` 读 `data/*/sbw/vehicles/*.json`，要么走 `DataLoader.JSON_OBJECT_CACHE`（key 语义需实测确认）。

---

## 2. 缺口清单（要解决的东西）

| # | 缺口 | 现状 | 目标 |
|---|---|---|---|
| G1 | 无 RPM 概念 | 只有 `POWER`（油门） | 虚拟 `rpm`（怠速~红线），由 power + 车速 + 档位推 |
| G2 | 音调不跟转速 | 三段折线，最高 1.5 | 连续曲线 + 换挡跌落 + 负载偏置 |
| G3 | 轮式无滚动音 | TrackSound 只给 TRACK | `WHEEL` 也给轮滚/胎噪层 |
| G4 | 履带音不变调 | pitch 恒 1.0 | pitch 跟 `Δtrack`，左右差速分轨 |
| G5 | 怠速/起机/熄火缺失 | 一个 loop 走天下 | idle / start / stop 分层 |
| G6 | 无仪表 | HUD 只有车况图 | 转速表 + 档位（可选涡轮压力） |
| G7 | 数据覆盖差 | 107 车 / 13 音效 / 30 无音量 | 按吨位与传动类型分档，脚本批量补 |

---

## 3. 方案

### 方案 0：数据补齐（纯 JSON + 脚本，半天，零代码风险）

做三件事：

1. 给 30 份缺 `EngineInfo.EngineSoundVolume` 的地面载具补值（按吨位分档：轻 0.5 / 中 0.62 / 重 0.75）。
2. 给 `pak40` 这类无 `EngineSound` 的拖拽炮位补 `EngineSound`（或显式设 `minecraft:intentionally_empty` 保持一致）。
3. 把 13 种引擎音效按**传动类型 × 吨位**重排：建议 6 档——`轻型轮式 / 重型轮式 / 轻型履带 / 主战履带 / 重型履带 / 特种（电驱、燃气轮机）`。

配套脚本（沿用项目 node 脚本习惯，输出到 `build/`）：

```js
// tools/vehicle_engine_audio_audit.mjs [--fix]
// 扫描 data/dragonrise_reforge/sbw/vehicles/*.json：
//   EngineType ∈ {Track, Wheel} 但缺 EngineSound / EngineSoundVolume 的报告出来
//   --fix 时按预设分档表写入 EngineSoundVolume，不触碰其它字段
```

**优点**：立刻可听出差别（音量统一后重载明显）。**风险**：无。

---

### 方案 A：接管 pitch / volume 曲线（最小改动，推荐第一步动代码）

不替换 SBW 的实例生命周期，只改曲线：

```java
// mixin/EngineSoundRpmMixin.java
@Mixin(targets = "com.atsuishio.superbwarfare.client.sound.VehicleSoundInstance$EngineSound", remap = false)
public abstract class EngineSoundRpmMixin {

    @Inject(method = "getPitch", at = @At("RETURN"), cancellable = true)
    private void dragonrise$rpmPitch(VehicleEntity vehicle, CallbackInfoReturnable<Float> cir) {
        cir.setReturnValue(VehicleRpm.of(vehicle).pitch());
    }

    @Inject(method = "getVolume", at = @At("RETURN"), cancellable = true)
    private void dragonrise$rpmVolume(VehicleEntity vehicle, CallbackInfoReturnable<Float> cir) {
        cir.setReturnValue(cir.getReturnValue() * VehicleRpm.of(vehicle).loadGain());
    }
}
```

把 `EngineSoundRpmMixin` 加到 `dragonrise_reforge.mixins.json` 的 `client` 数组。

同理可加 `TrackSoundRpmMixin`（改 pitch 跟 `Δtrack`）。

**优点**：改动 < 100 行，SBW 升级不易断（只依赖两个 protected 方法）。
**风险**：SBW 的 fade-in（`0.01 * player.tickCount`）仍在，起机头 2 秒偏轻——如果要改，需要接管实例（方案 C）。

---

### 方案 B：`VehicleRpm` 虚拟发动机状态机（核心，客户端）

```java
// client/audio/VehicleRpm.java
public final class VehicleRpm {
    private static final Map<Integer, VehicleRpm> LIVE = new HashMap<>();

    private float rpm, rpmO, shiftTimer, loadGain = 1f;
    private int gear, gearO;

    public static VehicleRpm of(VehicleEntity v) {
        return LIVE.computeIfAbsent(v.getId(), k -> new VehicleRpm());
    }

    /** ClientTickEvent.Post：每 tick 推进所有地面载具的转速 */
    public static void clientTick(Minecraft mc) {
        if (mc.level == null) { LIVE.clear(); return; }
        Set<Integer> alive = new HashSet<>();
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof VehicleEntity v)) continue;
            EngineType t = v.computed().getEngineType();
            if (t != EngineType.TRACK && t != EngineType.WHEEL) continue;
            alive.add(v.getId());
            of(v).update(v, t);
        }
        LIVE.keySet().removeIf(id -> !alive.contains(id));
    }

    private void update(VehicleEntity v, EngineType type) {
        VehicleAudioProfile p = VehicleAudioProfile.of(v);     // 数据驱动，见 §4
        float power = Mth.clamp(Math.abs(v.getPower()), 0f, 1.2f);
        double kmh = v.getDeltaMovement().horizontalDistance() * 20.0 * 3.6;

        // 1) 分档：档数由 profile 给（履带 4、轮式 6 为默认）
        double span = Math.max(2.0, p.topKmh() / p.gears());
        int g = (int) Mth.clamp(kmh / span, 0, p.gears() - 1);
        double inGear = Mth.clamp((kmh - g * span) / span, 0.0, 1.0);

        // 2) 目标转速：怠速 + 档内进度 × 转速区间，油门提供负载偏置
        double target = p.idleRpm() + (p.redlineRpm() - p.idleRpm())
                * Mth.lerp(inGear, 0.42, 1.0)
                * (0.55 + 0.45 * Math.min(power, 1f));

        // 3) 换挡：掉转速 + 短暂加快插值，制造"换挡点头"
        if (g != gear) { gear = g; shiftTimer = 7; target *= 0.62; }
        float k = shiftTimer > 0 ? (shiftTimer-- / 7f) * 0.30f + 0.12f : 0.12f;
        rpmO = rpm;
        rpm = Mth.lerp(k, rpm, (float) target);

        // 4) 负载增益：怠速时收一点，全油门时给足
        loadGain = 0.70f + 0.30f * Mth.clamp(power, 0f, 1f);
    }

    public float pitch() {
        float n = Mth.clamp((rpm - idle) / (redline - idle), 0f, 1f);
        return Mth.lerp(n, pitchIdle, pitchRedline);   // 默认 0.78f → 1.62f
    }

    public float loadGain() { return loadGain; }
    public float rpmLerp(float pt) { return Mth.lerp(pt, rpmO, rpm); }
    public int gear() { return gear; }
}
```

- 进游戏后 `ClientTickEvent.Post` 注册（`@Mod.EventBusSubscriber(value = Dist.CLIENT, bus = Bus.FORGE)` 或项目现有客户端事件类）。
- `entitiesForRendering()` 已按可见性过滤，天然省性能；再加 `distanceToSqr(player) > 64*64` 直接跳过。
- 纯客户端推导，不需要网络包，多人下每台客户端自算，因为唯一输入 `POWER` 已同步。

---

### 方案 C：完全接管引擎音效（分层混音栈）

不改 SBW 的字段语义，而是在 `ModSoundInstances.init()` 的 TAIL 用 mixin 覆盖静态字段，换成自己的管理器：

```java
@Mixin(value = com.atsuishio.superbwarfare.init.ModSoundInstances.class, remap = false)
public class SoundInstancesTakeoverMixin {
    @Inject(method = "init", at = @At("TAIL"))
    private void dragonrise$takeover(CallbackInfo ci) {
        VehicleEntity.playEngineSound = VehicleAudioManager::playEngine;
        VehicleEntity.playTrackSound  = VehicleAudioManager::playTrack;
    }
}
```

管理器按 `entityId` 维护实例，自己负责 spawn / 自愈 / stop：

```java
public final class VehicleAudioManager {
    private static final Map<Integer, EngineLoop> ENGINE = new HashMap<>();
    private static final Map<Integer, TrackLoop>  TRACK  = new HashMap<>();

    public static void playEngine(VehicleEntity v) {
        Minecraft mc = Minecraft.getInstance();
        ENGINE.compute(v.getId(), (id, old) -> {
            if (old != null && mc.getSoundManager().isActive(old)) return old;
            EngineLoop s = new EngineLoop(v);
            mc.getSoundManager().play(s);
            return s;
        });
    }

    /** 每 tick 由 clientTick 调用：清理已死实体、校验实例仍在播放 */
    public static void tick(Minecraft mc) { /* 见实现说明 */ }
}
```

分层设计（每层一个 `AbstractTickableSoundInstance`，同 entity 位置，音量/音高独立）：

| 层 | 事件建议 | 触发 | 音量/音高 |
|---|---|---|---|
| idle 怠速 | `<vehicle>_engine_idle` | 起机常驻 | 固定音量，pitch 跟 rpm 下限段 |
| load 负载 | `<vehicle>_engine` | 常驻 | pitch=方案 B 曲线，volume 跟 `|power|` |
| shift 换挡 | `engine_shift` | `gear` 变化时一次性 | 0.5 / pitch 抖动 |
| start / stop | `engine_start / engine_stop` | `wasEngineRunning` 边沿 | 一次性 |
| track 履带 | `tank_track_loop` | TRACK 且 |Δtrack| > ε | pitch = f(Δtrack)，volume 跟 `Δtrack` |
| wheel 轮滚 | `wheel_loop1` 等 | WHEEL 且车速 > 0.05 | volume 跟 kmh，>40km/h 加胎噪层 |

**优点**：听感上限最高，能做出"怠速—加油—换挡—红线"的完整叙事。
**风险**：实例数量 ×2~3，需要严格的"只对最近的 N 台（建议 8）建实例"上限，否则 `SoundManager` 通道被吃满。

---

### 方案 D：HUD 转速表

`LandVehicleHud.render(VehicleEntity, Player, ForgeGui, GuiGraphics, float, int, int)` 已经能被 mixin 到（现有 `LandVehicleHudMixin` 就在这个类上做 `@Redirect`）。加一个 `@Inject(method = "render", at = @At("TAIL"))`：

```java
@Inject(method = "render", at = @At("TAIL"))
private void dragonrise$rpmGauge(VehicleEntity vehicle, Player player, ForgeGui gui,
                                 GuiGraphics g, float pt, int w, int h, CallbackInfo ci) {
    if (vehicle.computed().getEngineType() == EngineType.WHEEL
     || vehicle.computed().getEngineType() == EngineType.TRACK) {
        RpmGaugeRenderer.draw(g, VehicleRpm.of(vehicle), x, y);   // 见下
    }
}
```

指针用 `guiGraphics.pose()` 旋转贴图：

```java
var pose = g.pose();
pose.pushPose();
pose.translate(cx, cy, 0);
pose.mulPose(Axis.ZP.rotationDegrees(-120f + 240f * n));  // 240° 量程
g.blit(NEEDLE, -1, -12, 0, 0, 2, 12, 2, 12);
pose.popPose();
```

数字档位直接 `g.drawString(font, "D" + gear, ..., 0xFF00FF66, false)`，颜色取 `vehicle.getHudColor()`（跟 SBW 的 `HUDColor` 一致）。贴图放 `assets/dragonrise_reforge/textures/overlay/vehicle/hud/rpm_gauge.png`（256×256，指针单独一张更省事）。

---

### 方案 E：转速的"看得见"部分（可选增强）

| 效果 | 做法 | 风险 |
|---|---|---|
| 起步/换挡车体抖动 | 客户端渲染偏移（`GeoVehicleRenderer` mixin 改 `pose.translate` 微小量） | 低 |
| 原地打滑（轮子飞转、车速低） | 只在客户端给 `VehicleModel` 的 wheel 骨加乘子（不改物理） | 低 |
| 排气/黑烟粒子 | 起机瞬间 + 全油门时按 rpm 间隔喷 `ParticleTypes.CAMPFIRE_COSY_SMOKE` | 低 |
| 履带扬尘 | 车速 > 阈值 + 非铺装方块判定 | 中（粒子量） |

---

## 4. 数据驱动的自定义字段（可选，但强烈建议）

因为 `DataLoader` 的 Json 是 `ignoreUnknownKeys`，可以直接在载具 json 里加：

```json
"DragonriseAudio": {
  "IdleRpm": 650,
  "RedlineRpm": 2600,
  "Gears": 6,
  "TopKmh": 72,
  "PitchIdle": 0.78,
  "PitchRedline": 1.62,
  "Volume": 0.65,
  "IdleLoop": "dragonrise_reforge:tank_engine_idle",
  "LoadLoop": "dragonrise_reforge:ztz99a_engine",
  "Shift": "dragonrise_reforge:engine_shift",
  "TrackLoop": "dragonrise_reforge:tank_track_loop",
  "WheelLoop": "dragonrise_reforge:wheel_loop1"
}
```

读取方式（推荐自建 reload listener，避免依赖 `JSON_OBJECT_CACHE` 的 key 语义）：

```java
public final class VehicleAudioProfiles extends SimpleJsonResourceReloadListener {
    private static final Map<String, VehicleAudioProfile> BY_ID = new HashMap<>();
    public VehicleAudioProfiles() { super(new Gson(), "sbw/vehicles"); }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager rm, ProfilerFiller prof) {
        BY_ID.clear();
        files.forEach((id, el) -> {
            if (el.getAsJsonObject().has("DragonriseAudio")) {
                BY_ID.put(id.toString(), VehicleAudioProfile.parse(el.getAsJsonObject().getAsJsonObject("DragonriseAudio")));
            }
        });
    }
}
```

注册在 `RegisterClientReloadListenersEvent`（客户端侧即可），`F3+T` 热重载生效。

**缺省回落**：没写 `DragonriseAudio` 的载具按 `EngineType + Mass` 自动取档（Track 4 档 / Wheel 6 档，红线 2400/6000rpm），保证 107 辆全有声音，不用一次性写完。

---

## 5. 性能与一致性

| 关注点 | 结论 |
|---|---|
| 实例数 | 每台车最多 2 个常驻（engine + 移动层），只对 `distance < 64` 且最近的 8 台建实例 |
| 通道 | `SoundSource.AMBIENT` 与 SBW 一致；短 loop 用 `stream=false`（现有 `sounds.json` 已是此风格） |
| 音调范围 | Minecraft `SoundInstance.pitch` 合法域 0.5~2.0；曲线限制在 0.78~1.62 内 |
| 多人一致 | 转速是纯客户端推导，输入只有 `POWER`（已同步）+ `getDeltaMovement()`（同步），不存在不同步 |
| 服务端 | 完全不介入。若将来要"服务端权威转速"（例如给 AI 车用），再加一个 `EntityDataAccessor<Float> RPM`，此时才需要改实体类 |
| 与武器音冲突 | 无交叉：武器音走 `SoundInfo` / `playSound` 一次性事件 |

---

## 6. 落地顺序与验收

| 阶段 | 内容 | 验收 |
|---|---|---|
| P0 | 方案 0：脚本补齐 `EngineSoundVolume` / `EngineSound` | `--audit` 输出 0 缺失；进游戏对比前后音量 |
| P1 | 方案 A+B：`VehicleRpm` + 两个 mixin | `/summon dragonrise_reforge:ztz99a` 后：加油门音调连续上滑、松油门回落、换挡有顿挫 |
| P2 | 方案 D：HUD 转速表 | HUD 指针对齐 `rpm`，档位随车速跳档 |
| P3 | 方案 C：分层（先只做 idle + load + track 三层） | 8 台车同场不掉帧、不爆音 |
| P4 | 方案 E：打滑/粒子 | 仅视觉，可逐车开关 |

回归检查：

- `./gradlew build`（JDK17）通过，`build/libs/*-forge.jar` 产出；
- 客户端日志无 `Mixin apply failed`（重点看 `EngineSoundRpmMixin`）；
- `sounds.json` 新增事件必须同时在 `ModSounds.VEHICLE_SOUNDS` 里注册（1.20.1 未注册事件静默失败，`ModSounds` 注释已写明）；
- 音频素材按 [vehicle-audio-standard.md](vehicle-audio-standard.md) 的口径（44.1kHz、循环层用 `stream=false`、响度实测记录到 `build/`）。

---

## 7. 待实测确认项

1. `DataLoader.JSON_OBJECT_CACHE` 的 key 是 `String id` 还是 `ResourceLocation`（决定要不要走自建 listener，本文默认自建）。
2. `EngineSound` 实例在"熄火→再起机"后是否必然重建（`wasEngineRunning` 在 `m_6075_` 末尾刷新，理论上会）。若出现"再起机没声音"，需要方案 C 的自愈逻辑兜底。
3. `TrackSound` 的 `volume` 系数 1.4 是否会让近距离爆音（坦克密集编队时应做全局限幅）。

---

## 8. 实施记录（方案 0 + A + B + C 已落地）

### 8.1 转速参数（本轮定版）

| 传动 | 红线 | 怠速 | 虚拟档位 | 音高区间（idle→redline） | 最高档车速 |
|---|---:|---:|---:|---|---:|
| 坦克 `EngineType.TRACK` | **2500 rpm** | 650 | 4 | 0.80 → 1.55 | 70 km/h |
| 轮式 `EngineType.WHEEL` | **4000 rpm**（历史值；现已 7000） | 800 | 6 | 0.86 → 1.62 | 110 km/h |

公式：`rpm = idle + (redline − idle) × lerp(档内进度, 0.42, 1.0) × (0.55 + 0.45·min(power,1))`，
跳档时 `target ×= 0.62` 且插值系数临时抬到 0.30（持续 7 tick），其余 0.12。

### 8.2 新增文件

| 文件 | 作用 |
|---|---|
| `tools/vehicle_engine_audio_audit.mjs` | 地面载具引擎音效审计/补齐（`--fix` 按「传动 × 质量」写 `EngineSoundVolume`，文本插入保持原格式） |
| `client/audio/VehicleAudioProfile.java` | 每车音频参数（默认值见 8.1，可 `override()` 覆盖） |
| `client/audio/VehicleRpm.java` | 转速状态机（客户端，96 格内推进） |
| `client/audio/VehicleRpmTicker.java` | `ClientTickEvent.END` 驱动 |
| `client/audio/EngineLoopSound.java` | 引擎层循环音（pitch = 转速曲线，volume = 音量 × 负载 × 1s 淡入） |
| `client/audio/MovementLoopSound.java` | 行走系循环音（履带 → `track_vehicle_step`；轮式 → `dragonrise_reforge:wheel_loop1`，回退 `wheel_vehicle_step`） |
| `client/audio/VehicleAudioManager.java` | 实例管理：最近 8 台预算 + 自愈 + 玩家所驾必留 |
| `mixin/EngineSoundRpmMixin.java` | A：接管 SBW `EngineSound.getPitch/getVolume` |
| `mixin/TrackSoundRpmMixin.java` | A：接管 SBW `TrackSound.getPitch/getVolume` |
| `mixin/SoundInstancesTakeoverMixin.java` | C：`ModSoundInstances.init()` TAIL 换掉两个静态 Consumer |

`dragonrise_reforge.mixins.json` 的 `client` 段已登记上述三个 mixin。

### 8.3 数据补齐结果

- 审计前：107 台地面载具中 **30 台**缺 `EngineInfo.EngineSoundVolume`；
- 执行 `node tools/vehicle_engine_audio_audit.mjs --fix` 后：**107/107 全部具备**；
- 仍缺 `EngineSound` 的只有 `pak40.json`（牵引炮，无发动机运行状态，引擎层不会生成实例，属预期）；
- 报告：`build/vehicle_engine_audio/report_before.md`、`report_fix.md`、`report_after.md`。

### 8.4 已验证 / 未验证

已验证：

- `gradlew compileJava --offline` BUILD SUCCESSFUL（新增 10 个类全部编译通过）；
- 三个 mixin 的目标类与方法在 SBW 字节码中存在：`VehicleSoundInstance$EngineSound#getPitch/getVolume`、`VehicleSoundInstance$TrackSound#getPitch/getVolume`、`ModSoundInstances#init`、`VehicleEntity#playEngineSound/playTrackSound/getEngineSound/getEngineSoundVolume/engineRunning`；
- 107 份载具 json 全部仍是合法 JSON。

未验证（需进游戏）：

- mixin 实际注入与应用（看日志有无 `Mixin apply failed`）；
- 听感：加油门音调连续上滑、松油门回落、换挡顿挫、轮式车终于有滚动音；
- 8 台同屏时的通道占用与是否掉音。

### 8.5 试听步骤

```bat
cd Dragon_Rise_1201
gradlew runClient
```

进入世界后：

1. `/summon dragonrise_reforge:ztz99a`（坦克，2500 转）与 `/summon dragonrise_reforge:humvee`（轮式，4000 转）并排；
2. 上车按前进键听音调爬升曲线，松手听回落，加速过程中留意换挡顿挫；
3. 静止时走动系层应归零（不再有原地履带声）；轮式起步应出现滚动音；
4. 熄火（能量耗尽）后再启动，确认声音能重建（`VehicleAudioManager` 自愈）；
5. 打架时同屏多车，观察帧率与是否出现爆音。

### 8.6 排查记录：为什么之前「载具没有任何声音」

**结论：不是资源错，是「该不该发声」的判定条件错了。**

旧实现在 `VehicleAudioManager.ensure()` 里用 SBW 的 `vehicle.engineRunning()`（= `|power| > 0`）当唯一条件：
车静止、怠速、或只是召唤出来没人驾驶时 `power == 0` → 不建实例 → **完全静音**。
SBW 原生 `EngineSound` 也是这个行为，所以听感就是「一点声音都没有」。

日志/资源侧核查（全部正常，可排除）：

| 检查项 | 结果 |
|---|---|
| mixin 应用 | `Mixing SoundInstancesTakeoverMixin ... into com.atsuishio.superbwarfare.init.ModSoundInstances`，无 `Mixin apply failed` |
| 事件订阅 | `Auto-subscribing ...client.audio.VehicleRpmTicker to FORGE` |
| 音频引擎 | `OpenAL initialized`、`Sound engine started`，无 `Unable to play unknown soundEvent` |
| 音量滑块 | `soundCategory_master:1.0`、`soundCategory_ambient:1.0`（其余均 1.0） |
| 引擎素材 | ztz99a_engine 76293 B / mean −5.6 dB、m2a3_engine_loop −6.2 dB、wheel_engine_loop_1 −7.3 dB、tank_engine_loop_3 −7.7 dB（ffmpeg volumedetect） |
| sounds.json 对应 | 13 种引擎事件的 name 与实际 ogg 路径一一对应 |

实测（直接启动 dev 客户端，玩家坐在 ztz99a 里给油）：

```
[DR-AUDIO] 播放引擎层 id=491 type=ztz99a event=dragonrise_reforge:ztz99a_engine
[DR-AUDIO] takeover active: playEngineSound -> VehicleAudioManager
[DR-AUDIO] budget=4 engines=1 movement=1 sounding=1 | id=491:ztz99a engineType=TRACK power=0.95
           crewed=true sound=true inst=active vol=0.559 pitch=1.460 rpmsnd=0.57 event=dragonrise_reforge:ztz99a_engine
```

`vol` 从 0.0001 逐 tick 涨到 0.559、`pitch` 随油门在 1.35 → 1.46 → 1.07 之间变化 —— 实例确实在 SoundEngine 里被 tick、事件已解析、音量已下发。

修复内容：

1. **发声判定与 power 解耦**：玩家在车内 / 车上有乘客 / 正在给油 → 视为「着车」，并保活 40 tick（2 秒），松油门是怠速回落而不是断音；
2. 音量兜底：数据音量 ≤ 0.001 时用 0.6，避免个别车整层静音；
3. 音量初值不再从 0 起（0.0001），避免被判定为静音实例；
4. 诊断日志：每 200 tick 打一条 `[DR-AUDIO]`，含 budget / engines / movement / sounding / power / crewed / inst / vol / pitch / 事件名。

顺带修掉的真实资源错误：

| 文件 | 问题 | 处理 |
|---|---|---|
| `mv3_armed.json`、`mv3_supply.json` | `EngineSound: superbwarfare:wheel_engine` —— SBW 的 sounds.json 里没有这个事件（查不到 → null → 静音） | 改为 `dragonrise_reforge:wheel_loop1` |
| `terrorist_idle/step/hurt/death`（与载具无关） | sounds.json 引用了 4 个 ogg，`sounds/terrorist/` 下只有 terrorist_shoot.ogg | 待补素材或删事件 |

全量校验：107 台地面载具引用的 16 个引擎事件，现在 **0 个**指向未定义事件。


### 8.7 第二轮排查：怠速「时有时无」

先回答「是不是 SBW 的问题」——是，两层都是它：

| 层 | SBW 原实现 | 听感 |
|---|---|---|
| 引擎层 `EngineSound` | `canPlay = engineRunning()`（= `abs(power) > 0`），且只在起机那一瞬间创建一次，熄火即 die | 松油门/停车直接静音 |
| 行走层 `TrackSound` | `volume = clamp(speed, 0, 0.3) / 0.3 * 1.4` | 速度越慢越小，静止归零（这条符合物理，保留） |

这两层现在都已被我们的实例顶替，所以「速度越慢越小」只应剩行走层（履带/轮滚），引擎层应恒定有怠速声。

**「偶尔有声偶尔没声」的两个真因（已修）：**

1. **实例被反复 stop / 重建**。第一版把「该不该响」直接做成 `stop()`；
   SBW 的 `SoundEngine` 在客户端每 tick 先于我们的 `ClientTickEvent.END` 执行，
   某一帧读到已到期的 sounding 标记就停 → 下一 tick 重建 → 音量从 0 重新淡入，听感就是断续。
   **修法**：实例常驻，`isSounding` 只决定**目标音量**，实际音量按 0.25 系数逐 tick 靠拢（约 0.2 s 过渡）；
   只有实体移除 / 掉出预算才真正 stop。
2. **两条同源音频叠加产生拍频**。轮式行走层原来用 `dragonrise_reforge:wheel_loop1`，
   而这条事件正是 10 辆轮式载具的**引擎**音（EngineSound）。引擎层 + 行走层同播同一条音频、相位不同 →
   忽大忽小甚至互相抵消，听感就是「时有时无」。
   **修法**：行走层轮式改用 SBW 的专用轮滚事件 `superbwarfare:wheel_vehicle_step`，与引擎层彻底分开。

现在的音量模型：

```
引擎层  target = 数据音量 × (0.75 + 0.25 × min(power, 1))    // 怠速下限 0.75，不再掉到 0
        volume = lerp(volume, target, 0.25)                  // 每 tick 平滑，不再淡入重置
行走层  target = 0.9 × clamp(speedNorm × 1.6, 0, 1)          // 仍速度驱动，静止淡出（物理正确）
```

诊断日志新增 `tgt=`（目标音量），可直接对比 `vol=` 与 `tgt=` 判断是引擎算错还是音频层被掐。


### 8.8 第三轮：移动时没声音 —— 实例被 SoundEngine 丢弃

**根因（原版机制，非 SBW）**：`SoundEngine.play()` 的反编译逻辑是

```java
float gain = volume * categoryVolume(source);
if (gain == 0.0F && !pSound.canStartSilent()) {
    LOGGER.warn(marker, "Skipped playing sound {}, volume was zero.", sound.getLocation());
    return;   // 直接丢弃：不进入 tick 列表，永远不会被 tick
}
```

第二轮改造为了做「音量平滑」，把实例构造时的 `volume` 从 0.0001 改成了 `0f`，
于是每个新实例在 `play()` 时就被丢弃——不 tick，音量永远起不来，表现就是**完全没声音**（移动/静止都一样，
之前听到的残余声来自尚未被回收的旧实例）。

**修法（两条同时上）**：

1. 构造音量改为最小非零值 `MIN_VOLUME = 0.002f`，平滑仍从该值向目标靠拢；
2. 覆写 `canStartSilent()` 返回 `true`，即使某次真的算到 0 也不会被丢弃。

排查命令：日志里出现 `Skipped playing sound ..., volume was zero.` 就说明又被丢弃了。


### 8.9 第四轮：滑行断音 / 原地转向断音

两个现场：

1. **松油门滑行时没有怠速声**——旧判定只有「玩家在车内 / 有乘客 / 正在给油」三种，
   而 `crewed` 走的是 `mc.player.getVehicle() == vehicle`；一旦玩家不是直接骑乘（遥控、AI 车、副驾特例），
   滑行时 `power == 0` 又被判为「没给油」，两个条件同时不成立 → 目标音量 0 → 听起来就是没声音。
2. **原地打方向会突然断一下**——旧版的「该不该响」是 manager 每 tick 写进 `KEEP_ALIVE` 的状态标记，
   而 SBW 的 `SoundEngine` 每 tick **先于** `ClientTickEvent.END` 执行，某一帧读到还没刷新的标记就 `stop()`；
   同时 `refreshBudget()` 是「先 `BUDGET.clear()` 再填充」，中间那一瞬间实例会被判为「出预算」而被强停。
   结果就是停一帧 → 下一 tick 重建 → 音量从最小值淡入，听感上就是断断续续。

**修法（第三版管理器）**：

| 改动 | 说明 |
|---|---|
| `shouldBeHeard()` 改为**无状态**四条件 | 玩家在车内 / 车上有乘客 / 正在给油 / **水平速度 > 0.02**（滑行）；任一成立即响 |
| 预算整轮替换 | `refreshBudget()` 先算出 `next` 集合，最后 `BUDGET.clear(); BUDGET.addAll(next);`，不再有中途空窗 |
| 不再用 `stop()` 表达「不该响」 | 实例只按「实体移除 / 淡出到静音 5 秒」停止；其余情况由目标音量决定 |
| 静音保留 | 淡到 0 后保留 100 tick（5 秒），停车后马上再给油不会重建实例、不会重新淡入 |

判定与音量的关系：

```
audible = shouldBeHeard(vehicle) && isInBudget(vehicle.id)
引擎层 target = audible ? 数据音量 × (0.75 + 0.25 × min(power,1)) : 0
行走层 target = audible ? 0.9 × clamp(speedNorm × 1.6, 0, 1) : 0
两者 volume 都按每 tick 平滑靠拢；静音满 5 秒才 stop


## 9. 完全接管 SBW 载具循环音（当前架构）

结论：**SBW 的载具循环音系统已经不参与播放**，我们只借它的「数据」和「实体状态」，不借它的实例与曲线。

### 9.1 接管范围

| SBW 静态 Consumer | 目标实例 | 处理 |
|---|---|---|
| `playEngineSound` | `VehicleSoundInstance$EngineSound` | **接管** → `VehicleAudioManager::playEngine` |
| `playTrackSound` | `VehicleSoundInstance$TrackSound` | **接管** → `VehicleAudioManager::playTrack` |
| `playSwimSound` | `VehicleSoundInstance$SwimSound` | **接管为空操作**（水里继续用我们的引擎层，避免两条 loop 叠加） |
| `playHornSound` | 喇叭 | 保留 SBW（一次性事件） |
| `playStukaSound` | 俯冲哨 | 保留 SBW（一次性事件） |
| `playHeliCrashSound` | 坠机 | 保留 SBW（一次性事件） |
| `playVehicleSkipSound` | 触地/跳跃 | 保留 SBW（一次性事件） |
| `playFireSound` | 开火 | 保留 SBW（一次性事件，走 GunData 的 SoundInfo） |

切割标准：**循环音（loop）全接管，事件型（one-shot）全保留**。一次性事件混进我们的栈没有收益，反而要重新实现武器音分组。

### 9.2 现在的依赖面（只剩这些）

| 依赖 | 用途 | 失效后果 |
|---|---|---|
| `ModSoundInstances#init` 的 TAIL | 换掉三个 Consumer | 注入失败会立刻崩（required=true），可第一时间发现 |
| `VehicleEntity.playEngineSound/playTrackSound/playSwimSound` | 静态字段赋值 | 字段改名 → 编译期即报错 |
| `VehicleEntity#getPower / getDeltaMovement / getPassengers` | 发声判定 | 同上 |
| `VehicleEntity#computed().getEngineType()` | 区分履带/轮式 | 同上 |
| `VehicleEntity#getEngineSound / getEngineSoundVolume` | 只是可选数据源 | 为 null 时有兜底，不影响发声 |

已删除：`EngineSoundRpmMixin`、`TrackSoundRpmMixin`（方案 A 的两个曲线注入）。
接管生效后 SBW 根本不会创建这两个实例，它们已是死代码，留着只会增加 SBW 改版时的注入失败风险。

### 9.3 引擎音效解析优先级（不再依赖 SBW 数据）

```
1. 载具 json 的 EngineSound（已注册时直接用）
2. 本项目兜底：TRACK → dragonrise_reforge:tank_engine_loop3
                WHEEL → dragonrise_reforge:wheel_loop1
3. SBW 通用事件：track_vehicle_step / wheel_vehicle_step
```

所以即使某辆车的 json 没配 EngineSound（如 pak40），也不会整层静音。

### 9.4 实测（完全接管后）

```
[DR-AUDIO] 播放引擎层 id=149 type=ztz99a event=dragonrise_reforge:ztz99a_engine
[DR-AUDIO] budget=1 engines=1 movement=1 | id=149:ztz99a engineType=TRACK power=1.25 speed=0.935
           driver=true audible=true inst=active vol=0.750 tgt=0.750 pitch=1.483
```

`vol == tgt == 0.750`（= 数据音量 0.75 × 满油门增益 1.0），`pitch` 1.483 接近轮上红线音高，实例 `active`。

### 9.5 后续扩展（不需要再碰 SBW）

想加「怠速层 / 换挡声 / 排气层」时，只在本包内加实例并在 `VehicleAudioManager.ensure()` 里多建一个即可：

```java
// 例：换挡层（一次性）
if (rpm.gear() != rpm.lastGear()) {
    mc.getSoundManager().play(new SimpleSoundInstance(SHIFT_EVENT, SoundSource.AMBIENT, 0.5f, 1f, ...));
}
```

SBW 那边不再有任何环节会覆盖或干扰这些实例。


## 10. 坦克引擎音改为指定素材（低转 / 高转双层）—— 已废弃

> **本方案已整体废弃（2026 重写，见第 11 节）**：双层分层音、`tank_engine_low` 素材、
> 它的 `sounds.json` 条目与 `ModSounds` 注册**都已删除**。履带车现在只用
> `tank_engine_high` 单层素材、按转速变调（1000 转 / 0.7 → 3000 转 / 1.2）。
> 下面 10.x 保留原始设计与踩坑记录，仅作回溯用。

### 10.1 素材处理

| 源文件 | 用途 | 处理 | 产物 |
|---|---|---|---|
| ~~`训练模型/tanks_engines [3051]_01.ogg`~~ | 坦克「怠速 → 一档」（**已删除**） | 0.3 s 首尾交叉淡化（无缝循环）+ 增益 +5 dB + 转 44.1 kHz 单声道 | ~~`assets/.../vehicle/tank_engine_low.ogg`~~（9.30 s，mean −11.2 dB / max −1.2 dB） |
| `训练模型/tanks_engines [3047]_01.ogg` | 坦克「一档之后」 | 同上，增益 −2 dB | `assets/dragonrise_reforge/sounds/vehicle/tank_engine_high.ogg`（7.70 s，mean −9.9 dB / max −1.6 dB） |

两条素材原来差 8 dB（−16.2 / −7.9），按上面的增益拉到相差 1.3 dB，切换时不会突然变响。

循环缝合用的是「尾部 X 秒 ↔ 头部 X 秒交叉淡化，中段直连」：

```
head = 0..X        tail = D-X..D        body = X..D-X
out  = body + crossfade(tail, head)        // 长度 D-X，首尾数值连续
```

### 10.2 事件注册

| 位置 | 内容 |
|---|---|
| `sounds.json` | ~~`tank_engine_low`~~（已删除）、`tank_engine_high`（`attenuation_distance: 64`、`stream: false`） |
| `ModSounds.VEHICLE_SOUNDS` | 同上两条（1.20.1 未注册的事件会静默失败） |

### 10.3 分层逻辑

坦克不再看每辆车的 `EngineSound`，统一用这两条：

```
TRACK  →  EngineLoopSound(TRACK_LOW,  tank_engine_low)   一档内（含怠速）
          EngineLoopSound(TRACK_HIGH, tank_engine_high)  一档之后
WHEEL  →  EngineLoopSound(SINGLE, 载具 EngineSound → wheel_loop1 → wheel_vehicle_step)
```

音量权重（每层各自乘数据音量，再按 0.25 系数逐 tick 平滑）：

| 层 | 条件 | 权重 | 音高 |
|---|---|---|---|
| TRACK_LOW | `gear <= 0` | `0.55 + 0.45 × min(power,1)` | `lerp(rpmNorm/0.35, 0.88, 1.06)` |
| TRACK_HIGH | `gear >= 1` | `0.65 + 0.35 × min(power,1)` | `lerp((rpmNorm-0.35)/0.65, 0.92, 1.18)` |
| SINGLE（轮式） | 常开 | `0.75 + 0.25 × min(power,1)` | 转速曲线 |

两层是交叉淡入淡出（约 0.2 s），换档时不会硬切；档位来自虚拟档（`VehicleAudioProfile.gears`，坦克 4 档 / 最高 70 km/h → 一档顶 ~17.5 km/h）。

**切换点想改的话**：调 `VehicleAudioProfile.TRACK` 的 `gears` 或 `topKmh`，不需要动音频代码。

### 10.4 实测

```
[DR-AUDIO] 引擎低转层 id=143 type=ztz99a event=dragonrise_reforge:tank_engine_low
[DR-AUDIO] 引擎高转层 id=143 type=ztz99a event=dragonrise_reforge:tank_engine_high
[DR-AUDIO] budget=2 engines=1 low=0 movement=1 | id=11:humveetow type=WHEEL gear=2 power=0.60
           speed=0.713 driver=true audible=true | main=SINGLE vol=0.503 tgt=0.535 pitch=1.289 | low=null
```

两层实例同时存在，按档位分配音量；轮式仍走单层（此例 gear=2、vol=0.503、pitch=1.289 正常工作）。


### 10.5 关闭坦克履带行走音

坦克移动时原本还会叠一层 `track_vehicle_step`（SBW 的履带滚动声），与新的双层引擎音重复。
已用开关关掉：

```java
// VehicleAudioManager
private static final boolean TRACK_MOVEMENT_LAYER_ENABLED = false;
```

改成 `true` 即可恢复。关闭时会对已存在的坦克实例立即 `stopNow()` 并从 map 移除；轮式的滚动音不受影响。

> **后续（见 11.5.1）**：这个开关已改名为 `MOVEMENT_LAYER_ENABLED` 并**对轮式一并关闭**——
> 现在的行为是任何载具都不再有行走层（轮胎压地声也去掉了）。

### 10.6 分层实例按档位创建

顺带修掉一个浪费：LOW / HIGH 两层原来只要 `audible` 就会建，导致静音层被反复「淡出 → 停止 → 重建」。
现在只在对应档位区间内创建：

```
LOW   仅 gear <= 0 时创建（怠速 + 一档）
HIGH  仅 gear >= 1 时创建（一档之后）
```

实测（坦克行驶中，档位 2）：

```
id=14:ztz99a type=TRACK gear=2 power=0.92 speed=0.678 driver=true audible=true
  | main=TRACK_HIGH vol=0.529 tgt=0.534 pitch=1.100
  | low=TRACK_LOW（权重 0，淡出后停止，不再重建）
movement=1   ← 只剩轮式那一条，坦克不再有履带层


### 10.7 分档参考载具数据的速度值（统一 5 档）

**先回答：物理速度上限从来不是统一的。** SBW 的 `VehicleEngineUtils.trackEngine/wheelEngine` 里：

```java
targetSpeed = power > 0 ? maxForwardSpeedRate  * (1 + xRot / 60)
                        : maxBackwardSpeedRate * (1 - xRot / 60);
vehicle.setTargetSpeed(targetSpeed);
```

速度上限就是每辆车 json 里的 `EngineInfo.MaxForwardSpeedRate`（受坡度修正）。
107 辆地面载具的取值有 30 种，从 0.1 到 1.64，换算约 **6 ~ 100 km/h**。

本轮把**音效分档**改成跟这个数据走（不影响物理）：

```
TopKmh = MaxForwardSpeedRate × 20 t/s × 3.6 × 0.85（摩擦达成率）
档位   = 统一 5 档，档宽 = TopKmh / 5
```

| 载具 | MaxForwardSpeedRate | 音效 TopKmh | 档宽 |
|---|---:|---:|---:|
| Churchill VII | 0.35 | 21 | 4.3 km/h |
| ZTZ99A / VT4B | 0.85 | 52 | 10.4 km/h |
| CM34 | 1.10 | 67 | 13.5 km/h |
| Humvee TOW | 1.50 | 92 | 18.4 km/h |
| CAV | 1.64 | 100 | 20.0 km/h |

实测（同一时刻的 4 辆车）：

```
id=2:cm34      type=WHEEL gear=0/5 top=67
id=3:humveetow type=WHEEL gear=0/5 top=92
id=4:vt4b      type=TRACK gear=0/5 top=52
id=14:ztz99a   type=TRACK gear=4/5 top=52 power=0.88 speed=0.699 | main=TRACK_HIGH vol=0.548 pitch=1.137
```

换挡点（层切换点）随车变化：ZTZ99A 约 10.4 km/h 进一档、20.8 km/h 进二档……
低速车（Churchill）4.3 km/h 就换一档，高速车（CAV）20 km/h 才换一档。


### 10.8 修正「越减速越轻、到 0 才切怠速」

旧实现两个毛病：

1. **按档位硬切**：`firstGear = gear <= 0`，也就是车速降到一档顶（ZTZ99A 约 10 km/h）才把 HIGH 归零、LOW 拉满，
   在此之前只有 HIGH 层在响，减速过程中它一路降音高，听感就是「越慢越小、最后才换怠速」。
2. **音量跟油门**：HIGH 层 `0.65 + 0.35 × power`，松油门直接掉 35%，进一步放大「变轻」的错觉。

改成**按转速归一化连续交叉**：

```java
cross = smoothstep(0.30, 0.50, rpmNorm);   // 0 = 全低转层, 1 = 全高转层
level = 0.88 + 0.12 × min(power,1);        // 固定底 0.88，油门只加 12%
LOW  gain = (1 - cross) × level;
HIGH gain =      cross  × level;           // 两层之和恒等于 level
```

数学校验（满油门，norm 从 0 到 1）：

| rpmNorm | LOW gain | HIGH gain | 合计 | LOW pitch | HIGH pitch |
|---:|---:|---:|---:|---:|---:|
| 0.0 | 1.000 | 0.000 | 1.000 | 0.860 | 0.980 |
| 0.2 | 1.000 | 0.000 | 1.000 | 0.950 | 0.980 |
| 0.3 | 1.000 | 0.000 | 1.000 | 0.995 | 0.980 |
| 0.4 | 0.500 | 0.500 | 1.000 | 1.040 | 0.980 |
| 0.5 | 0.000 | 1.000 | 1.000 | 1.040 | 1.017 |
| 0.7 | 0.000 | 1.000 | 1.000 | 1.040 | 1.090 |
| 1.0 | 0.000 | 1.000 | 1.000 | 1.040 | 1.200 |

合计恒为 1.000 —— 换层过程中总音量不下陷；交叉发生在 0.30~0.50 的转速区间（不是车速到 0）。

实例创建条件同步放宽到交叉带两侧：`LOW: norm <= 0.55`、`HIGH: norm >= 0.25`，
保证换层时两层都已经在播，不会出现「前一个停了后一个还没建」的空档。

轮式单层同样去掉油门权重：`0.88 + 0.12 × power`。


### 10.9 修正「一档到怠速之间有一段没声音」

三个叠加原因：

1. **两层按转速条件建停**：旧代码 LOW 层只在 `norm <= 0.55` 才建。减速时这一层是新建的，
   音量要从最小值淡入（0.25 系数约 20 tick = 1 秒），而同一时间 HIGH 层正在淡出 —— 这一段两层都很轻，听起来就是没声音。
2. **转速公式到不了真怠速**：`target = idle + range × lerp(inGear,0.42,1.0) × (0.55 + 0.45·power)`，
   停车（车速 0、power 0）时算出来 norm = 0.231，永远不是 0，"怠速声"其实一直在中间转速上。
3. **档内进度每换一档归零**：`inGear = (kmh - gear·span) / span` 在跨档瞬间为 0，转速掉到接近怠速再爬。

修法：

| 改动 | 说明 |
|---|---|
| 两层**常驻** | 坦克只要 audible 就同时建 LOW + HIGH；静音只压到最小非零值，**不再 stop**。唯一 stop 来源是实体移除 / 掉出预算 |
| 转速 = 车速项 + 油门项 | `speedTerm = motion × (0.35 + 0.65·inGear) × 0.55`，`loadTerm = min(power,1) × 0.45` |
| 档内进度 0.35 起算 | 换挡后回落到 35% 再爬，不再掉到怠速 |
| 分层交叉改用车速比 | `cross = smoothstep(0.27, 0.43, kmh / TopKmh)`，单调不震荡 |

为什么第 4 条重要：之前用「转速归一化」做交叉，而档内进度每换一档都会从 0 重来，
导致**每换一档就切回低转层**的抖动。车速比是单调的，跨档不会来回切。

数值验证（ZTZ99A，TopKmh 52，5 档）：

| 场景 | km/h | gear | 车速比 | cross | LOW | HIGH | LOW pitch | HIGH pitch |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| 怠速 | 0 | 0 | 0.000 | 0.00 | 1.00 | 0.00 | 0.86 | 0.98 |
| 一档内 | 5 | 0 | 0.096 | 0.00 | 1.00 | 0.00 | 1.02 | 0.98 |
| 一档顶 | 10.4 | 1 | 0.200 | 0.00 | 1.00 | 0.00 | 0.95 | 0.98 |
| 二档 | 15 | 1 | 0.288 | 0.04 | 0.96 | 0.04 | 1.04 | 1.04 |
| 三档 | 26 | 2 | 0.500 | 1.00 | 0.00 | 1.00 | 1.03 | 0.98 |
| 顶速 | 52 | 4 | 1.000 | 1.00 | 0.00 | 1.00 | 1.04 | 1.20 |

即：一档内全程 LOW（`tank_engine_low`），二档开始交叉，三档以上全 HIGH（`tank_engine_high`）；
减速时反向平滑，两层始终在播，不存在空档。


### 10.10 「怠速声只在 0 速出现」的真正原因：音高映射

两层其实一直在播（上一节已改成常驻），问题在**音高**：

- 旧代码低转层音高用「转速归一化」：`lerp(rpmNorm / 0.4, 0.86, 1.04)`；
- 而转速归一化在低速段涨得极快（5 km/h 就到 0.36、一档顶 0.55），
- 于是 3051 这条怠速素材**一动起来就被升调 20%**，听感上「怠速声只在 0 速存在」。

修法：

| 改动 | 说明 |
|---|---|
| 音高改用车速比 | `LOW: lerp((speedNorm - 0.04) / 0.31, 0.86, 0.96)`（怠速静区 0~2 km/h 完全不变调） |
| 高转层音高 | `HIGH: lerp((speedNorm - 0.35) / 0.65, 0.96, 1.18)` |
| 音量拉平 | `level = 0.92 + 0.08 × power`，几乎恒定，转速感只由音高表达 |

数值（ZTZ99A，TopKmh 52）：

| km/h | 车速比 | cross | LOW vol | HIGH vol | LOW pitch | HIGH pitch |
|---:|---:|---:|---:|---:|---:|---:|
| 0 | 0.000 | 0.00 | 0.968 | 0.000 | 0.860 | 0.960 |
| 2 | 0.038 | 0.00 | 0.968 | 0.000 | 0.860 | 0.960 |
| 5 | 0.096 | 0.00 | 0.968 | 0.000 | 0.878 | 0.960 |
| 10.4（一档顶） | 0.200 | 0.00 | 0.968 | 0.000 | 0.912 | 0.960 |
| 14 | 0.269 | 0.00 | 0.968 | 0.000 | 0.934 | 0.960 |
| 18 | 0.346 | 0.46 | 0.519 | 0.449 | 0.959 | 0.960 |
| 22 | 0.423 | 0.99 | 0.005 | 0.963 | 0.960 | 0.985 |
| 52 | 1.000 | 1.00 | 0.000 | 0.968 | 0.960 | 1.180 |

即：**0~14 km/h 全程是同一条 3051，音高只从 0.860 升到 0.934（+8.6%）**，
怠速音色在整段低速都清晰存在；14~22 km/h 交叉到 3047；22 km/h 以上全是 3047。


### 10.11 起步：怠速段音量由小变大、音高升高，衔接后续档位

上一版怠速段「音量恒定 0.92~1.0、音高只升 6%」，听感是「怠速没怎么变化，然后就没了」。
改成**起步爬升**：

| 项 | 旧 | 新 |
|---|---|---|
| 低转层音量 | `0.92 + 0.08·power`（几乎恒定） | `0.72 → 1.00`（按车速比线性上升） |
| 低转层音高 | 0.86 → 0.96（+12%） | **0.86 → 1.08（+26%）** |
| 交叉带 | 车速比 0.27~0.43（二档中段才换） | 车速比 0.17~0.23（**一档顶就换**） |
| 高转层接手 | 音高 0.96 起 | **1.06 起**（与低转层顶部 1.08 基本无缝） |

数值（ZTZ99A，TopKmh 52，满油门附近）：

| km/h | gear | 车速比 | cross | LOW vol | HIGH vol | 合计 | LOW pitch | HIGH pitch |
|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| 0 | 0 | 0.000 | 0.00 | 0.713 | 0.000 | 0.713 | 0.86 | 1.06 |
| 2 | 0 | 0.038 | 0.00 | 0.766 | 0.000 | 0.766 | 0.88 | 1.06 |
| 5 | 0 | 0.096 | 0.00 | 0.846 | 0.000 | 0.846 | 0.95 | 1.06 |
| 8 | 0 | 0.154 | 0.00 | 0.926 | 0.000 | 0.926 | 1.02 | 1.06 |
| 10.4（一档顶） | 1 | 0.200 | 0.50 | 0.495 | 0.495 | **0.990** | 1.08 | 1.06 |
| 13 | 1 | 0.250 | 1.00 | 0.000 | 0.990 | **0.990** | 1.08 | 1.07 |
| 26 | 2 | 0.500 | 1.00 | 0.000 | 0.990 | 0.990 | 1.08 | 1.11 |
| 52 | 4 | 1.000 | 1.00 | 0.000 | 0.990 | 0.990 | 1.08 | 1.20 |

即：怠速 0.71 音量 / 0.86 音高 → 一档顶 1.00 音量 / 1.08 音高（音量 +40%、音高 +26%），
交叉带只有 ±1.5 km/h 宽，一档顶完成交接，高转层以 0.99 / 1.06 接手，音量不掉、音高不跳。
```
```




---

## 11. 转速与音效：按 MaxForwardSpeedRate 分配的 6 档模型（2026 重写）

> 旧的「MachineMax 逐挡预测扭矩」方案（`VehicleGearbox` / `VehicleGearboxLoader` / `VehicleAudioProfile` 双层分层音）**已整体删除**。
> 现在是纯比例模型：一条转速曲线 + 一套按顶速等分的挡位，所有参数都能在载具 JSON 里覆盖。

### 11.1 三个类

| 类 | 职责 |
|---|---|
| `client/audio/VehicleAudioSpec` | 纯数据 + 纯函数：顶速换算、挡位分配、转速曲线、转速→音高。不引 MC 类型，可离线单测 |
| `client/audio/VehicleAudioSpecLoader` | 扫 `data/<ns>/sbw/vehicles/*.json` 的 `EngineInfo.EngineAudio` 块，覆盖默认值 |
| `client/audio/VehicleRpm` | 每 tick 状态机：读油门/车速 → 出转速、挡位、音高、音量；持 `SoundEvent` |
| `client/audio/EngineLoopSound` | 单层循环音，只把转速换成音高播出去 |
| `client/audio/VehicleAudioManager` | 实例预算（最近 8 辆）、发声判定、回收、诊断日志 |

### 11.2 速度基准：`EngineInfo.MaxForwardSpeedRate`

```
顶速(km/h) = MaxForwardSpeedRate × 20 tick/s × 3.6 × 0.85（实际达成率）
```

ZTZ99A 的 `MaxForwardSpeedRate = 0.85` → 顶速 **52.0 km/h**。换皮车改这个字段，换挡点与红线音高自动跟着走：

| MaxForwardSpeedRate | 顶速 | 挡宽（6 档） |
|---:|---:|---:|
| 0.35 | 21.4 km/h | 3.57 km/h |
| 0.50 | 30.6 km/h | 5.10 km/h |
| 0.85 | 52.0 km/h | 8.67 km/h |
| 1.20 | 73.4 km/h | 12.24 km/h |
| 1.64 | 100.4 km/h | 16.73 km/h |

### 11.3 挡位与转速曲线

履带默认 **6 前进挡 + 1 倒挡**，挡宽 = 顶速/6；第 i 挡（0 起）跨 `span×i ~ span×(i+1)`。

换挡落点**以 1500 为基础逐挡抬高**（`shift_down_rpm = 1500`、`shift_down_rpm_step = 225`）：

```
挡底车速 = span × 挡序
挡内进度 = (车速 − 挡底车速) / span
落点     = 1 挡/倒挡 → 怠速(1000)
           其余挡   → 1500 + (挡序 − 1) × 225
rpm      = 落点 + (3000 − 落点) × 挡内进度
rpm      = max(rpm, 怠速 + 油门 × 300)     // 停车轰油
rpm      = clamp(rpm, 1000, 3000)
```

ZTZ99A（顶速 52.02，挡宽 8.67 km/h）：

| 挡位 | 挡底车速 | 换挡落点 | 落点音高 | 顶部音高 | 掉幅 |
|---:|---:|---:|---:|---:|---:|
| 1 | 0.00 | 1000（怠速） | 0.70 | 1.20 | — |
| 2 | 8.67 | **1500** | 0.83 | 1.20 | 1500 |
| 3 | 17.34 | 1725 | 0.88 | 1.20 | 1275 |
| 4 | 26.01 | 1950 | 0.94 | 1.20 | 1050 |
| 5 | 34.68 | 2175 | 0.99 | 1.20 | 825 |
| 6 | 43.35 | 2400 | 1.05 | 1.20 | 600 |

逐 tick 加速（0.04 km/h/tick，换挡 lerp 0.45）实测换挡点：

```
换到 2 挡 @  8.68 km/h：落点 1502，1 tick 后 2285 转 / 音高 1.57
换到 3 挡 @ 17.36 km/h：落点 1728，1 tick 后 2398 转 / 音高 1.64
换到 4 挡 @ 26.04 km/h：落点 1954，1 tick 后 2505 转 / 音高 1.70
换到 5 挡 @ 34.72 km/h：落点 2179，1 tick 后 2611 转 / 音高 1.77
换到 6 挡 @ 43.36 km/h：落点 2401，1 tick 后 2713 转 / 音高 1.83
```

每挡都是「落到落点 → 爬到 3000」的锯齿；换挡瞬间音高从 1.20 砸下去，lerp 0.45 大约 3~5 tick 到位。
把 `shift_down_rpm_step` 改成 0，就是所有挡统一砸 1500（掉幅最大、最夸张）；改大则高挡越来越平缓。

### 11.3.1 轮式：5 前 1 倒，红线 7000

轮式用的是同一套公式，只是红线提到 **7000 转**（怠速 800）。换挡落点仍是
`shift_down_rpm = 1500`、`step = 225`（占红线 21%~34%，比履带的 50% 更深，锯齿更夸张）。

以顶速 100.4 km/h（`MaxForwardSpeedRate = 1.64`）为例：

| 挡位 | 挡底车速 | 换挡落点 | 落点音高 | 顶部 |
|---:|---:|---:|---:|---:|
| 1 | 0.0 | 800（怠速） | 0.70 | 7000 / 1.20 |
| 2 | 20.1 | 1500 | 0.76 | 7000 / 1.20 |
| 3 | 40.1 | 1725 | 0.77 | 7000 / 1.20 |
| 4 | 60.2 | 1950 | 0.79 | 7000 / 1.20 |
| 5 | 80.3 | 2175 | 0.81 | 7000 / 1.20 |

满油门扫速（音高每挡从 ~0.78 冲到 1.20，换挡掉 0.40 以上）：

```
 0.0 km/h  1 挡  1100 转  音高 0.72
10.0 km/h  1 挡  3900 转  音高 0.95
20.1 km/h  1 挡  7000 转  音高 1.20   ← 升 2 挡
30.1 km/h  2 挡  4250 转  音高 0.98
40.1 km/h  2 挡  7000 转  音高 1.20
...
100.4 km/h 5 挡 7000 转  音高 1.20
```

想让轮式的落点也占到红线的 50%（和履带同形），把 `WHEEL` 的
`shiftDownRpm` 改成 3500、`shiftDownRpmStep` 改成 525。

### 11.4 音高锚点

| 转速 | 音高 |
|---:|---:|
| 1000（怠速） | **0.70** |
| 3000（红线） | **1.20** |

`pitch = 0.7 + (rpm − 1000) / 2000 × 0.5`，夹在 Minecraft 合法的 0.5~2.0（整段跨度 1.71 倍）。
音高由**插值后的转速**换算（`rpmLerp`），不会出现每 tick 跳台阶的"电子音"。

静止时：油门 0 → 1000 转 / 0.70；油门满 → 1300 转 / 0.775（空挡轰油）。

### 11.5 默认音效

| 传动 | 事件 | 素材 | 说明 |
|---|---|---|---|
| Track | `dragonrise_reforge:tank_engine_high` | `vehicle/tank_engine_high.ogg`（7.70 s） | 全部履带车共用 |
| Wheel | `dragonrise_reforge:wheel_engine_3057` | `vehicle/wheel_engine_3057.ogg`（7.50 s） | 全部轮式车共用 |

两条都是 64 格衰减、非流式；轮式这条由 `训练模型/tanks_engines#3057.wav`（7.80 s / 44.1 kHz 立体声 / mean −12.5 dB、max −0.2 dB）处理而来：

```
混单声道 → 音量 −3 dB → 0.3 s 首尾交叉淡化（无缝循环）→ libvorbis q5 / 44.1 kHz
产物：7.50 s，73 KB，mean −13.0 dB / max −0.6 dB
```

加了轮式之后，**载具数据里的 `EngineSound` 对两种传动都不再生效**（只有在 JSON 里写 `EngineInfo.EngineAudio.sound` 才能覆盖）。

### 11.5.1 行走层（履带滚滚 / 轮胎压地）已关闭

`VehicleAudioManager.MOVEMENT_LAYER_ENABLED = false`：`MovementLoopSound`
（履带 `track_vehicle_step`、轮式 `wheel_vehicle_step`）不再创建，任何载具都只有引擎层。
该类保留着，把常量改回 `true` 就能恢复。

### 11.6 载具 JSON 接口

以下字段写在载具的 `EngineInfo` 对象内，全部可选。

```json
"EngineAudio": {
  "idle_rpm": 1000,
  "max_rpm": 3000,
  "forward_gears": 6,
  "reverse_gears": 1,
  "pitch_idle": 0.7,
  "pitch_max": 1.2,
  "throttle_rpm_boost": 300,
  "shift_down_rpm": 1500,
  "shift_down_rpm_step": 225,
  "steer_droop": 0.35,
  "steer_speed_floor": 0.25,
  "sound": "dragonrise_reforge:tank_engine_high"
}
```

| 键 | 默认（履带 / 轮式） | 说明 |
|---|---|---|
| `idle_rpm` | 1000 / 800 | 怠速转速，静止时的下限 |
| `max_rpm` | 3000 / **7000** | 红线转速，满速时的上限（轮式已提到 7000） |
| `forward_gears` | 6 / 5 | 前进挡数，决定挡宽 = 顶速 / 挡数 |
| `reverse_gears` | 1 / 1 | 倒挡数，倒挡转速到顶的车速 = 挡宽 × 该值 |
| `pitch_idle` | 0.7 | 怠速音高 |
| `pitch_max` | 1.2 | 红线音高 |
| `throttle_rpm_boost` | 300 | 停车轰油能抬起的转速 |
| `shift_down_rpm` | 1500 | 换挡落点基准（2 挡落在这里） |
| `shift_down_rpm_step` | 225 | 每升一挡落点抬高多少；0 = 所有挡都砸 1500 |
| `steer_droop` | 0.35 / 0.30 | 满舵吃掉多少红线区间（转向掉转） |
| `steer_speed_floor` | 0.25 / 0.30 | 怠速时的转向速度倍率（1 = 转速不影响转向） |
| `sound` | 履带 tank_engine_high；轮式走回退链 | 引擎循环音事件 id |

非法值（`max_rpm ≤ idle_rpm`、`forward_gears < 1`、音高非正）会打 warn 并回退该传动类型的默认参数，不影响载具自身数据。

加载器在 `ClientEventHandler#registerReloadListeners` 注册，F3+T 重载资源包后 `revision()` 变化，
正在跑的载具会在下一 tick 换上新参数，不用重进世界。

### 11.7 诊断

每 200 tick 打一行 `[DR-AUDIO]`，含 `top / gear / rpm / pitch / power / vol / tgt`：

```
[DR-AUDIO] budget=1 engines=1 movement=0 | id=123:dragonrise_reforge:ztz99a type=TRACK top=52
 gear=3/6 rpm=2250 pitch=1.55 power=1.00 | snd=vol=0.600 tgt=0.600 pitch=1.550;
```


### 11.8 HUD：左下角实时转速

`mixin/VehicleHudOverlayRpmMixin` 注入官方 `VehicleHudOverlay#renderSpeedInfo` 的 TAIL，
在「XX KM/H」右侧补「2250 RPM 3」：

```
0 KM/H   2250 RPM 3        ← 白色转速 + 绿色挡位，与车速同一行
```

- 坐标沿用官方的 `85, screenHeight - 22 - armorPlateHeight`，所以 GUI Scale、窗口尺寸、
  护甲板 HUD 的高度补偿都自动对齐；
- 数值取 `VehicleRpm#rpmLerp(partialTick)`（每 tick 更新、每帧插值），与声音同源；
- 只在 `EngineType` 为 Track / Wheel 时显示，其它载具（船/飞机）不显示；
- 想挪到车速文字的**正下方**（红框那格），把 `RPM_LINE_OFFSET` 从 0 改成 10——
  那一行是 `renderHoverInfo` 的交互提示位，只在看向可交互方块时会被占用。


### 11.9 音量链路与一个坑：不要用 `VehicleEntity#getEngineSoundVolume()`

引擎音量只经过三处：

| 位置 | 作用 |
|---|---|
| `VehicleRpm#update` | `volume = staticVolume × (0.85 + 0.15·|power|)` —— 唯一的音量来源 |
| `EngineLoopSound#tick` | `targetVolume = audible ? rpm.volume() : 0`，每 tick `lerp 0.25` 平滑，下限 `0.002`（避免 SoundEngine 因 0 音量丢弃实例） |
| `VehicleAudioManager#shouldBeHeard` | 是否发声：玩家在车内 / 有乘客 / 有油门 / 还在滑行，任一成立即 true。驾驶时恒真，不影响音量 |

**坑**：早期版本把 `VehicleEntity#getEngineSoundVolume()` 当作音量基准，这是错的。
javap 出来的实现（`VehicleEntity#getEngineSoundVolume`）：

```java
case TRACK:  return max(|POWER|, |1.4 × DELTA_ROT|) × EngineInfo.EngineSoundVolume;
case 3:      return getSynchedPropellerRot() * base;      // 直升机
default:     return |POWER| * base;
```

它**本身已经乘过一次油门**（SBW 自己的引擎音就是这么设计的）。我们再乘一次
`(0.72 + 0.28·power)`，等于油门被平方衰减：点着 W 把车速吊在 1 km/h 时
`POWER ≈ 0.05` → `0.05 × 0.6 × 0.73 ≈ 0.022`，几乎静音。

现在改用**静态**的 `EngineInfo#getEngineSoundVolume()`（JSON 里的 `EngineInfo.EngineSoundVolume`，
ZTZ99A = 0.6），油门项收窄成 0.85~1.0：

| 工况 | 旧音量 | 新音量 |
|---|---:|---:|
| 1 km/h 点油门怠速 | 0.022 | **0.516** |
| 满油门 | 0.6 | 0.600 |
| 完全松油门滑行 | 0.43 | 0.510 |

诊断日志现在会把基准一起打出来，方便判断"这辆车为什么轻"：

```
[DR-AUDIO] ... vol=0.52(base 0.60) | snd=vol=0.520 tgt=0.520 pitch=0.70;
```

想整体调响/调轻：改载具 JSON 的 `EngineInfo.EngineSoundVolume`（每车独立），
或改 `VehicleRpm` 里 `0.85 + 0.15·power` 这对系数（全局）。


### 11.10 转向负载：打方向会掉转、会变响

车体每 tick 的偏航角变化就是转向强度（客户端自己算，不依赖 SBW 内部字段）：

```
DeltaYaw = |wrapDegrees(yaw − lastYaw)|                      // 度/tick
steer    = lerp(0.18, steer, clamp(DeltaYaw / 1.2, 0, 1))    // 1.2°/tick = 满舵
drops    = 怠速 × 0.18 × steer  +  max(0, rpm − 怠速) × steer_droop × steer
rpm      = max(怠速 × 0.82, rpm − drops)
volume   = 基础音量 × (1 + 0.12 × steer)
```

两段叠加，**怠速段也掉**（这一条是原地转向能听见的关键）：

| 段 | 掉幅 | 1000 转时 |
|---|---|---:|
| 怠速段 `IDLE_STEER_DROOP = 0.18` | 固定比例，与 `steer_droop` 无关 | 满舵 1000 → 820 |
| 怠速以上 | `steer_droop` 默认 0.35（履带）/ 0.30（轮式） | 3000 → 2119 |

音高映射同时允许 `t` 取负（下限 −0.20），否则 820 转和 1000 转在听觉上完全一样：

| 转速 | 音高 |
|---:|---:|
| 1000（怠速） | 0.700 |
| 900 | 0.675 |
| 820（怠速满舵） | 0.655 |
| 700 | 0.625 |

ZTZ99A 实测（满油门、满舵 vs 直行）：

| 车速 | 挡位 | 直行 | 满舵 | 掉转 | 掉音高 |
|---:|---:|---:|---:|---:|---:|
| 0.0（怠速，油门 0） | 1 | 1000 / 0.70 | **820 / 0.66** | **180** | **0.05** |
| 0.0（轰油 1.0） | 1 | 1300 / 0.78 | 1015 / 0.70 | 285 | 0.07 |
| 4.0 | 1 | 1923 / 0.93 | 1420 / 0.81 | 503 | 0.13 |
| 17.4 | 3 | 1734 / 0.88 | 1297 / 0.77 | 437 | 0.11 |
| 26.0 | 3 | 2999 / 1.20 | 2119 / 0.98 | 880 | 0.22 |
| 43.4 | 6 | 2403 / 1.05 | 1732 / 0.88 | 671 | 0.17 |
| 52.0 | 6 | 2999 / 1.20 | 2119 / 0.98 | 880 | 0.22 |

诊断日志新增 `steer=` 字段：

```
[DR-AUDIO] ... rpm=1932 pitch=1.36 steer=1.00 vol=0.65(base 0.60) ...
```

不想要转向影响：JSON 里 `"steer_droop": 0`，或在 `VehicleAudioSpec` 里把默认值改 0。
只想调「原地转向掉多少」：改 `VehicleAudioSpec.IDLE_STEER_DROOP`（0.18 → 1000 掉到 820；0.30 → 1000 掉到 700）。
只想调「行驶中掉多少」：改载具 JSON 的 `steer_droop`。


### 11.11 转速 → 转向速度：低转打方向变慢

履带车的转向靠转向机构/液压泵吃发动机功率，转速低时转得慢。SBW 的转向角速度来自数据字段
`EngineInfo.SteeringSpeed`，在 `VehicleEngineUtils.trackEngine / wheelEngine` 里读一次后参与 yaw 增量。

`mixin/VehicleEngineUtilsSteerSpeedMixin` 把这次读取重定向为：

```
SteeringSpeed = 原值 × steerSpeedFactor(rpm)
steerSpeedFactor = steer_speed_floor + (1 − steer_speed_floor) × 转速归一化
```

履带 `steer_speed_floor = 0.25`：怠速时只有红线的 25%，红线时 100%。

| 转速 | 转向速度倍率 |
|---:|---:|
| 1000（怠速） | 0.250 |
| 1300（原地轰油） | 0.363 |
| 1500（2 挡落点） | 0.438 |
| 2000 | 0.625 |
| 2500 | 0.813 |
| 3000（红线） | 1.000 |

满油门各工况的即时倍率（注意换挡后立刻变慢、随后爬升）：

| km/h | 挡位 | 转速 | 转向倍率 |
|---:|---:|---:|---:|
| 0.0 | 1 | 1300 | 0.36 |
| 4.0 | 1 | 1923 | 0.60 |
| 8.7 | 2 | 1505 | 0.44 |
| 17.4 | 3 | 1734 | 0.53 |
| 26.0 | 3 | 2999 | 1.00 |
| 34.7 | 5 | 2177 | 0.69 |
| 43.4 | 6 | 2403 | 0.78 |
| 52.0 | 6 | 2999 | 1.00 |

**两端一致**：倍率由「车速 + 油门 + EngineInfo」算出的确定性函数（`VehicleRpm.instantRpm`），
不依赖客户端 ticker，服务端与客户端得到同一个值，不会两侧预测打架。为此
`VehicleAudioSpecLoader` 也在服务端注册了一份（`AddReloadListenerEvent`）。

**负反馈防护**：转向变慢会让「车体偏航差分」变小，如果直接拿它当转向强度，
就会形成「转得慢 → 检测到的转向小 → 掉转少 → 转速回升 → 转得快」的抖振。
所以检测时把倍率除掉（`steerNorm = 阈值 × 倍率`），还原"打方向的意图"。

**开关**：JSON `"steer_speed_floor": 1` 关闭（倍率恒为 1），`0.25` 是最强档（怠速 4 倍慢）。
换算：`floor = 0.5` → 怠速慢一倍，`floor = 0` 会被夹到 0.05。


### 11.12 换挡顿挫：升挡 0.40 s / 降挡 0.30 s

挡位一变，服务端在接下来一段时间里对车速施加衰减：

| 方向 | 时长 | 掉速 | 每 tick 系数 |
|---|---|---|---|
| 升挡 | **8 tick（0.40 s）** | 16% | 0.97844 |
| 降挡 | **6 tick（0.30 s）** | 5% | 0.99149 |

```
升挡 50 km/h → 47.87 → 45.83 → 43.87 → 42.00（掉 8.0）
升挡 20 km/h → 19.15 → 18.33 → 17.55 → 16.80（掉 3.2）
升挡  3 km/h →  2.87 →  2.75 →  2.63 →  2.52（掉 0.48）
降挡 50 km/h → 49.15 → 48.32 → 47.50（掉 2.5）
```

冷却必须**长于**顿挫本身，否则上一顿还没播完就叠下一顿：

| 常量 | 值 | 说明 |
|---|---|---|
| `COOLDOWN_TICKS` | 16（0.8 s） | 升挡后冷却，顿挫 8 tick 结束后还剩 8 tick |
| `DOWNSHIFT_GRACE_TICKS` | 12（0.6 s） | 降挡后冷却，剩 6 tick |

**为什么是逐 tick 乘系数而不是一刀砍**：一次性砍会在速度曲线上留台阶，配合 SBW 的插值看起来像瞬移；
摊到 8 tick 才是"顿一下"。窗口结束时设 `hurtMarked`，让服务端立刻把速度同步给客户端。

**滑行补偿会让路**：`VehicleCoast` 检测到 `VehicleShiftJolt.isJolting()` 为真时跳过兜底，
否则松油门滑行时的降挡顿挫会被滑行补偿一口吃掉。

**为什么挂在 `LevelTickEvent` 而不是 mixin `VehicleEntity#tick`**：
`VehicleEntity` 的 `tick` 是从 `Entity` 继承/重写的 MC 方法，运行时名字是 SRG `m_6075_`，
refmap 无法从 mod 类推导出这条映射（试过，生成的 refmap 里没有条目），dev 与 prod 必有一端失效。
事件方案零映射依赖，且天然只在服务端跑。

参数在 [VehicleShiftJolt.java](src/main/java/com/redabysslucia/dragonrise_reforge/util/VehicleShiftJolt.java)：

| 常量 | 值 | 作用 |
|---|---|---|
| `JOLT_TICKS` | 8 | 升挡顿挫时长：6 = 0.30 s，8 = 0.40 s，10 = 0.50 s |
| `UPSHIFT_SPEED_LOSS` | 0.16 | 升挡整个窗口掉多少速度 |
| `DOWNSHIFT_JOLT_TICKS` | 6 | 降挡顿挫时长（0.30 s） |
| `DOWNSHIFT_SPEED_LOSS` | 0.05 | 降挡整个窗口掉多少速度 |
| `COOLDOWN_TICKS` | 16 | 两次升挡顿挫最小间隔；必须大于顿挫时长 |
| `DOWNSHIFT_GRACE_TICKS` | 12 | 降挡后的冷却 |

### 11.13 服务端安全：`VehiclePowertrain`

转向倍率与换挡顿挫都在**服务端**跑，而 `VehicleRpm` 里有 `net.minecraft.client.Minecraft`
（`tickAll` 的参数），在专用服务器上加载会 `NoClassDefFoundError`。
所以把纯计算抽到了 `util/VehiclePowertrain`：

| 方法 | 用途 |
|---|---|
| `specFor / topKmh / maxForwardSpeedRate` | 取参数与速度基准 |
| `signedMps / isReverse / instantGear / gearKey` | 车速与挡位（`gearKey` 把倒挡编码成负数，能识别 R1↔1 的换挡） |
| `instantRpm / steerSpeedFactor` | 即时转速与转向倍率 |

该类只依赖 SBW 数据类 + 原版实体/向量 + 纯数据的 `VehicleAudioSpec`，**零客户端依赖**。
`VehicleRpm` 与两个物理 mixin 都改为委托它。


### 11.14 上坡降挡拉高转

坡度取「垂直速度 / 水平速度」（0.25 = 25% 坡，下坡为负），纯同步量，两端一致：

```
坡度 ≤ 10%          → 不降挡
10% ~ 40%           → 线性映射，最多往下压 2 挡
坡度 ≥ 40%          → 降满 2 挡
挡位 = clamp(平路挡位 − 降挡数, 0, 前进挡数 − 1)
```

挡位一低，`rpmFor` 里的「该挡顶速」就变小，同一车速下转速被顶高 —— 这就是"爬坡降挡拉高转"。

| 坡度 | 降挡数 |
|---:|---:|
| ≤ 10%（含下坡） | 0 |
| 20% | 1 |
| 30% | 1 |
| ≥ 40% | 2 |

实测（ZTZ99A，顶速 52.02 km/h）：

**10 km/h 爬 30% 坡**

| 路况 | 挡位 | 转速 | 音高 |
|---|---|---:|---:|
| 平路 | 2 挡 | 1730 | 0.88 |
| 爬坡 | **1 挡** | **3000** | **1.20** |

**26 km/h（平路已在 3 挡顶 2999 转）**

| 坡度 | 挡位 | 转速 |
|---:|---:|---:|
| 0% | 3 挡 | 2999 |
| 20% | 2 挡 | 3000 |
| 50% | 1 挡 | 3000 |

这里转速顶到 3000 是**上限饱和**——平路时这一挡本来就在红线附近，再降挡也只会被夹在红线。
低速爬坡（上方 10 km/h 那组）才是这个特性最明显的场景。

**联动**：
- 挡位变化会触发 11.12 的换挡顿挫（爬坡换挡本来就该顿）；
- 挡位变化同时影响 HUD 挡名、音高、转向速度倍率（都是同一个 `VehiclePowertrain.instantGear`）。

参数在 [VehicleAudioSpec.java](src/main/java/com/redabysslucia/dragonrise_reforge/client/audio/VehicleAudioSpec.java)：

| 常量 | 值 | 作用 |
|---|---|---|
| `CLIMB_DEADZONE` | 0.10 | 低于这个坡度不降挡 |
| `CLIMB_FULL` | 0.40 | 达到这个坡度降满档 |
| `CLIMB_MAX_DOWN_SHIFT` | 2 | 最多降几挡 |


### 11.15 滑行（溜车）与顿挫的重新分工

之前"撒开 W 车立刻停"的真正原因是**顿挫**：滑行时挡位会连续往下跳，每跳一次按升挡的强度掉 16%，
几次就把动量啃光了。现在两者分工：

| 场景 | 顿挫强度 | 时长 |
|---|---|---|
| 升挡 | **16%** | 8 tick（0.40 s） |
| 降挡 | **5%** | 6 tick（0.30 s） |

降挡的顿挫保留（换挡该有感觉），但不再啃动量。

真正的滑行由新类 [VehicleCoast](src/main/java/com/redabysslucia/dragonrise_reforge/util/VehicleCoast.java) 负责：
SBW 的速度模型是"把速度拉向 `POWER × MaxForwardSpeedRate`"，松油门后目标变 0、车被拽停。
我们在服务端 tick 末尾兜一层：**松油门时**把水平速度兜回"上一 tick × 0.996"，每 tick 只掉 0.4%。

```
50 km/h → 0s:50.0  5s:33.5  10s:22.4  15s:15.0  20s:10.1
20 km/h → 0s:20.0  5s:13.4  10s:9.0   15s:6.0   20s:4.0
```

四个闸门，缺一不可：

| 闸门 | 原因 |
|---|---|
| **任何驾驶输入都不补**（`forward` / `back` / `up` / `down`） | SBW 刹车时 POWER 会掉到 0，只看油门会把刹车当成滑行、每 tick 把速度兜回来——**"刹车失灵"就是这么来的**。sbw_addition 的快速刹车用的是 bit 16（`upInputDown`），所以四个方向都要看 |
| **坡上不补**（\|坡度\| > 2%） | 让 SBW 的重力把车拽住——上不去的陡坡才会停下再往回溜，而不是被惯性硬推上去 |
| **撞到东西不补**（`horizontalCollision`） | 补速度会把车推进方块 |
| **水里不补**（`isInWater`） | 涉水有浮力与流体阻力，交给 SBW |

按键判定用的是 SBW 同步过来的 `FORWARD/BACK/UP/DOWN_INPUT_DOWN`，
服务端和客户端看到的是同一份状态，不需要读本地键盘。

**位映射（SBW `VehicleEntity#processInput` 实测）**：

| bit | 字段 | 备注 |
|---:|---|---|
| 4 | `forwardInputDown` | W |
| 8 | `backInputDown` | S |
| 16 | `upInputDown` | **sbw_addition `QuickDriveBridge` 的"快速刹车"钳在这里** |
| 32 | `downInputDown` | 空/下 |

`QuickDriveBridge.remap(short)` 的做法是"车已经在朝该方向动（点积 > 0.02）→ 清掉方向位、置 bit 16"，
最多 30 tick。它**不经过 `backInputDown`**，只看 W/S 的滑行闸门就会把这种刹车当成滑行抵消掉。

（没有用 `onGround()` 当闸门：SBW 载具走自定义 OBB 碰撞，这个标记不一定维护，
一旦恒为 false 整个滑行就永远不生效。）

参数：

| 常量 | 值 | 作用 |
|---|---|---|
| `COAST_DRAG` | 0.004 | 每 tick 掉速比例；调小溜得更远 |
| `COASTING_POWER` | 0.05 | 低于这个油门算"松油门" |
| `MIN_COAST_SPEED` | 0.0208 格/tick | 低于约 1.5 km/h 不再兜底 |
| `SLOPE_CUTOFF` | 0.02 | 坡度超过 2% 就不接管 |

**上大坡的行为**：坡度 > 2% 时滑行接管被关掉，SBW 的物理接管——动力不足就减速、停住、往回滑。
这一条和 11.14 的"上坡降挡"配合：坡上降挡拉高转，但车速该掉还是掉，不会出现"靠惯性凭空爬坡"。


### 11.16 HUD 挡位：换挡走 N、停住挂 N

物理挡位（`VehiclePowertrain.instantGear`）会因顿挫掉速而抖：升挡 → 掉 16% → 退回上一挡 → 数字"1/2/1/2"。
所以显示层单独放了一台小状态机 [VehicleGearDisplay](src/main/java/com/redabysslucia/dragonrise_reforge/util/VehicleGearDisplay.java)：

| 情况 | 显示 |
|---|---|
| 车速 < 1.5 km/h 且没给油 | **N** |
| 目标挡位与当前显示不同 | 先**连续确认 2 tick**（过滤单 tick 抖动） |
| **升挡**确认通过 | 进 **N**，持续 12 tick（0.60 s，**必须长于**升挡顿挫的 0.40 s） |
| **降挡**确认通过 | 进 **N**，但只 **4 tick（0.20 s）**——是"换挡的一瞬"，不是升挡那种泄压 |
| N 期间目标又变 | 只更新"待挂挡位"，不重新计时（所以不会闪） |
| 升挡挂上后 | 进 **30 tick 压制期**，期间忽略降挡（顿挫掉 16% 会把挡位弹回去） |
| 降挡挂上后 | 只压制 **8 tick**（降挡顿挫仅 5%，压太久 HUD 数字会跟不上减速） |
| 正常行驶 | 真实挡位 `1..6` / `R1..R2` |

| 方向 | 时间线 | N 期间转速 |
|---|---|---|
| 升挡 | 确认 2 tick → **N 12 tick** → 挂挡 → 压制 30 tick | 掉到怠速再爬 |
| 降挡 | 确认 2 tick → **N 4 tick** → 挂挡 → 压制 8 tick | **照常被低挡拉高** |

两个方向的 N 含义不同，靠 `VehicleGearDisplay.isUpshiftNeutral(vehicle)` 区分：
`true` 才允许音效掉到怠速，`false` 只是显示层的一瞬。

#### 降挡为什么会"拉高转速"

挡内曲线是「每挡从落点爬到 3000」，相邻挡在边界处：上一挡进度≈0（落点），下一挡进度≈1（接近 3000）。
所以降挡瞬间转速本来是**跳高**的：

```
3 挡 17.4 km/h（挡底 17.34）：进度 0.007 → 1734 转 / 音高 0.883
降到 2 挡 17.3 km/h（挡底 8.67）：进度 0.995 → 2993 转 / 音高 1.198
拉高 1259 转，音高 +0.31
```

之前降挡也走 N（掉到怠速再爬），这一下"跳高"被空挡掉转吃掉了，所以听起来"退挡不拉高"。
现在的做法：降挡也显示 N（4 tick），但那 4 tick 里 `isUpshiftNeutral` 为 `false`，
音效照常按物理挡位算，再加上 `RPM_LERP_SHIFT`（0.45），3~5 tick 内就把转速推到新挡的高位——
既保留了"换挡的一瞬"，又没有把拉高吃掉。

状态机放在客户端即可（只有 HUD 会读），不需要两端同步；每辆车的状态挂在 `WeakHashMap`，
实体卸载自动回收。

#### 空挡掉转（真车换挡的"呜—"）

HUD 显示 N 的这 0.6 s 里，音效这边也把转速拉回怠速（`VehicleRpm`，可用 `NEUTRAL_IDLE_DIP = false` 关掉）：

```
空挡期间：  target = 怠速 + 油门 × throttle_rpm_boost     // 踩油门只剩空转声
            lerp   = 0.35                                // 快，0.4 s 内掉到怠速附近
出空挡后：  lerp   = 0.25，持续 8 tick                    // 快爬回目标挡转速
平时：      lerp   = 0.12（换挡瞬间 0.45）
```

以 ZTZ99A「3 挡 2500 转 → 升 4 挡（落点 1950）」为例：

| tick | 阶段 | 转速 | 音高 |
|---:|---|---:|---:|
| 0 | 3 挡 2500 | 2500 | 1.075 |
| 1 | 进 N | 1975 | 0.944 |
| 2 | 进 N | 1634 | 0.859 |
| 4 | 进 N | 1268 | 0.767 |
| 8 | N 结束（≈怠速） | **1047** | **0.712** |
| 9 | 出 N 爬升（lerp 0.25） | 1273 | 0.768 |
| 10 | 出 N 爬升 | 1442 | 0.811 |
| 12 | 出 N 爬升 | 1664 | 0.866 |
| 16 | 接近落点（lerp 0.12） | 1871 | 0.918 |

音高 1.075 → 0.712（掉 0.36）→ 回到 0.94，中间那一下就是换挡的"呜—"。
这一段和 11.12 的换挡顿挫（掉 16% 车速）是**同一时刻**发生的，两个感觉叠在一起。


### 11.17 素材扩充：燃气轮机 / 启动音 / 履带滚动 / 换挡咔哒

四条新素材来自 `训练模型/tanks_engines#*.wav`，统一处理成 44.1 kHz 单声道 vorbis：

| 源文件 | 时长 | 处理 | 产物 | 事件 |
|---|---:|---|---|---|
| `#15.wav`（32 kHz 立体声） | 9.60 s | 0.3 s 首尾交叉淡化 + 5 dB → 9.30 s 无缝循环 | `vehicle/gas_turbine_engine.ogg` | `gas_turbine_engine` |
| `#8.wav` | 2.41 s | 一次性，−6 dB | `vehicle/vehicle_engine_start.ogg` | `vehicle_engine_start` |
| `#3089.wav` | 8.00 s | 0.3 s 首尾交叉淡化 −3 dB → 7.70 s 无缝循环 | `vehicle/track_roll.ogg` | `track_roll` |
| `#3150 / #3148 / #3149.wav` | 0.06 / 0.29 / 0.13 s | 一次性，各自配平到 −3 dB | `vehicle/gearbox_shift_1..3.ogg` | `gearbox_shift`（3 个 sample） |

#### 燃气轮机

**完全由载具 JSON 决定，代码里没有任何车型名单。** SBW 数据没有"发动机形式"字段，
所以哪辆车是燃气轮机，就写在它自己的 JSON 里：

```json
{
  "EngineType": "Track",
  "EngineInfo": {
    "EngineAudio": {
      "sound": "dragonrise_reforge:gas_turbine_engine"
    }
  }
}
```

目前写了的 6 辆：

| 载具 | 依据 |
|---|---|
| `m1a1hc` / `m1a2sepv1` / `m1a2sepv2` | AGT1500 燃气轮机 |
| `t80` / `t80b` | GTD-1000 / GTD-1250 |
| `project640` | 计划装 GTD-1250 |

`EngineInfo.EngineAudio` 里的其他字段都可以省略。`PowertrainSpecLoader` 会先用该车 `EngineType` 的默认参数
（Track → 1000~3000 转、6 前 1 倒、0.7~1.2 音高）打底，再用你写的那几个键覆盖，
所以只写 `sound` 就等于"曲线不变，只换素材"。

新增一辆燃气轮机：复制上面两行到它的 JSON，或者在 `VehicleAudioSpecLoader` 文档里挑别的键一起覆盖。

#### 上车启动音（已移除）

> **已按反馈去掉**：`tickMountEdge`、`STARTING_UNTIL` 窗口、「启动音播完再起怠速」的时序全部删除，
> 上车即进入引擎循环音（回到 11.12 之前的行为）。
>
> 资源还留着，方便以后反悔：`vehicle_engine_start.ogg`、`sounds.json` 的 `vehicle_engine_start` 条目、
> `ModSounds` 的注册。要恢复只需在 `VehicleAudioManager#tick` 里重新加一段「坐骑 id 变化 → playOneShot」；
> 要彻底删掉（连资源和事件），说一声即可。
>
> 下面保留原始设计记录，仅供回溯。

#### 履带滚动

`MovementLoopSound` 的履带分支改用 `dragonrise_reforge:track_roll`（事件缺失时退回 SBW 的
`track_vehicle_step`）。行走层开关拆成两个：

```
TRACK_MOVEMENT_LAYER_ENABLED = true     // 履带：开，用新素材
WHEEL_MOVEMENT_LAYER_ENABLED = false    // 轮式：仍关（轮胎压地声按要求去掉）
```

音量/音高仍跟车速：`movementGain = speedNorm × 1.6`、`movementPitch = lerp(speedNorm, 0.92, 1.55)`。

#### 换挡咔哒

`VehicleAudioManager#tickShiftSound` 每 tick 比对物理挡位 key，变化就播一次 `gearbox_shift`。
"随机三选一"交给 MC 的 `sounds.json`：一个事件里配 3 个 `sounds` 条目，播放时游戏自己随机挑；
代码只负责播事件，不用写随机逻辑。音量 0.55、音高 0.92~1.08 再加一点随机。


### 11.18 发声判定：无人车被推不该响

`VehicleAudioManager#shouldBeHeard` 原来有第四条"车速 > 0.02 也算在动"：

```java
return vehicle.getDeltaMovement().horizontalDistance() > MOVING_EPSILON;   // ← 已删除
```

结果是**无人载具被撞、被推、溜坡时也会冒出引擎声**——它有 `DeltaMovement`，但并没有在烧油。

现在只保留三条：

| 条件 | 场景 |
|---|---|
| 玩家骑在这辆车上 | 自己开着，怠速/滑行都要响 |
| `!getPassengers().isEmpty()` | 有人在车上，同理会响 |
| `|getPower()| > 0.01` | 没人但有油门残留（刚下车、引擎余转） |

被推着走的无人车 `POWER == 0` → 返回 false → 已有的循环音按 0.25 的 lerp 淡出，
下次 `ensureEngineLayer` 也不会再建实例。

`MOVING_EPSILON` 仍保留，因为履带/轮式的**行走层**还在用它判断"车在不在动"
（履带被动滚动确实该有滚动声，那是另一回事）。


### 11.19 载具操作高级模式（手动换挡）

> 以下为早期实现。现版手动挡可逐级切入 N 和 R，并增加了进阶模式及 `FORCE_HARDCORE` 策略，详见[地面载具换挡](ground-vehicle-shifting.md)。

#### 配置

| 端 | 文件 | 键 | 默认 |
|---|---|---|---|
| 客户端 | `config/dragonrise_reforge-client.toml` | `driving.advancedDriving` | `false` |
| 服务端 | `<世界>/serverconfig/dragonrise_reforge-server.toml` | `driving.advancedModePolicy` | `AUTO` |

**Forge 1.20.1 不会自动生成配置界面** —— 只注册 `ForgeConfigSpec` 的话，Mod 列表里的「配置」按钮是**灰的**。
必须自己注册工厂：

```java
ModLoadingContext.get().registerExtensionPoint(
    ConfigScreenHandler.ConfigScreenFactory.class,
    () -> new ConfigScreenHandler.ConfigScreenFactory(
            (mc, parent) -> new DragonriseConfigScreen(parent)));
```

界面是手写的 [DragonriseConfigScreen](src/main/java/com/redabysslucia/dragonrise_reforge/client/DragonriseConfigScreen.java)：

| 元素 | 行为 |
|---|---|
| 「载具操作高级模式」按钮 | 点击切换，立即写入 `client.toml`；服务器 FORCE_ON/OFF 时按钮置灰 |
| 「服务器策略」文字 | 只读，显示 `AUTO / FORCE_ON / FORCE_OFF` 与当前是否生效 |
| 「完成」 | 返回父界面 |

服务端策略优先级：

```
FORCE_ON   → 强制开启（客户端配置被忽略）
FORCE_OFF  → 强制关闭（客户端配置被忽略）
AUTO       → 听客户端 advancedDriving（默认）
```

`ModConfig.Type.SERVER` 会被 Forge 自动同步到客户端，所以客户端也能正确显示"被服务器强制"的状态。

#### 高级模式

| 键 | 功能 |
|---|---|
| **Shift** | 升一挡 |
| **Ctrl** | 降一挡 |

开启后前进不再自动换挡（`VehiclePowertrain.instantGear` 优先读手动挡位），倒车仍走自动（倒挡只有一个）。
手动挡位会立刻影响：音效转速/音高、HUD 挡位、换挡顿挫、转向速度倍率 —— 这些都是读同一个 `instantGear`。

#### 覆盖原版按键

SBW 的输入位（`VehicleEntity#processInput`）：

| bit | 字段 | 原用途 |
|---:|---|---|
| 32 | `downInputDown` | **sbw_addition 的慢速模式**（`SlowDriveBridge.apply` 读它，速度 × 0.5） |
| 256 | `sprintInputDown` | **SBW 原版 Ctrl 加力** |

`mixin/VehicleMovementMessageAdvancedMixin` 在客户端构造 `VehicleMovementMessage` 时把这两个位清掉：

```java
keys & ~256 & ~32
```

服务端收到的掩码里就没有加力和慢速了，Shift/Ctrl 完全归高级模式使用。

#### 同步

```
客户端按键 → AdvancedDriving.applyShift()
           → 本地 MAP 立即生效
           → ManualGearMessage(entityId, gear) → 服务端
           → 服务端 MAP（只接受"自己坐着的那辆车"的报告）
```

两端都从 `AdvancedDriving.manualGear(vehicle)` 读，所以服务端的换挡顿挫和客户端的音效不会错位。

**端侧隔离**：`AdvancedDriving` 是纯逻辑类（零 `net.minecraft.client.*`），会被服务端的
`VehiclePowertrain` 调用；按键读取、掩码过滤都放在 `client/AdvancedDrivingClient`。

