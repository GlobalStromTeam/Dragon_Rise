# DragonRise:Reforge 更新简报

## 许可协议 1.2

禁止将作品或其衍生作品的全部或部分移植到《我的世界》网易版（中国版），包括仅供自用、免费提供或已公开源码的移植。其他非商用移植仍获许可。

[协议 1.2](LICENSE) 沿用 1.1 的源码公开要求。完成移植或向他人分发时，须免费向公众公开对应版本的完整可修改源码，包括自行新增和修改的代码。此前依其他许可取得的权利不受影响。

## 2026-12-30 · Forge 1.20.1

SBW 已更新至 0.8.10 快照 `5fc11614`。客户端和服务端请使用[配套的两个发行包](docs/sbw-0810.md)。新版内嵌 Spark Core 2.1.6，配套构建包含车灯初始化修复。载具资源清单已迁移到 `Models`。

## 2026-12-28 · Forge 1.20.1

**升级前请备份世界。** 客户端和服务端需同时更新龙之崛起与卓越前线，使用 SBW 0.8.10 快照 `32456d7c` 的配套修正版。移出旧版 SBW 和独立 Spark Core，避免重复加载。详见[安装与构建说明](docs/sbw-0810.md)。

### 载具与装备

- T-80U 替换 T-80B，旧存档中的 `t80b` 实体会映射到 `t80u`。
- 新增沙漠、林地及历史涂装。可选涂装从 80 套增至 331 套，覆盖 205 种载具。更新载具图标和二战国别标签。
- 调整履带接地、地形碰撞与换挡逻辑，仪表和引擎音效共用转速数据。改进飞行员控制与起落架联动。
- 新增工具枪物品和模型，可从创造模式物品栏获取。调整 NPC 头部命中后的表现和地面血迹。

### 任务数据包

新增[队伍检查点](datapacks/dr_checkpoint/README.md)、[区域清剿](datapacks/dr_clear/README.md)和[平民救援](datapacks/dr_rescue/README.md)的布点函数与操作说明。仓库仅提供数据包部分，完整任务逻辑仍需实例另配 KubeJS 脚本。

### 开发与兼容性

- 自定义载具包需为各 OBB 分别设置质量，将地面动力参数从 `Physics.Transmission` 迁入 `EngineInfo`，并核对船舶速度单位。详见[换挡说明](docs/ground-vehicle-shifting.md)。
- 新增 `sbwForgePair` 构建任务，修正配套 SBW 中 Spark Core 的映射声明。新增 [`runClient2` 双客户端测试](docs/run-client2.md)，补充驾驶、乘组、起落架和 NPC 受击回归测试。

### 许可变更

原创代码与资源统一采用[龙之崛起署名、非商用、相同方式共享许可协议 1.0](LICENSES/DragonRise-1.0.txt)。允许非商业修改和再分发，须署名并沿用同一协议。分发编译版本须免费提供对应源码。详见[第三方和历史许可声明](THIRD_PARTY_NOTICES.md)。

---

## 2026-08-19 · 历史简报

> 本次改动覆盖：载具物品栏、牵引系统移除、SBM 渲染迁移、datagen 工具链增强、载具皮肤系统。

### 一、载具物品栏

- **移除物品栏自定义 Mixin**（`DefaultVehicleDataMixin` / `VehicleContainerTypeMixin` / `SmallVehicleContainerMenuMixin`），载具物品栏恢复 SuperbWarfare 本体纯净行为（3×9、6×9、6×13、6×17 等按数据配置）
- 删除按 3×7 布局绘制的残留 GUI 贴图覆盖

### 二、牵引（栓绳/铁链）系统移除

- 删除整套牵引实现：`VehicleEntityLeadMixin`、`VehicleLeashData`、牵引 Tick/事件处理器、连接线渲染器、断开网络消息
- 清理对应的按键（`DISCONNECT_LEASH`）、语言条目与 `FireLightVisionVehicle` 中的牵引调用

### 三、全面迁移至 SBM 渲染

- **实体层**：全部载具实体由 `GeoVehicleEntity` 改为继承 SuperbWarfare `VehicleEntity`，清除全部 GeckoLib 代码（69 处 `registerControllers`、341 处 import）；`FireLightVisionVehicle`/`SyncCameraVehicle`/`VariableEngineVehicle`/`AirshipVehicle`/`IndirectFireVehicleBase` 等基类同步调整
- **渲染器层**：120+ 渲染器统一为 SuperbWarfare `GeoVehicleRenderer`（SBM v2 管线），删除本模组精简版 `DragonriseSbmVehicleRenderer` 及 `DragonriseBedrockLoader`；删除 GeckoLib 发光层（`GlowLayer`）与车辆 GeckoLib 模型类
- **资源层**：模型统一放 `models/bedrock/vehicle/`，贴图由车辆 JSON `Models` 数组指定（`textures/entity/{id}.png`）；防具等 GeckoLib 模型保留在 `geo/`（已修复该目录丢失问题）
- 抛射物/恐怖分子等非车辆实体保留 GeckoLib 渲染

