# Dragon Rise 命令方块手册 · P0 试用

**区域伏击**。请使用[实体传感器版和伏击示例](entity-sensor.md)。这个版本包含[脚本实体与载具生成器](script-spawners.md)和下文全部 P0 命令。只装一份 Dragon Rise 即可。

适用于 Minecraft Java 1.20.1、Forge 47.4.0 和 [SBW 0.8.10 快照 03cec170](sbw-0810.md)。试用时，客户端和服务端用同一份以 `-sbw0810-p0-forge.jar` 结尾的文件替换旧版 Dragon Rise，保留原有依赖。建议先在测试世界试跑。单人世界开启作弊，专服设置 `enable-command-block=true`。

下文按命令方块或 `.mcfunction` 写法给出，每行一块。在聊天框执行时在行首加 `/`。DR 命令需要权限等级 2。无需安装 KubeJS、外部数据包或放置战局控制台。

## 两块命令方块试跑

在非和平难度的平地上，把脉冲命令方块的箭头对准连锁命令方块。第一块设为无条件、需要红石，第二块设为有条件、保持开启。各填一行，按一次按钮。确保附近没有其他带 `dr_infantry` 的单位。

```mcfunction
dr spawn squad infantry ~8 ~ ~7
dr ai hold @e[tag=dr_infantry,distance=..18]
```

会出现三名步枪手和一名狙击手。第二块会显示 4 人接令。需要把人数存入计分板时，先创建 `scoreboard objectives add demo dummy`，再把第二块改为 `execute store result score #count demo run dr ai hold @e[tag=dr_infantry,distance=..18]`。他们会留在原地，发现敌人仍会开火。重复按按钮会再生成一队。

**换成合作打僵尸**。另找一块夜间或有屋顶的空地。把以下两行分别放入两个独立的脉冲命令方块，方块相邻，沿 X 轴正方向（东）预留 20 格平地。第一块按一次部署维和兵，第二块每按一次来一只僵尸。两条都是原版 `summon`，维和兵的驻守、主动迎击和无限备用弹药由标签开启。

```mcfunction
summon dragonrise_reforge:peacekeeper_china ~4 ~ ~ {Tags:["dr_hold","dr_aggressive","dr_infinite_ammo"],PersistenceRequired:1b}
summon minecraft:zombie ~16 ~ ~ {PersistenceRequired:1b}
```

## 五分钟试做一个检查站

在独立测试地图中，找一片已加载的空地，使用非和平难度。以下例子入口在 `100 65 200`，敌军部署在 `120 65 200`，门旁红石输入在 `130 65 200`。把坐标改成自己地图的点位，红石输入处预留一个空格。

**一次性准备**。给关卡建两个计分项，在桥头放一个原版 Marker。已有同名计分项时先确认类型是 dummy，避免覆盖其他玩法。重复试跑只重置分数，保留同一个 Marker。

```mcfunction
scoreboard objectives add dr_deaths dummy
scoreboard objectives add bridge dummy
summon minecraft:marker 100 65 200 {Tags:["bridge_start"]}
scoreboard players set #stage bridge 0
scoreboard players set #bridge dr_deaths 0
```

**触发伏击**。第一块设为循环、无条件、保持开启。后续四块沿箭头依次连接，设为连锁、有条件、保持开启。第一次有非旁观玩家靠近标记时，生成四名敌军并令其原地防守。部署点附近应只放这一组带 `dr_infantry` 的士兵。

```mcfunction
execute if score #stage bridge matches 0 at @e[type=minecraft:marker,tag=bridge_start,limit=1] if entity @a[distance=..8,gamemode=!spectator] run scoreboard players set #stage bridge 1
dr spawn squad infantry 120 65 200
execute positioned 120 65 200 run tag @e[tag=dr_infantry,distance=..5] add dr_watch.bridge
dr ai hold @e[tag=dr_watch.bridge]
title @a title {"text":"清除检查站守军","color":"gold"}
```

**消灭四名守军后开门**。另一排放一块循环和两块有条件连锁，全部保持开启。使用死亡事件计数后，守军离开视野或所在区块暂时卸载都不会开门。

```mcfunction
execute if score #stage bridge matches 1 if score #bridge dr_deaths matches 4.. run scoreboard players set #stage bridge 2
setblock 130 65 200 minecraft:redstone_block
title @a title {"text":"检查站已开放","color":"green"}
```

**重开**。等上一波全部死亡，移走红石块，清零 `#bridge dr_deaths`，最后将 `#stage bridge` 设为 0。若上一波尚有残兵，先移除其监测标签并处理残兵。多人同时开不同场地时使用不同的标记、组名和阶段分数。P0 不自动保存背包或回滚地形。

