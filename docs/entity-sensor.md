# 实体传感器与伏击触发

适用于 Minecraft Java 1.20.1、Forge 47.4.0 和 [SBW 0.8.10 快照 03cec170](sbw-0810.md)。客户端和服务端用同一份以 `-sbw0810-sensor-forge.jar` 结尾的 Dragon Rise 替换旧版，保留原有依赖。已包含[两个脚本生成器](script-spawners.md)与 [P0 命令](command-blocks.md)。建议在测试地图中试跑。专服使用命令方块需启用 `enable-command-block=true`。

## 不写脚本也能做伏击

1. 用创造模式管理员从杂项栏拿出紫色雷达图案的**实体传感器**、青色脚本实体生成器和橙色脚本载具生成器。也可在聊天框输入 `/give @s dragonrise_reforge:entity_sensor`。
2. 在入口下方放置传感器，右键打开“区域与筛选”。两组坐标是相对于传感器的方块偏移，两个角点都算在区域内。默认从 `-4 -1 -4` 到 `4 3 4`。默认玩家筛选包含创造模式，排除旁观。搭建时可选“生存或冒险模式玩家”。点“完成”后，编辑者能看到约 12 秒的紫色范围框，便于对齐入口。
3. 把模式设为“首进末出”。在“事件与红石”页填入进入事件 `bridge:ambush` 和离开事件 `bridge:armor`。保留红石“区域占用”即可同时接灯或门。
4. 在附近两处空地放置两个生成器。实体生成器填 `dragonrise_reforge:terrorist`，数量填 4，监听 `bridge:ambush`。载具生成器填 `dragonrise_reforge:t55a`，选敌军车组，监听 `bridge:armor`。只想由事件召唤时关闭这两个生成器的红石输入。
5. 走出区域再进入。第一位玩家进入时生成步兵，后续队友进入不会重复刷兵。队伍全部离开后才出动坦克。要让坦克同时出场，把它的监听事件改成 `bridge:ambush`。

只接红石也可以。将传感器贴着启用红石输入的生成器放置，或用红石粉连接。进入事件、离开事件和函数都可留空。选“进入脉冲”时，传感器每次检测到进入就输出一个 15 级脉冲。用红石灯测试接线最直观。

## 用命令布置检查站

下例假设地面高度为 64。请先选一片已加载的空地，按实际地图修改所有坐标。每行可放一个命令方块，也可在聊天框加 `/` 执行。前三行只会在空气位置放置方块。方块已放置时跳过这三行。

```mcfunction
setblock 100 65 200 dragonrise_reforge:entity_sensor keep
setblock 115 65 205 dragonrise_reforge:script_entity_spawner keep
setblock 130 65 200 dragonrise_reforge:script_vehicle_spawner keep
dr spawner set 115 65 205 dragonrise_reforge:terrorist {Event:"bridge:ambush",Redstone:0b,Count:4,Tag:"dr_mission",Data:{Tags:["dr_hold"]}}
dr spawner set 130 65 200 dragonrise_reforge:t55a {Event:"bridge:armor",Redstone:0b,Crew:"terrorist",Data:{Tags:["dr_mission"]}}
dr sensor area 100 65 200 96 65 196 104 69 204
dr sensor config 100 65 200 {Filter:"survival",Mode:"group",OnEnter:"bridge:ambush",OnLeave:"bridge:armor",Output:"presence"}
```

在非和平难度下切换至生存或冒险模式测试。以上示例把**离开**作为增援条件，死亡、断线、传送出区域或失去筛选资格也会改变区域人数。如果只有成功穿过桥的人才应触发坦克，建议在桥的另一头放第二个传感器，用它的进入事件触发。

## 命令与配置

命令需要权限等级 2，支持原版相对坐标和 `execute`。改配置时只覆盖写出的字段，清空某项事件时传空字符串。