### 四、datagen 工具链增强

- **GeoOBBDataProvider**
  - 支持 `models/bedrock/vehicle/` 输入目录（与 `geo/` 合并去重）
  - 生成 OBB 时读取骨骼 `rotation` 输出 `CustomRotate`（角度，Z 轴与 Position 一致取反）
  - 识别 `CollisionObb` 骨骼 → `"Part": "Collision"`
  - 单个模型损坏时跳过并提示，不再导致整个 runData 崩溃
  - 车辆配置同时写入 `assets/superbwarfare/` 与 `assets/dragonrise_reforge/` 两个目录
- **VehicleJavaGenerator**
  - 支持 `models/bedrock/vehicle/` 输入目录
  - 实体模板改为继承 `VehicleEntity`，渲染器模板改为 `GeoVehicleRenderer`，不再生成 GeckoLib 模型类
  - 修复多行注册块插入（新增 `insertAfterBlockEnd`）与 import 去重（CRLF 兼容）
- **新增 MeshModelNormalRemover**：删除模型中的 `normals` 顶点法线字段（文本级方括号配对，保留格式）
- **新增 VehicleSkinGenerator**：按 `{载具ID}_{涂装ID}.png` 命名约定自动生成/合并 `vehicle_skins` 皮肤数据（data/assets 双份并同步 IDE/Gradle 输出）
- **新增 VehicleDataCompletenessChecker**：对照 superbwarfare `DefaultVehicleData` 63 字段生成 `datagen_vehicle_report.md` 完整性报告，并为缺失核心字段的载具生成 `datagen_ai_prompts/{id}.md` AI 填充提示词（仅处理模型含 Build 骨骼的载具，只读不覆盖）
  - **分类型提示词**：通过**类型标记骨骼**判定载具类型——与 Build 骨骼机制一致，遍历模型骨骼，骨骼名（忽略大小写）为 `HELI`/`SHIP`/`AIRSHIP`/`TANK`/`PLANE`/`CAR` 即判定为对应类型（多个标记按 HELI>SHIP>AIRSHIP>TANK>PLANE>CAR 取首个，无标记默认 CAR）；按类型给出专属填写指南——`HudType`、`EngineType`、`EngineInfo` 字段键（履带 Track vs 轮式 Wheel vs 飞行器 Pitch/Yaw/Roll/Lift 参数）、特有字段（飞机 `HasGear`/诱饵、直升机旋翼、舰船浮力）、武器配置要点，并提示该类型**无需**的字段
  - **官方参考载具**：每类型内嵌官方实测参考（坦克→M1A2、轮式→LAV-25、固定翼→A-10、直升机→米-28、舰船→快艇、飞艇→基洛夫），含 EngineInfo/关键数值
  - **武器填写参考**：武器完整配置示例（坦克炮/机炮/机枪/导弹/火箭）+ Projectile/AmmoType/Velocity/ProjectileLife/Spread 官方实测参考 + HudType/Type/EngineType/ContainerIcon 可选值清单
  - `Weapons` 非必填提示（无武装载具省略）；新增《使用说明.md》

### 五、载具皮肤（喷漆罐）系统

- 皮肤数据加载位置修正：`sbw/vehicle_skins` 由服务器加载器读取，数据文件放 **`data/`** 目录
- 已配置涂装：**aav7a1**（绿色基础 + 沙漠）、**aavc7c1**（绿色基础 + 沙漠）、**brdm2**（沙漠 / TTSKO / TTSKO 1960）

### 六、修复

- `aavc7c1.geo.json` 文件开头混入字符 `3` 导致 JSON 损坏（已修复）
- runData 因单个坏模型崩溃（生成器容错）
- `VehicleJavaGenerator` 注册块挤行/劈开已有块（`alignBlock` 丢失换行符）
- 车辆数据读取：实体 ID 需在 `assets/dragonrise_reforge/sbw/vehicles/` 下有对应 JSON（缺失的 25 辆已补齐）
- 载具 asset JSON 补齐 `Models` 数组（SBM 渲染必需）
