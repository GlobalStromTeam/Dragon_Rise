# 脚本实体生成器与脚本载具生成器

想在玩家进入指定区域时自动派兵，可使用[实体传感器与伏击触发](entity-sensor.md)。传感器版包含本页的所有功能，安装传感器版即可。

适用 Minecraft Java 1.20.1、Forge 47.4.0、[SBW 0.8.10 快照 03cec170](sbw-0810.md)。客户端和服务端换用同一份 `-sbw0810-spawners-forge.jar`，移走旧版 Dragon Rise，保留其他依赖。本版包含 [P0 命令与计分板](command-blocks.md)。单人地图开启作弊，专服使用命令方块需启用 `enable-command-block=true`。不需要额外脚本模组。

## 先接一个按钮

用具有管理员权限的创造模式角色，从 Dragon Rise 杂项栏拿出生成器，或在聊天框输入下列命令。

```mcfunction
/give @s dragonrise_reforge:script_entity_spawner
/give @s dragonrise_reforge:script_vehicle_spawner
```

- **青绿色人形**是实体生成器。放在平地上，右键输入 `minecraft:zombie`，数量填 4，保存。在非和平难度的夜间按下按钮，四只僵尸会从方块上方分散生成。
- **橙色坦克**是载具生成器。右键输入 `dragonrise_reforge:t55a`，选择敌军车组，保存。留出平地和上方空间。也可以选空车供玩家驾驶。
- 每次从无电到有电触发一次，持续通电只亮灯。冷却期间的脉冲会被忽略。关掉“红石触发”仍可用命令或事件调用。关闭“启用”则停止全部生成。
- 两种方块均不定时补员。需要周期生成时，连接原版红石时钟或用计分板控制间隔。原来的载具部署器仍保留自动补车功能。

## 实例 · 击杀哨兵后派出装甲增援

在同一维度的已加载空地试跑。假设哨兵生成器位于 `100 64 200`、载具生成器位于 `124 64 200`。把坐标替换为实际位置。下文按命令方块和函数的格式书写，聊天框执行要加 `/`。前两行会放置方块，只在对应位置为空气时执行。如果已手动放置，直接从第三行开始。

```mcfunction
setblock 100 64 200 dragonrise_reforge:script_entity_spawner keep
setblock 124 64 200 dragonrise_reforge:script_vehicle_spawner keep
dr spawner set 124 64 200 dragonrise_reforge:t55a {Event:"bridge:backup",Crew:"terrorist",Tag:"dr_watch.convoy",Redstone:0b,Data:{Tags:["dr_mission"]}}
dr spawner set 100 64 200 dragonrise_reforge:terrorist_sniper {Event:"bridge:start",OnDeath:"bridge:backup",Tag:"dr_mission",Data:{Tags:["dr_hold"]}}
```

按下哨兵生成器旁的按钮，或单独执行以下一行。哨兵死亡后会发出 `bridge:backup`，第二块会生成一辆带车组的 T-55A。两个生成器可以不连红石线。

```mcfunction
dr event bridge:start
```

想让击毁坦克后再刷一队维和兵，可放第三块实体生成器，并在开局前追加以下设置。事件在单位生成时写入，已经生成的旧车保留旧设置。

```mcfunction
dr spawner config 124 64 200 {OnDeath:"bridge:relief"}
dr spawner set 100 64 230 dragonrise_reforge:peacekeeper_china {Event:"bridge:relief",Count:4,Tag:"dr_aggressive"}
```