## 直接调用预设

```mcfunction
dr spawn squad infantry ~ ~ ~
dr spawn vehicle t55a_patrol ~ ~ ~
execute positioned 120 65 200 run function dragonrise_reforge:spawn/t55a_patrol
```

后两行是两种等效用法，任选一条。省略坐标时使用当前执行位置。可以结合 `execute at` 在多个 Marker 处生成。预设由本模组 [spawn 目录](../src/main/resources/data/dragonrise_reforge/functions/spawn)下的原版函数提供，可由数据包覆盖。生成返回值沿用函数执行结果，统计实际单位数时用选择器。

| 入口 | 预设名 | 编组 |
| --- | --- | --- |
| `dr spawn squad` | `infantry` | 三名步枪手和一名狙击手，带 `dr_infantry` 和 `dr_mission` |
| `dr spawn squad` | `anti_tank` | 两名步枪手和两名反坦克兵，带 `dr_anti_tank` 和 `dr_mission` |
| `dr spawn squad` | `peacekeepers_asia`、`peacekeepers_africa`、`peacekeepers_europe` | 四名维和兵 |
| `dr spawn squad` | `peacekeepers_armor` | 三辆带车组的维和坦克 |
| `dr spawn vehicle` | `t55a_patrol`、`ba10_patrol`、`t72b3_patrol`、`amx56_patrol`、`leopard_1_patrol` | 指定巡逻车辆、乘员和补给 |
| `dr spawn vehicle` | `convoy` | 前后各一辆 BA-10，中间一辆 T-55A，沿 Z 轴间隔 10 格 |
| `dr spawn vehicle` | `reinforcements` | 一辆 BA-10 和一个步兵班 |
| `dr spawn vehicle` | `mig29m_patrol` | 在执行点北面 88 格、上方 48 格生成带飞行员、已有初速的米格-29M |
| `dr spawn air` | `mi24v @p`、`mi24p @p`、`mig29m @p` | 在目标附近寻找已加载的空域并派出一架敌机 |

独立召唤可用 `/function dragonrise_reforge:spawn/mig29m_patrol`。详见[飞行员、驾驶员和维和人员](npc-air-support.md)。

车队预设只负责布置车辆，各车按自己的 AI 活动。请预留平坦空间并加载整个部署区域。原有车队预设沿用生存行为，需要免凶兆时给相关车组成员添加 `dr_mission`。

## 队伍、标签与命令

普通 `team join` 即可调换阵营。交战双方都有原版队伍时，同队互相掩护，不同队可交战，即使使用同款 NPC。缺少一方队伍时沿用原有敌友逻辑。DR 车组作战时优先使用车体队伍，离车后按个人队伍判断。车体不会改写乘员在原版计分板中的队籍。创造和旁观玩家不作为攻击目标。敌我识别不会关闭所有外部模组的爆炸或碰撞伤害。

```mcfunction
team add defenders
team join defenders @a[team=]
team join defenders @e[type=dragonrise_reforge:peacekeeper_china]
tag @e[type=dragonrise_reforge:peacekeeper_china] add dr_aggressive
```

| 原版标签 | 效果 |
| --- | --- |
| `dr_hold` | 停止主动移动，仍可瞄准和开火 |
| `dr_passive` | 停火，清除当前目标。需要留在原地时再加 `dr_hold` |
| `dr_aggressive` | 加快搜索并主动攻击僵尸等敌对生物，同队和停火规则优先 |
| `dr_no_reinforcement` | 遇袭时不向周围友军求援 |
| `dr_no_retreat` | 步兵不因遇到装甲车主动逃跑，巡逻车驾驶员不主动倒车 |
| `dr_infinite_ammo` | 武装 NPC 或载具拥有无限备用弹药，仍有装填和射速限制 |
| `dr_no_drop` | 关闭武装 NPC 的死亡物品与经验掉落，阻止载具残骸战利品生成 |
| `dr_no_omen`、`dr_mission` | 击杀带标签的敌军不授予袭击凶兆。任务标记不隔离原版击杀统计 |
| `dr_patrol`、`dr_un_patrol` | 标记阵营巡逻车辆。敌方驾驶员还会寻找未上锁的闲置地面车辆，维和巡逻车除外 |
| `dr_watch.组名` | 直接贴在要统计的实体上。组名用 1 至 32 个英文字母、数字、下划线、点或短横线 |

