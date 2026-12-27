# 地面载具换挡

适用于 Forge 1.20.1、Superb Warfare 0.8.10 和 Dragon Rise 网络协议 `2`。服务器与客户端应使用同一套版本。下文的 tick 按游戏逻辑每秒 20 次换算。范围包括 `Track`、`Wheel` 和显式配置了变速箱类型的 `WheelChair` 特殊底盘（Strv 103）。

**自动挡由 SBW 的 GroundTransmission 决定，手动挡由驾驶员选择、服务端确认。** 两种模式共用 SBW 的刚体、发动机、变速箱和制动系统。附属保留手动空挡、倒挡、低转熄火、进阶磨损以及仪表和声音。HUD 和发动机音效读取同一份物理快照，熄火与磨损仍由服务端按手动驾驶规则判定。

## 1. 玩家操作与服务器策略

左下角转速行右侧显示**车型的变速箱类型和当前挡位**。例如 `AT  3` 表示自动挡车正在使用 3 挡。即使开启简单模式，手动挡车型也会标为 `MT`。

**AT 车型在所有模式下都由 SBW 自动选挡**，包括服务器强制高级或进阶的情况。升降挡按键保留原驾驶功能，不触发手动拖挡熄火和手动换挡磨损。高级或进阶驾驶里程仍正常累计。下表的操作差异适用于 MT 车型。

在模组列表打开 Dragon Rise 配置，进入「客户端设置 → 驾驶模式」。客户端文件为 `config/dragonrise_reforge-client.toml`，以下两个开关都在 `[driving]` 下，代码默认均为 `false`。

| 客户端模式 | `advancedDriving` | `hardcoreDriving` | 行为 |
| --- | --- | --- | --- |
| 简单（默认） | 关闭 | 忽略 | 由 SBW 自动选挡，原样传入驾驶按键 |
| 高级 | 开启 | 关闭 | 手动换挡，高挡低速可能熄火，免除本系统的发动机磨损 |
| 进阶 | 开启 | 开启 | 手动换挡，低转更易熄火，熄火、高转和超转可能造成损伤 |

服务端在 `<世界>/serverconfig/dragonrise_reforge-server.toml` 的 `[driving]` 下设置 `advancedModePolicy`。默认 `AUTO` 表示允许客户端选择。其余策略会锁定客户端按钮，`FORCE_OFF` 强制简单，`FORCE_ON` 强制高级，`FORCE_HARDCORE` 强制进阶。游戏内的「服务端设置」仅在运行单机内置服务器时可编辑。轮式高速转向限制由 `highSpeedSteerLimit` 和 `steerModePolicy` 单独控制。

### 手动换挡与倒车

- 只有驾驶席可以换挡。服务器按 SBW 当前物理挡位接管，装配前按方向和车速估算，静止起步通常是 1 挡，倒车中接管会保留倒挡。换人或下车后结束本次驾驶。
- 默认 **Shift 升挡、Ctrl 降挡**，复用潜行、疾跑键绑定。每次按下只换一挡，间隔至少 6 tick（0.3 秒）。手动模式会屏蔽这两个键的原始驾驶动作。
- 顺序为 **… ↔ R2 ↔ R1 ↔ N ↔ 1 ↔ 2 ↔ …**。可用倒挡数由车型决定。从 1 挡倒车时先刹停，分两次按 Ctrl，经过 N 到 R1。按 W 倒车，按 S 刹车。继续按 Ctrl 可进入更高倒挡。由 R1 回到 1 挡时分两次按 Shift。
- 手动 N 会切断前进和倒车牵引，仪表跟随物理发动机回到怠速，履带车同时禁用原地动力转向，已有惯性仍可让车滑行。拖挡熄火后同挡位不会自动点火：松油 10 tick、带载降到转速高于熄火线的其它挡位或回 N 即可恢复，无单独点火键。

## 2. 选挡、动力与转速

