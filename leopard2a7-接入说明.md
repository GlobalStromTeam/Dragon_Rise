# Leopard 2A7 接入说明（Leopard 2A4 换皮）

Vehicles id：`leopard2a7`　实体：`Leopard2a7Entity`　渲染器：`Leopard2a7Renderer`

## 一、做了什么

| 项 | 内容 |
|---|---|
| 模型 | `models/bedrock/vehicle/leopard2a7.geo.json`（**只放这里**，绝不能放 `geo/`，见第五节）：从历史资产恢复，**轮骨骼 `wheelL19` → `wheelL1` 修正**，旧静态履带板 `cat` 换成 **A4 同款可跑履带**（`trackProfile_leopard2a7` + `trackMovL/R0..59` + `trackRotL/R0..59`，每侧 60 节），并补 `Build` 标记骨骼（datagen 闸门要求） |
| 履带 | `tracks/leopard2a7.json`：左右各 60 节、周长 283.74 px、半径 5.311 px、带宽 12.02，路径由 9 个负重轮圆的凸包外扩 δ=1.207 生成，点序/旋转约定与 A4 完全一致（`[y, z, rotX]`，`rotX = -atan2(dy,dz)`，顶面朝 −Z）。**全部参数按当前模型实时算**，模型改了尺寸重跑脚本即可 |
| 渲染 | `Leopard2a7Renderer extends AnimatedTrackedVehicleRenderer<Leopard2a7Entity>`，`super(renderManager, "leopard2a7")` —— 直接复用 A4 的履带动画代码，无需新逻辑 |
| 贴图 | `textures/entity/leopard2a7.png`（原版）+ `leopard2a7gm.png`（联邦国防军三色迷彩） |
| 涂装 | `data/…/sbw/vehicle_skins/leopard2a7.json`：`vanilla` / `gm` 两套 |
| 数据 | `data/…/sbw/vehicles/leopard2a7.json`（35 键，按 2A7 实车调参，见下表） |
| 图标 | `textures/vehicle_icon/leopard2a7_icon.png`（512×128，贴德国旗）+ `superbwarfare/…/container/leopard2a7.png`（128×128） |
| 注册 | `ModEntities.LEOPARD2A7`、`ModEntityRenderers`、`ModTabs`（德国坦克分组，紧跟 2A4） |
| 语言 | `entity.dragonrise_reforge.leopard2a7` / `info.…` + 弹药 `dragonrise_reforge:DM63` / `:DM11`（中英双语） |
| 动画 | `animations/bedrock/vehicle/leopard2a7.animation.json`（沿用 A4 的 4 个空骨架动画） |

## 二、按实车改的数值（对照 A4）

| 字段 | 2A4 | 2A7 | 依据 |
|---|---|---|---|
| 主炮 | Rh-120 **L/44**，DM33，Velocity 55，Damage 500，Zoom 3 | Rh-120 **L/55**，**DM63**，Velocity 58，Damage 560，Zoom 4 | L/55 初速 1750 m/s（DM33 1650） |
| 弹种 | DM33 / DM12 | **DM63** / **DM11 可编程多用途弹**（Velocity 30，Damage 260，爆炸 135/半径 11） | DM11 三种引信模式 |
| 炮口 | 4.4833 | **5.686** | A7 模型炮口距 barrel 骨骼 90.97 px |
| 同轴 | MG3 | MG3（ShootPos 随炮管前移） | — |
| 车顶 | 12.7mm M2HB | **已取消**（二号位改隐藏乘客位，见第四节） | — |
| 战斗全重 | 55.15 t | **67.5 t** | 2A7 实车 |
| 极速 / 倒车 | 0.85 / 0.50 | **0.90 / 0.48** | 72 km/h / 31 km/h |
| 俯仰 | −10/+20 | **−9/+20** | L/55 实车 |
| 炮塔转速 | [3.765, 4.2] | **[4.2, 4.6]** | 电驱炮塔 |
| 血量 | 500 | **575** | 模块化 AMAP + 防雷底 |
| 烟幕 | true | true | 2×8 管 |

OBB / TerrainCompat / TurretPos / BarrelPos / 座位位置全部来自 **A7 自己的模型骨骼**（`Obb*`、`TerrainCompatPos*`、`TurretPos`、`SeatsPos*`），没有沿用 A4 的箱子。
`VehicleDataCompletenessChecker` 已把 `leopard2a7` 归入「核心字段齐全的载具」。

## 三、二号位改造（A4 / A7 都改了）

需求：**去掉二号位机枪、乘客隐藏**。两车 `data/…/sbw/vehicles/leopard2{a4,a7}.json` 都做了同样处理：

| 项 | 改前 | 改后 |
|---|---|---|
| `Seats[1]` | `Transform: "WeaponStation"`，`Weapons: ["PassengerMachineGun"]`，`HidePassenger: false`，带 `CameraPos` | `Transform: "Vehicle"`，无 `Weapons`，**`HidePassenger: true`**，无 `CameraPos`，保留 `MinYaw/MaxYaw: ±95`（可左右转头） |
| 座位坐标 | 武器站相对 `[0.633, -0.108, -0.642]` | 换算成车辆绝对坐标：A4 `[-0.297, 1.142, -0.58]`；A7 `[0.394, 1.874, 1.552]` |
| `Weapons` | `Cannon` / `MachineGun` / `PassengerMachineGun` | `Cannon` / `MachineGun` |
| `PassengerWeaponStation*` | 4 个字段 | 全部删除（没有武器站，留着是死数据） |