| 命令 | 效果 |
| --- | --- |
| `dr sensor area <位置> <角点一> <角点二>` | 传入世界中的两个方块坐标，自动换算为相对传感器的位置。角点顺序不限，命令中的 `~` 相对执行位置 |
| `dr sensor config <位置> <SNBT>` | 修改配置。非法字段或超出限制时保留原设置 |
| `dr sensor get <位置>` | 显示配置和状态，返回最近一次扫描的目标数 |
| `dr sensor reset <位置>` | 清空记录和红石输出，重新武装一次性伏击。保留原配置和总开关 |

```mcfunction
dr sensor config 100 65 200 {Filter:"vehicle",Tag:"convoy",Team:"red",Mode:"each",Output:"leave",Pulse:6}
dr sensor config 100 65 200 {Enabled:0b}
dr sensor config 100 65 200 {Enabled:1b,OnLeave:""}
dr sensor reset 100 65 200
scoreboard objectives add mission dummy
execute store result score #inside mission run dr sensor get 100 65 200
```

| 字段 | 含义 |
| --- | --- |
| `X1 Y1 Z1`、`X2 Y2 Z2` | 以传感器为原点的两个对角点，各轴偏移 −256 至 256 格，总体积上限 2,097,152 个方块 |
| `Filter` | `player` 非旁观玩家，`survival` 生存或冒险玩家，`living` 生物和玩家，`npc` DR 武装 NPC，`vehicle` 有效 SBW/DR 载具，`any` 所有有效实体。也能直接填 `minecraft:zombie` 等完整注册 ID |
| `Tag`、`Team` | 同时满足指定原版实体标签和计分板队伍。各自留空表示不限。车体和乘员按各自实际标签、队伍筛选 |
| `Mode` | `group` 首进末出，`each` 逐个实体按 UUID 触发，`once` 完成一轮首进末出后等待重置 |
| `OnEnter`、`OnLeave` | 独立命名事件。发给同一维度内已加载且监听同名事件的生成器 |
| `EnterFunction`、`LeaveFunction` | 可选数据包函数 ID。函数执行原点在传感器中心。触发者仍在当前维度时用 `@s` 选中它，已移除时没有对应的执行实体 |
| `Output` | `presence` 占用期间保持 15 级信号，`enter` 进入脉冲，`leave` 离开脉冲，`both` 进出都发脉冲，`off` 关闭红石。输出时图案变红 |
| `Interval`、`Pulse` | 各为 1 至 200 游戏刻，默认每 2 刻扫描，脉冲持续 4 刻。脉冲重叠会延长通电时间 |
| `Enabled` | 默认 `1b`，设为 `0b` 时清空记录、关停输出，不发送离开事件 |

## 触发细节

- 实体碰撞箱与区域相交即算进入。检测按游戏刻采样，高速载具可能在两次扫描间穿过很薄的区域。可调至 `Interval:1` 并加宽区域。
- 首进末出看区域是否为空。两人同时换位而区域仍有人时，不触发边沿事件。逐个模式会先处理离开再处理进入。生成器仍受自己的冷却约束，同一刻多次发送不保证刷出多批。
- 避免生成物自身再次触发。用玩家筛选、任务标签或队伍隔离不同场地。进出事件与红石会同时工作，可按需关闭其中一条线路。
- 更改检测区域、筛选条件、触发模式，或手动重置后，会从空记录开始下一轮扫描，区域内已有的目标也会触发。单独修改事件名或红石模式不会清空已有目标。
- 不强制加载区块。非玩家目标最后所在区块暂时卸载时，保留原占用记录，等其位置再次可确认后再判断。要保证机关工作，请将传感器、检测区和生成器都放在加载范围内。
- 例如将 `EnterFunction` 设为 `bridge:welcome`，在数据包的 `data/bridge/functions/welcome.mcfunction` 写入 `title @s actionbar {"text":"前方有伏兵","color":"red"}`。想让每位队员都看到提示时使用逐个模式。函数以最高权限等级 2 执行。
- Forge 开发者可监听 [EntitySensorEvent](../src/main/java/com/redabysslucia/dragonrise_reforge/sensor/EntitySensorEvent.java)，读取 `level`、`sensor`、`entering`、`entityId`、`entity`、`eventId` 和 `count`。可从 KubeJS 的服务端命令入口直接调用上述 `dr sensor` 指令。