普通生物死亡即时发出事件。载具击毁延后两个游戏刻发送，避开 SBW 下一刻的爆炸。卸载区块或直接移除载具不会触发击毁。**每个单位死亡都会发送一次**。需要整组清空后才开门时，请用 `dr_watch.组名` 和 `dr_deaths` / `dr_destroyed` 累计后再发事件，参见[检查站例子](command-blocks.md#五分钟试做一个检查站)。

## 接口速查

所有指令需要权限等级 2，支持原版相对坐标和 `execute`。命名事件只发送给执行维度内已加载且监听同名事件的方块，不会强制加载区块。不同副本可用不同事件名。

| 命令 | 用途 |
| --- | --- |
| `dr spawner set <坐标> <实体ID> [配置]` | 替换整套配置，省略字段恢复默认。方块种类须与实体匹配 |
| `dr spawner config <坐标> <配置>` | 只覆盖提供的字段。写入 `Data` 会整体替换原来的实体 NBT |
| `dr spawner trigger <坐标>` | 直接启动该位置的生成器。无需绑定事件 |
| `dr event <事件ID>` | 广播给同一维度内所有同名监听器 |
| `dr spawner get <坐标>` | 显示配置、状态、最近一次尝试的生成数，返回该数 |

直接触发和广播返回实际生成的主体数量，车组不另计数。没有生成时命令失败，可接有条件连锁或用 `execute store result` 计数。

```mcfunction
scoreboard objectives add mission dummy
execute store result score #spawned mission run dr event bridge:start
dr spawner config 100 64 200 {Enabled:0b}
dr spawner config 100 64 200 {Enabled:1b,Event:"bridge:next",Cooldown:100}
dr spawner get 100 64 200
```

| 配置项 | 设定 |
| --- | --- |
| `Type` | 可召唤的实体注册名。实体方块可用原版和模组实体，SBW 及 DR 载具归载具方块 |
| `Event` | 监听事件，如 `bridge:start`。留空不监听 |
| `OnDeath` | 生物死亡或载具击毁时发送的事件名。也可给现有单位加 `dr_emit.bridge:backup` 标签 |
| `OnSpawn` | 每个主体成功生成后各执行一次原版函数，以该单位为 `@s`，使用其所在位置和朝向 |
| `Count` | 默认 1。实体每次 1–16 个，按间隔 2 格的方阵向 +X 和 +Z 展开。载具一次 1 辆 |
| `X`、`Y`、`Z` | 相对方块的偏移，各为 −64 到 64 的整数，默认 `0 1 0`。障碍物、越界或未加载的点位跳过 |
| `Yaw` | 整数角度，−360 到 360。0 朝南，90 朝西 |
| `Tag`、`Team` | 额外的实体标签和已建立的原版队伍。可用 `Data:{Tags:["dr_hold","dr_mission"]}` 追加多个标签 |
| `Cooldown` | 成功后冷却 1–72000 游戏刻，默认 20。红石、广播和直接触发共用。编辑不会清除冷却 |
| `Redstone`、`Enabled` | 默认均为 `1b`。分别控制红石输入和总开关 |
| `Crew` | 空字符串表示空车。`terrorist` 支持 BA-10、T-55A，`peacekeeper` 支持 T-72B3、豹 1、AMX-56。自动车组沿用补给站补弹规则。默认加满载具能量，可用 `Data.Energy` 覆盖 |
| `Data` | 额外的实体 SNBT，最多 4096 字符。不要写入实体 ID、UUID、位置、速度、旋转、乘客、维度或队伍。非空时沿用带 NBT 召唤逻辑，生物不再额外随机初始化装备 |

## 数据包、KubeJS 和 Java

数据包函数、命令方块和 KubeJS 的服务端命令入口都可执行 `dr event bridge:start`。来自其他维度时可显式使用 `execute in minecraft:overworld run dr event bridge:start`。地图作者也可以在“事件与脚本”页将生成函数设为 `bridge:equip`，在数据包的 `data/bridge/functions/equip.mcfunction` 写入下列内容并重载数据包。

```mcfunction
tag @s add dr_infinite_ammo
tag @s add dr_mission
playsound minecraft:block.note_block.bell master @a[distance=..24] ~ ~ ~ 1 1
```

函数在服务端以最高 2 级权限执行，找不到函数时本次生成会被阻止。请勿让函数无限循环触发生成器。相同生成器有重入保护和冷却。当前未增加 KubeJS 专用依赖。

Java 接入位于 `com.redabysslucia.dragonrise_reforge.spawner`。在服务器主线程调用 [ScriptSpawners](../src/main/java/com/redabysslucia/dragonrise_reforge/spawner/ScriptSpawners.java) 的 `trigger(ServerLevel, BlockPos)` 或 `emit(ServerLevel, ResourceLocation)`。Forge 事件总线提供 [ScriptSpawnerEvent](../src/main/java/com/redabysslucia/dragonrise_reforge/spawner/ScriptSpawnerEvent.java) 的 `Before`（每次启动，可取消）和 `Spawned`（每个已生成主体一次，可获取 `entity`）。两者均可读取 `level`、`spawner` 和 `cause`。来源分为 `REDSTONE`、`DIRECT` 和 `EVENT`。
