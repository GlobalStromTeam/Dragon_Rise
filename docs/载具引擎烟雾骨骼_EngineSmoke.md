# 载具引擎排气粒子：`EngineSmoke_*` 骨骼约定

给 1.20.1 Forge 工程新加的通用功能：**geo 模型里叫 `EngineSmoke_*` 的骨骼 = 引擎排气口**。
玩家进入载具时，每 tick 在该骨骼**当前姿态位置**生成 M10 布克那种烟雾粒子（`ParticleTypes.SMOKE` + 微上浮 + 随机抖动）。

不再需要为每台车写 Java 代码、也不再需要手填模型坐标。

---

## 1. 怎么用（模型作者视角）

打开任意载具的 `assets/<ns>/models/bedrock/vehicle/<id>.geo.json`，在 `bones` 里加骨骼：

```json
{
    "name": "EngineSmoke_1",
    "parent": "body",
    "pivot": [-13, 30, -35]
}
```

* **不需要挂 cube**（空骨骼就是发射点，模型上看不到任何东西）。
* `pivot` 就是发射点位置，单位是 Blockbench 像素（1 格 = 16）。
  * `pivot` 的 x / y 与 vehicle json 里 `TurretPos`/`Seat.Position` 的 x / y 同号同值 ÷16；
  * **z 反号**（Blockbench 的 +Z 朝观察者，载具 json 的 +Z 朝车头）。举例：M10 布克的
    geo `turret` 骨骼 pivot `[-1.49625, 27.7875, 12.4325]` ↔ vehicle json `TurretPos: [-0.093516, 1.736719, -0.777031]`。
* `parent` 决定跟随：挂 `body`/`base` 跟车体；挂 `turret` 则跟着炮塔转（排气口在炮塔环上时用）。
* 名字后缀随便写：`EngineSmoke_1`、`EngineSmoke_L`、`EngineSmoke_R`、`EngineSmoke_ExhaustR` 都认；
  **大小写不敏感**。一根骨骼 = 一个排气口，多根 = 多个排气口。
* 加完直接改资源包重载（F3+T）就能看到，不用重启、不用改代码。

### 快速定位位置的办法

vehicle json 里现成的字段就是最好的参考点（都在同一套坐标里）：

| 想放的地方 | 参考字段 |
|---|---|
| 发动机舱 | `OBB` 里 `"Part": "MainEngine"` 的 `Position`（注意是盒中心） |
| 炮塔 | `TurretPos` |
| 炮管 | `BarrelPos`（相对炮塔） |
| 乘员位 | `Seats[n].Position` |

把它们 ×16 就是 geo 里的像素坐标（x、y 直接乘，z 乘完加负号）。

---

## 2. 已接入的载具

> **当前状态：0 台。**
> 之前批量写入的 150 根 `EngineSmoke_*` 骨骼已全部清除（`tools/enginesmoke_remove.mjs`，136 个 geo 文件还原到 git 原样），
> 排气点由你手动在 Blockbench 里加。加骨骼的约定见第 1 节，加完立刻生效（F3+T 重载资源即可看到烟）。

示例（M10 布克，前置发动机；要启用就自己在 geo 里加这两根空骨骼）：

| 骨骼 | pivot（geo 像素） | 说明 |
|---|---|---|
| `EngineSmoke_1` | `[-13, 30, -35]` | 车头右侧发动机舱格栅（对应 `OBB.MainEngine` x≈+0.8, z≈+2.20） |
| `EngineSmoke_2` | `[13, 30, -35]` | 车头左侧 |

> M10 布克是**前置发动机**（ASCOD 系底盘），所以排气口在车头而不是车尾——
> 这一点用 vehicle json 的 `OBB.MainEngine` 核对过：`Position: [±0.8015, 1.3136, 2.1976]`，
> z 为正 = 车头方向。
>
> 注意：`M10BookerEntity#tick` 里还留着老的硬编码排气
> `GeoBasedParticleUtil.spawnParticlesFromManualPosition(this, -28, 21, -4)`。
> 你给 m10booker 加了骨骼之后，记得把那 3 行（`tick()` 覆写）删掉，否则会有两份烟。

### 还没迁移的载具

下面 3 台仍在用老的手填坐标（`GeoBasedParticleUtil.spawnParticlesFromManualPosition`，坐标算法是拍脑袋的，
不含 roll、不含真实骨骼空间）。迁移方式：geo 里加一根 `EngineSmoke_1` 骨骼（pivot 用同一组数字）→ 删掉实体里的 `tick` 覆写。

| 实体 | 原手填坐标（geo 像素） |
|---|---|
| `PZBJYEntity` | `(0, 21.4995, 64.7884)` |
| `T80Entity` | `(0, 21.4995, 64.7884)` |
| `R2S25MEntity` | `(-27, 25, 47)` |