| 环节 | 当前规则 |
| --- | --- |
| 自动选挡 | SBW 根据轮速、传动比、负载和坡度决定升降挡。默认升挡线为红线的 88%，降挡线为 50%，上坡时动态调整。倒车有独立传动比，高速换向先制动。 |
| 手动选挡 | 协议中的 R2、R1、N、1 挡依次为 `-3、-2、-1、0`，SBW 对应 `-2、-1、0、1`。`Transmission.NONE` 表示释放驾驶会话。挂 N 或熄火立即断开，前进挡之间及倒挡之间复用原生换挡计时和坡道扭矩保持。 |
| 牵引和限速 | SBW 负责发动机扭矩曲线、变矩器、发动机制动和滚阻。手动时以当前挡红线车速与该方向极速中的较小值为软限速。两栖公路车辆在水中额外受各车型的水上推进速度限制。 |
| 物理转速 | MT、AT 均从 SBW 渲染状态成对读取当前挡位与转速。缺少有效快照时依次取本地传动输出、挡位表估值。 |
| 服务端手动熄火与磨损判定 | 以 `车速 × shift_rpm / top_speed` 为基础，加上滑摩怠速托底和油门补偿，上限为 `max_rpm`。近乎静止且松油时回怠速，N 按油门从怠速拉到红线。 |
| 转向与输入 | 在 `VehicleEntity.processInput` 对本地预测和服务端接收的原始键位分别转换一次。可跳跃轮车用 down 制动，其他地面车用 up。高速转向开关只限幅轮车转向输入，不直接修改车体偏航。 |

例如[桑塔纳](../src/main/resources/data/dragonrise_reforge/sbw/vehicles/santana.json)在 30 km/h 时由手动 2 挡升至 3 挡，按表计算的基础转速从 4000 降至 2000 RPM。这个例子用于说明手动熄火和磨损判定。仪表读数和自动升挡点取决于物理齿比、变矩器和实际车况。

### 熄火和进阶磨损

只有驾驶员在手动前进挡带载时才判断熄火和磨损。要求发动机运转、向前的油门请求大于零且无制动输入。非地面载具、无人车、残骸、已损坏的发动机、N 和 R 均不计入。带载时瞬时转速一旦低于 `idle_rpm × 模式比例 / max(0.5, 本挡 torque)` 立即熄火（本 tick 单次判定，不再连续计数）。高级比例为 1.0，进阶为 1.4。进阶模式还把低挡怠速托底从平方衰减改为立方衰减。熄火时前进推力切断，客户端转速与引擎音量归零；同挡位带载时不会自动点火。

| 进阶磨损条件 | 服务端如何计时 | 每次损伤 |
| --- | --- | --- |
| 熄火 | 仅在进入熄火状态时扣除，熄火损伤有 40 tick 保护期 | 50% |
| 高转 | 非最高挡且瞬时转速超过全局 `max_rpm` 的 90%，每连续 100 tick（5 秒） | 25% |
| 超转 | 瞬时转速超过本挡 `shift_rpm` 的 105%，每连续 60 tick（3 秒） | 25% |

[EngineWear](../src/main/java/com/redabysslucia/dragonrise_reforge/powertrain/EngineWear.java) 按**发动机最大耐久**计算扣除量。发动机最大耐久不超过 0.1 时，改为按整车最大生命值发起通用伤害。超转优先，高转与超转互斥，条件中断会重置对应计时。按物理齿比生成默认表时， `shift_rpm` 等于红线，瞬时转速受红线限制，因此这类表通常只能触发高转磨损和熄火磨损。

## 3. 车型数据与调参

在[载具数据目录](../src/main/resources/data/dragonrise_reforge/sbw/vehicles)中，`Physics.Transmission` 定义 SBW 的物理变速箱，`EngineInfo.EngineAudio` 扩充手动挡位表、熄火磨损和音效参数。SBW 0.8.10 会拒绝载具根层的 `EngineAudio`。附属加载器仍能读取旧格式，两处都有配置时整块采用新配置。模型与动画由 [同名客户端资源](../src/main/resources/assets/dragonrise_reforge/sbw/vehicles) 提供，不在服务端载具根层添加 `Models` 或 `Animation`。

把 `"TransmissionType": "MT"` 或 `"TransmissionType": "AT"` 写到 `EngineInfo` 下，和 `Buoyancy` 同级。旧数据包缺省或值无效时，常规底盘沿用 MT 规则。切换类型无需改齿比、发动机音效或网络包。详见[车型分配和参考资料](vehicle-transmissions.md)。

以下统计 96 份 Track 和 43 份 Wheel 的动力配置。Strv 103 单独使用 `ElectricDirect` 直驱。