`dr ai` 作用于选中的武装 NPC 及选中载具上的武装乘员。命令会替换之前的行为指令和个人的驻守、停火、积极搜索标签。车体上的显式标签仍然生效。需要多个行为叠加时使用原版 `tag`。以下命令是独立示例，`squad`、`leader`、`enemy` 是地图作者自行添加的标签。

```mcfunction
dr ai hold @e[tag=squad]
dr ai defend @e[tag=squad] 120 65 200 8
dr ai follow @e[tag=squad] @e[tag=leader,limit=1]
dr ai attack @e[tag=squad] @e[tag=enemy,limit=1]
dr ai ceasefire @e[tag=squad]
dr ai aggressive @e[tag=squad]
dr ai resume @e[tag=squad]
```

守点半径为 1 至 128 格，范围内停驻。跟随可指向玩家、实体或原版 Marker。攻击指令接受存活敌人和有驾驶员的敌车，仍需满足视线、射程和兵种限制。命令返回实际接令的 NPC 人数。同队、无效目标和权限不足会报错。

## 载具与袭击

```mcfunction
dr vehicle repair @e[tag=truck]
dr vehicle resupply @e[tag=truck]
dr vehicle lock @e[tag=truck] true
dr vehicle crew @e[tag=empty_t55] terrorist
dr vehicle crew @e[tag=empty_t72] peacekeeper
execute store result score #hp bridge run dr vehicle health @e[tag=truck,limit=1]
execute store result score #ammo bridge run dr vehicle ammo @e[tag=truck,limit=1] 0
```

修复车体、轮组、引擎和炮塔，不复活残骸。补给沿用补给站的数据包规则，补弹和附加物资，不修车。上锁用 `true`，解锁用 `false`。操作返回实际变化的车辆数。组建车组要求空车且未上锁，敌军支持 BA-10、T-55A、米-24V、米-24P 和米格-29M，维和兵支持 T-72B3、豹 1、AMX-56。车组命令不附赠弹药或燃料。查询选一辆车，座位从 0 开始，省略时查询 0 号座。有效查询可能返回 0，读取数值请用 `execute store result`。

```mcfunction
dr raid start ~ ~ ~ 2
dr raid stop ~ ~ ~
```

在主世界非和平难度、允许袭击的空地执行。等级 1 至 3 分别对应 2 至 4 波。临时村民需要附近可用地面。停止只影响目标 32 格内由命令发起的袭击。关掉自然刷怪不阻止手动波次。仍沿用村庄袭击对有效防守玩家、离场超时和生成空间的要求。

## 按需启用计分板

只创建要用的 `dummy` 计分项。DR 不主动创建计分项，也不覆盖其他类型。事件发生时累加，状态约每 5 个游戏刻更新。先建计分项，再开始战斗。

| 计分项 | 读谁的分数 | 含义 |
| --- | --- | --- |
| `dr_kills`、`dr_npc_kills` | 玩家 | 击杀生物总数，其中击杀 DR 武装 NPC 的数量单列 |
| `dr_vehicle_kills` | 玩家 | 被毁车辆最后一次有效攻击来自该玩家，归属窗口为 200 游戏刻 |
| `dr_damage` | 玩家 | 造成的生物和载具伤害，每 1 点伤害记 10 分，按次四舍五入 |
| `dr_supply` | 车辆及当时车内玩家 | 实际获得补给的次数，同次多个物资只记 1 次 |
| `dr_in_vehicle`、`dr_seat` | 玩家或武装 NPC | 是否乘坐 SBW 车辆，座位从 0 开始，未乘坐时为 -1 |
| `dr_vehicle_hp` | 车辆或乘员 | 车体剩余耐久向上取整，残骸或未乘坐时为 0 |
| `dr_ammo` | 车辆、乘员、步兵或玩家 | 车辆 0 号位、乘员当前席位或手持 SBW 武器当前弹量 |
| `dr_alert` | 武装 NPC | 有存活的攻击目标时为 1，否则为 0 |
| `dr_deaths`、`dr_destroyed` | `#组名` | 带监测标签的生物死亡数、载具击毁数。车辆卸载或直接移除不计击毁 |

例如，先给任务车添加自定义标签 `boss`，再用下列命令监测指定车。即使车毁时没有玩家获得击杀归属，组计数仍然有效。最后一行可放到循环命令方块，外接比较器。

```mcfunction
scoreboard objectives add dr_destroyed dummy
scoreboard players set #convoy dr_destroyed 0
tag @e[tag=boss,limit=1] add dr_watch.convoy
execute if score #convoy dr_destroyed matches 1..
```