---

## 3. 代码结构

| 文件 | 职责 |
|---|---|
| `utils/EngineSmokeBones.java` | 核心：骨骼名表、每 tick 取姿态算世界坐标、喷粒子 |
| `mixin/VehicleModelBonePatternMixin.java` | 让 superb 的烘焙**认得**这个前缀（关键一步，见下） |
| `events/VehicleEngineSmokeEvents.java` | 客户端每 tick 扫一遍可视范围内的载具 |
| `resource/model/VehicleModelReloadListener.java` | 资源重载时把 geo 里的 `EngineSmoke_*` 名字汇总给 `EngineSmokeBones` |
| `entities/M10BookerEntity.java` | 删掉旧的硬编码排气，效果改由模型驱动 |

### 3.1 为什么要那个 mixin

superb 的 v2 模型烘焙在 `VehicleModelReloadListener#apply` 里：

```kotlin
BakerOptions.ofAnimationFile(anim).withPreservedBoneRegexes(PATTERNS)
```

**只有「被动画驱动」或「命中 PATTERNS 白名单」的骨骼会保留成运行时骨骼**，其余骨骼会被*折叠*
（顶点并到最近的运行时祖先上）。折叠之后名字还在（`getQueryTransform`），但**拿不到 pivot**
（没有 `BoneDefinition`），对「在骨骼位置喷粒子」等于废掉。

`VehicleModelBonePatternMixin` 在 `withPreservedBoneRegexes` 的入参上追加一条
`(?i)^EngineSmoke_.*`，于是这些骨骼自动保留为运行时骨骼。注入点 `require = 0`：
将来 superb 改写法的话这里静默失效（只是没有粒子，不崩），`EngineSmokeBones` 里会有一次 WARN 提示。

### 3.2 坐标换算链（4 段，全核对过）

```
geo 像素  --(superb 烘焙：pivot = (-x/16, +y/16, +z/16))-->  渲染空间（格）
渲染空间  --(渲染器 Axis.YP 180°：x、z 反号)-->            载具 JSON 空间
载具 JSON 空间 --(getVehicleTransform(1f))-->             世界坐标
```

* 最终一步用的是 `VehicleVecUtils.transformPosition(vehicle.getVehicleTransform(1f), x, y, z)`，
  和 superb 自己的炮塔起火粒子 `VehicleEffectUtils#turretBurnEffectPos` **完全同一条路径**，
  所以车体俯仰/侧倾/炮塔旋转永远同步。
* 骨骼位置 = `getGlobalTransform(index)` 作用于自己的 `pivot`（`M · pivot`）。
  **不能取矩阵的平移列**：bone 的局部变换是 `T(T(pivot)·R·S·T(-pivot))`，静止时平移列恒为 0。
  superb 自己的 `_dogTag_WxH` / `dummy_` / `flare` 骨骼渲染也是「矩阵 × 再 translate(pivot)」这一套。
* 坐标换算的正负号不是猜的：拿了 120 台载具的 `TurretPos` 与各自 geo `turret` 骨骼 pivot 逐个比对
  （x 反号、y 同号、z 反号，误差在模型改版范围内），又用 `PassengerWeaponStationPos` +
  `passengerWeaponStation` 骨骼 pivot 复核过一次（精确到小数点后 4 位）。

### 3.3 触发条件与开销

* 只在客户端产生粒子（`level.isClientSide`）。
* 条件：车上有玩家（驾驶位或任意乘员位）+ 距本机玩家 128 格内 + 该车模型里有排气骨骼。
* 每 tick 每排气口 2 颗 `ParticleTypes.SMOKE`，速度 = 0.35×载具速度 + 微上浮，所以开起来时尾烟会拖在车后。
* 名字解析结果按烘焙模型（身份）缓存，资源重载自动失效；每 tick 每台车只算 1 次载具矩阵。
* 没给 `VehicleEntity#tick` 打 mixin，而是客户端扫实体表：这样 superb 自带载具和本工程载具一视同仁，
  也不用担心 SBW 内部方法名的 SRG 重映射问题。

---

## 4. 想调效果怎么办

| 需求 | 改法 |
|---|---|
| 换位置 / 加排气口 | 改 geo 骨骼（pivot / 加骨骼），不碰代码 |
| 跟炮塔转 | `"parent": "turret"` |
| 粒子更浓/更稀 | `EngineSmokeBones.PARTICLES_PER_BONE`（1 tick 几颗） |
| 抖动范围 | `JITTER_XZ` / `JITTER_Y` |
| 拖尾长度 | `VELOCITY_INHERIT`（继承载具速度比例） |
| 换粒子类型 | `EngineSmokeBones#spawn` 里的 `ParticleTypes.SMOKE` |