| 配置方式 | 数量 | 车型或规则 |
| --- | ---: | --- |
| 未写 `EngineInfo.EngineAudio` | 107 | 72 份履带默认 6 前进挡、1000–3000 RPM，35 份轮式默认 5 前进挡、800–7000 RPM |
| 覆盖挡数和转速，使用物理齿比 | 24 | 以各车的物理齿比为准。例如美洲狮为 5 前进挡、2 倒挡，650–3800 RPM。 |
| 燃气轮机音效与转速，使用物理齿比 | 6 | `m1a1hc`、`m1a2sepv1`、`m1a2sepv2`、`project640`、`t80`、`t80b`，均为 6 前进挡、1200–6000 RPM |
| 逐挡表 `gears[]` | 2 | [桑塔纳](../src/main/resources/data/dragonrise_reforge/sbw/vehicles/santana.json) 的边界为 8、30、60、100、140 km/h。[ZTZ99A](../src/main/resources/data/dragonrise_reforge/sbw/vehicles/ztz99a.json) 为 8、12、20、28、35、45、50 km/h |

### 要改哪一项

| 想调整的内容 | 字段或方法 | 注意事项 |
| --- | --- | --- |
| 手动挡或自动挡 | `EngineInfo.TransmissionType` | `MT` 服从驾驶模式，`AT` 始终自动选挡 |
| 前进与倒车极速 | `Physics.Transmission.MaxForwardSpeedMps`、`MaxReverseSpeedMps` | 单位 m/s，乘 3.6 得 km/h。旧 `EngineInfo` 速率单位是格/tick，迁移时乘 20 得 m/s。有逐挡车速表的车型按最高挡参考速度换算。 |
| 实际齿比和挡数 | `Physics.Transmission.ForwardGears`、`ReverseGears` | 填写从低挡到高挡的正速比。数组长度决定物理挡数，须与 `EngineInfo.EngineAudio` 的挡数或有效表长一致。 |
| 怠速和红线 | `Physics.Transmission.IdleRpm`、`RedlineRpm` | 修改有 `EngineInfo.EngineAudio` 的车型时，应同步修改其中的 `idle_rpm` 与 `max_rpm`。 |
| 手动挡数和倒挡 | `EngineInfo.EngineAudio.forward_gears`、`reverse_gears`、`reverse_gear_table` | 有有效表时按表长处理。无表先从当前物理齿比计算红线速度，尚未装配时按整车极速等分。倒挡数为 0 时禁止倒车。 |
| 自动换挡时机 | `Physics.Transmission.ShiftUpRpmRatio`、`ShiftDownRpmRatio` | 定义升降挡转速占红线的比例。附属的 `gears[].top_speed` 单位为 km/h，用于手动参考转速和装配前的选挡估算。 |
| 各挡转速和提示 | `gears[].shift_rpm` | 定义本挡边界处的基础转速，兼容挡内旧名 `max_rpm`。只有 `top_speed > 0.5` 且 `shift_rpm > 100` 的表项有效。全局 `EngineInfo.EngineAudio.max_rpm` 是硬上限。 |
| 拖挡熄火难度 | `gears[].torque` | 正数限制在 0.1–3.0。省略时按本挡与最高挡的每 km/h 转速之比开四次方，限制在 0.3–3.0。 |
| 转速响应 | 由 SBW 的物理变速箱决定 | 旧的 `gears[].rpm_rate` 保留数据兼容性，仪表和引擎音不再叠加二次掉转。 |

手动挡参考表由 [VehicleGearTable](../src/main/java/com/redabysslucia/dragonrise_reforge/powertrain/VehicleGearTable.java) 提供。旧的 `VehicleGearRatio` 和配置字段 `ratios`、`shift_down_rpm`、`shift_down_rpm_step` 保留兼容，实际转速由原生变速箱提供。

## 4. 坡道、仪表和拖挡反馈