注意两点：

1. 遥控武器站是 **datagen 按 `MachineGunPos` 骨骼自动回填**的，下次 `runData` 会把 `PassengerMachineGun` 和 `PassengerWeaponStationPos` 写回来 —— 所以 `tools/gen_leopard2a7_data.py` 末尾调用了 `gen_leopard2_seat2.convert_second_seat(d)` 强制再抹一遍。**A4 的 json 是手改的，datagen 不会碰它（A4 模型没有 Build 骨骼，被 provider 跳过）**。
2. `HidePassenger` 只隐藏骑乘的玩家模型；车顶**建模**的那挺机枪仍在几何里（`turret` 骨骼的 cube）。要是连模型上的枪一起删，需要动 geo（本项目目前没做）。
3. 一键重跑：`python tools/gen_leopard2_seat2.py leopard2a4 leopard2a7`（幂等，已改过会跳过）。

## 四、重新生成的正确顺序（重要）

```
# 1) 模型（轮改名 + 按当前模型重算履带 + Build）—— 改了尺寸就只跑这一步再往下走
python tools/gen_leopard2a7.py
# 2) datagen：生成 OBB 骨架 / 实体类 / 注册 / 空 lang 键 / 完整性报告
gradlew runData --offline
# 3) 数值与锚点覆写（必须放在 runData 之后：GeoOBB provider 会重写 Weapons/Seats 的坐标）
python tools/gen_leopard2a7_data.py
# 4) 语言填空
python tools/gen_leopard2a7_lang.py
# 5) 图标
python tools/gen_leopard2a7_icon.py
# 6) 编译
gradlew compileJava --offline
```

## 五、改模型时注意

1. **皮带节骨骼命名不能改**：`VehicleTrackAnimation` 按 `trackMov{side}{n}` / `trackRot{side}{n}` 找骨骼，缺了就会整段跳过（履带不动但不报错）。
2. **`Build` 骨骼必须挂在 `Obb` 下**：`GeoOBBDataProvider` / `VehicleJavaGenerator` 的入口闸门靠它，否则 datagen 直接跳过这个模型。
3. **锚点骨骼别改名**：`Obb*`、`MainEngineObb`、`WheelRightObb`、`WheelLeftObb`、`TurretObb1..3`、`CannonPos1`、`MachineGunPos`、`SeatsPos1..4`、`TerrainCompatPos1..4`。
4. **只改尺寸不需要手改任何数字**：`gen_leopard2a7.py` 会先清掉旧履带骨骼（`trackProfile_*`/`trackMov*`/`trackRot*`）再按当前负重轮重建，节距/厚度/外扩/带宽都按轮子半径等比缩放（参考半径 4.399 px → 现在 5.311 px，k≈1.207）；炮口出膛点由 `gen_leopard2a7_data.py` 从 `barrel` 子树实时算（现在 6.8654 格），`OBB`/`TurretPos`/`BarrelPos`/`TerrainCompat`/座位坐标则由 `runData` 从骨骼算。
5. 模型改完跑一遍 `gen_leopard2a7.py` 会就地覆盖 `models/bedrock/vehicle/leopard2a7.geo.json` 并重算 `tracks/leopard2a7.json`；顺手会把误放进 `geo/` 的副本删掉。
6. 车体尺寸变了记得同步 `ModEntities.LEOPARD2A7` 的 `.sized(宽, 高)`：现在车体 4.37×3.38 格 → `4.1f × 3.2f`（A4 是 4.27×3.08 → 4.0×2.9，按同一比例套）。

### 只改了尺寸时的最短重跑路径

```
python tools/gen_leopard2a7.py            # 履带 + tracks json
gradlew runData --offline                 # OBB / 炮塔锚点 / 座位坐标
python tools/gen_leopard2a7_data.py       # 数值 + 炮口出膛点 + 二号位兜底
python tools/gen_leopard2a7_icon.py       # 图标（外形变了要重出）
gradlew compileJava --offline
```

## 六、启动崩溃复盘：`geo/` 是 GeckoLib 的目录

症状（客户端在 `Rendering overlay` 阶段崩）：

```
software.bernie.geckolib.GeckoLibException:
  dragonrise_reforge:geo/leopard2a7.geo.json: Error loading model file
Caused by: com.google.gson.JsonSyntaxException:
  java.lang.IllegalStateException: Array must have size 1, but has size 3
```

原因：`assets/dragonrise_reforge/geo/` 是 **GeckoLib 的自动加载目录**（放的是 `terrorist` / `missileshell` / `ied` / `phone` 这类 GeckoLib 实体与抛射物模型），启动时 GeckoLib 会无条件解析目录下所有 `*.geo.json`。我把车辆模型多放了一份进去，GeckoLib 用它那套更严的 Bedrock 解析器读到骨骼 `rotation` / 逐面 UV 就抛 `Array must have size 1, but has size 3`，直接崩在资源加载。

规则：

- **车辆 / SBM 模型 → 只放 `models/bedrock/vehicle/`**（`GeoOBBDataProvider` 两个目录都读，且同名时优先 `models/bedrock/vehicle/`，所以 datagen 不受影响）
- **`geo/` 只放 GeckoLib 模型**（实体、抛射物、道具）

修复：删除 `geo/leopard2a7.geo.json`，并把 `gen_leopard2a7.py` 改成只写 `models/bedrock/vehicle/`、顺手清理误放的副本。修完重新 `runData` + `compileJava`，客户端已验证可正常进世界。