- [坡道控制](../src/main/java/com/redabysslucia/dragonrise_reforge/powertrain/GradeControl.java) 在物理子步过滤坡度。短台阶和缓坡保留原有助力，持续大坡减小重力补偿和加速余量，自动选挡同时提高对爬坡阻力的估计。持续陡坡自动降挡后，平滑车速回升 6% 或达到该挡红线车速的 101% 才允许回升挡。离开陡坡后最多保留 0.55 秒，松油或制动立即解除。仅作用于本模组常规地面传动，不接管电直驱。
- 通过接触坡度和实际下降速度判断下坡。下坡前进时松油，1 至 3 挡依次提供由强到弱的额外发动机制动。制动、换向、离地、空挡和停车附近不叠加，阻力仍由轮胎或履带接触模型施加。
- **挡位文字**显示当前接合挡。物理挡位为空挡时才显示 N，换挡过程中不再插入固定时长的空挡。
- **转速和声音**共用 [VehicleRpm](../src/main/java/com/redabysslucia/dragonrise_reforge/client/driving/VehicleRpm.java) 每 tick 采集的物理读数。负载改变音量和音高，优先使用本地解算或服务端同步的扭矩需求，两者都缺失时才按踏板和坡度估计。已熄火时读数归零。
- **低转拖挡**要求二挡及以上、向前行驶、接地、给油和负载较高。接合稳定 4 tick 后持续低转时音色变低并有轻微脉动，第一人称驾驶席叠加小幅横滚，可关闭游戏的视角摇晃选项。换挡、松油或恢复转速后抖动消退。
- **换挡声和动力变化**分别由客户端和 SBW 物理线程处理。客户端根据 `gearKey` 变化播放 [gearbox_shift](../src/main/resources/assets/dragonrise_reforge/sounds.json)。物理线程按车型的换挡时长和载荷过渡，附属不再额外扣减水平速度，也不再直接写入滑行速度。

## 5. 维护入口与回归验证

| 从哪里查 | 代码入口 |
| --- | --- |
| 模式、策略与按键 | [DragonriseConfig](../src/main/java/com/redabysslucia/dragonrise_reforge/config/DragonriseConfig.java) → [AdvancedDriving](../src/main/java/com/redabysslucia/dragonrise_reforge/powertrain/AdvancedDriving.java) → [AdvancedDrivingClient](../src/main/java/com/redabysslucia/dragonrise_reforge/client/AdvancedDrivingClient.java) |
| 输入改写与手动挡上报 | [VehicleMovementMessageAdvancedMixin](../src/main/java/com/redabysslucia/dragonrise_reforge/mixin/VehicleMovementMessageAdvancedMixin.java) 经 `AdvancedDrivingHooks` 调用 `filterKeys`。挡位另走 [ManualGearMessage](../src/main/java/com/redabysslucia/dragonrise_reforge/network/message/ManualGearMessage.java)，在 [ModNetwork](../src/main/java/com/redabysslucia/dragonrise_reforge/network/ModNetwork.java) 注册 |
| 读取数据与默认值 | [PowertrainSpecLoader](../src/main/java/com/redabysslucia/dragonrise_reforge/powertrain/PowertrainSpecLoader.java) 的 `apply`、`parseGears` 及 [PowertrainSpec](../src/main/java/com/redabysslucia/dragonrise_reforge/powertrain/PowertrainSpec.java) 的 `TRACK`、`WHEEL` |
| 物理接入 | [VehicleEnginePhysicsMixin](../src/main/java/com/redabysslucia/dragonrise_reforge/mixin/VehicleEnginePhysicsMixin.java) 处理刚体装配、常规 tick 和服务端收包后的即时输入。[GroundDrive](../src/main/java/com/redabysslucia/dragonrise_reforge/powertrain/GroundDrive.java) 按规格对象身份将驾驶状态传给 Spark 线程，物理线程仅读取不可变快照。 |
| 变速箱 | [Transmission](../src/main/java/com/redabysslucia/dragonrise_reforge/powertrain/Transmission.java) 处理挡位编号转换、接挡和冷却。[VehicleEngineTransmissionMixin](../src/main/java/com/redabysslucia/dragonrise_reforge/mixin/VehicleEngineTransmissionMixin.java) 处理手动选挡和软限速，在按键帧滞后时切断方向不符的请求。 |
| 发动机与离合 | [Engine](../src/main/java/com/redabysslucia/dragonrise_reforge/powertrain/Engine.java) 计算拖挡、熄火和恢复，[Clutch](../src/main/java/com/redabysslucia/dragonrise_reforge/powertrain/Clutch.java) 控制滑摩与动力通断，[EngineWear](../src/main/java/com/redabysslucia/dragonrise_reforge/powertrain/EngineWear.java) 记录磨损和扣除耐久。 |
| 服务端更新 | [DrivingServer](../src/main/java/com/redabysslucia/dragonrise_reforge/powertrain/DrivingServer.java) 在世界 tick 末尾统一确认挡位、结算磨损和发布状态。转向限制在 [Steering](../src/main/java/com/redabysslucia/dragonrise_reforge/powertrain/Steering.java)。 |
| 客户端读数 | [DrivingClientTicker](../src/main/java/com/redabysslucia/dragonrise_reforge/client/driving/DrivingClientTicker.java) 每 tick 更新 [VehicleRpm](../src/main/java/com/redabysslucia/dragonrise_reforge/client/driving/VehicleRpm.java) 和 [VehicleGearDisplay](../src/main/java/com/redabysslucia/dragonrise_reforge/client/driving/VehicleGearDisplay.java)，再调度音效。换挡音跟随实际接合挡变化。 |
| 音效 | [VehicleAudioManager](../src/main/java/com/redabysslucia/dragonrise_reforge/client/audio/VehicleAudioManager.java) 管理声音数量与实例回收。[EngineLoopSound](../src/main/java/com/redabysslucia/dragonrise_reforge/client/audio/EngineLoopSound.java) 负责引擎音高和音量，[ShiftSound](../src/main/java/com/redabysslucia/dragonrise_reforge/client/audio/ShiftSound.java) 监听实际切挡，[MovementLoopSound](../src/main/java/com/redabysslucia/dragonrise_reforge/client/audio/MovementLoopSound.java) 按车速播放行驶声。 |
| HUD | [HUD 注入](../src/main/java/com/redabysslucia/dragonrise_reforge/mixin/VehicleHudOverlayRpmMixin.java) 只负责接入 SBW。[VehicleHUD](../src/main/java/com/redabysslucia/dragonrise_reforge/client/hud/VehicleHUD.java) 绘制转速与挡位，[RpmWarning](../src/main/java/com/redabysslucia/dragonrise_reforge/client/hud/RpmWarning.java) 判断提示颜色。 |

### 驾驶状态与网络同步

- [DrivingServer](../src/main/java/com/redabysslucia/dragonrise_reforge/powertrain/DrivingServer.java) 按驾驶席管理状态，校验乘员、载具、升降方向和 6 tick 冷却。客户端仅上报模式偏好和单步操作。服务端应用策略后，通过 [DrivingSyncMessage](../src/main/java/com/redabysslucia/dragonrise_reforge/network/message/DrivingSyncMessage.java) 将挡位、模式、驾驶员和熄火状态发给跟踪该车的玩家，新进入跟踪范围时补发当前状态。
- 服务端在入服和 `/reload` 时通过 [PowertrainSyncMessage](../src/main/java/com/redabysslucia/dragonrise_reforge/network/message/PowertrainSyncMessage.java) 同步解析后的自定义动力参数。变速箱类型直接取自 SBW 已计算的车辆数据。内置服务器使用同一份只读参数快照，车辆状态按实体对象区分两端。
- [DrivingState](../src/main/java/com/redabysslucia/dragonrise_reforge/powertrain/DrivingState.java) 保存驾驶员、模式、槽位、熄火标记和发动机反馈。驾驶状态包在原有字段后追加一个可选字节，记录 32 级负载和是否在换挡。仅负载变化时每 4 tick 最多同步一次，换挡和熄火等状态变化立即同步。[DrivingNetwork](../src/main/java/com/redabysslucia/dragonrise_reforge/network/DrivingNetwork.java) 负责请求、广播、追踪补发和参数同步。网络包在 [ModNetwork](../src/main/java/com/redabysslucia/dragonrise_reforge/network/ModNetwork.java) 中按协议 2 的顺序注册，服务端同步 `EngineInfo.EngineAudio` 扩展参数。原生传动比在刚体装配时解析，修改 `Physics.Transmission` 后请重新生成车辆再验证。

### 验证方法

运行 `gradlew.bat gearboxRegression` 或 `gradlew.bat test` 可验证 SBW 原生轮式和履带变速箱、挡位编号互转、换向制动、跨线程旧油门过滤、手动按键位、离合与转速、熄火和磨损、连续切挡、坡道制动、拖挡反馈和告警颜色、协议 2 字段顺序以及项目车型数据的同步与清空。

双人实机验收时，在专用服分别测试 AUTO 和三个强制策略。驾驶员挂 N 后让副驾驶上车、按换挡键、换座再下车，确认只有当前驾驶员能改变挡位。最后在行驶中执行 `/reload`，核对两端 HUD、动力和发动机耐久。
