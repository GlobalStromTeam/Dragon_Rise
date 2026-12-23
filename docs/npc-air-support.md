# 飞行员、驾驶员和维和人员

## 在游戏内验证

以下命令需要权限等级 2。先在主世界开阔地测试，保持附近区块正常模拟。敌机只会选择同一维度内可见、能攻击的生存或冒险模式玩家。

```mcfunction
/function dragonrise_reforge:spawn/mig29m_patrol
/dr spawn air mig29m @p
/dr spawn air mi24v @p
/dr spawn air mi24p @p
```

第一条是独立的米格-29M 巡逻函数，也可用 `/dr spawn vehicle mig29m_patrol`。它在执行点北面 88 格、上方 48 格的已加载区块召唤一架向南飞行的米格，机上有 `dragonrise_reforge:terrorist_pilot`、燃料和两枚 GB-500。请为它预留空域。初始速度 1.95 格/刻，起落架已收起。首次地形同步可能让 SBW 暂时清零速度，物理体开始积分时会补足初速。原来的 `t55a_patrol` 保持不变。

另外三条从目标附近寻找空域，可用于地形复杂的位置。米-24V 用火箭，米-24P 近距离还能用机炮。米格-29M 用第四挂架的 GB-500 对可见地面目标投弹，投弹后飞越并脱离。飞行员读机头、速度和前方地形，失去视野后只保留最后看到的位置，搜索其他目标，连续 160 刻未发现目标后结束本次出击。任务飞机最长存续 120 秒，失去驾驶员、耗尽能源或即将飞出实体模拟区时也会退出。

已有飞机可用 `/dr vehicle crew @e[type=dragonrise_reforge:mi24v,sort=nearest,limit=1] terrorist` 安排驾驶员。空机需要自行准备能源和弹药。米格请使用空中生成函数，外部米格需已在空中且第四挂架选中 GB-500。单独刷出的飞行员在地面作为持手枪的步兵行动，只有坐在这三种飞机的 0 号席时才启用飞行控制。

## KubeJS 接入

服务端脚本可以直接调用下列入口。传入 `ServerLevel` 和同维度的 `ServerPlayer`。返回值为载具或 `null`。脚本可把袭击标签加到返回的载具上，驾驶员在 0 号席。任务结束时传入原载具即可，只处理本接口或空中函数创建的任务机。玩家已接管的飞机会保留。

```js
const DrAirRaid = Java.loadClass('com.redabysslucia.dragonrise_reforge.entities.AirRaid')
const plane = DrAirRaid.spawn(player.level, 'mi24v', player) // 也接受 mi24p、mig29m
if (plane) plane.addTag('my_raid')
// 结束袭击时
if (plane) DrAirRaid.dismiss(plane)
```

## 便携电台与 AC-130

将 `run/kubejs/server_scripts/radio.js` 与原有 `dr_supply.js` 一起部署在服务端。电台主手右键打开菜单，左侧保留空投，中央显示击杀点数，右侧呼叫支援。脚本顶部的 `DR_AC130_PRICE` 默认 12 点，`DR_AC130_SECONDS` 默认 60 秒，时长支持 1 至 600 秒。服务端先检查余额，成功创建飞机和两名维和人员后才通过 `global.drPay` 扣点。重复呼叫附近仍在支援的同一玩家的飞机、缺少安全空域或创建失败均不收费。

支援使用 `AirSupport.call(player, seconds)`。AC-130 的原生 SBW 盘旋中心留在呼叫时的维度和 X/Z，巡航高度取呼叫点上方 40 格并按周围地形提高。原生飞控管理姿态、转向、油门和避障，额外用 SBW 物理冲量限制盘旋漂移。炮手独立搜索中心附近的地面恐怖分子，使用第二席的 40 毫米炮。友军或玩家在弹道和爆炸危险区时会停火或换目标。地面防空兵可锁定载具本身。期限结束、机组损失或飞出实体模拟区时结束支援。没有持续加载区块，卸载期间到期的任务在恢复模拟后清理。

## 地面驾驶员

`dragonrise_reforge:terrorist_driver` 每隔约一秒搜索附近 28 格的可用车辆，优先已分配的巡逻车。普通车辆须有能源、静止或近乎静止、未锁定且所有乘员席为空。接近时临时预约，上车前再检查。玩家始终可先行上车。驾驶员操作 0 号席，BA-10、T-55A 继续使用专用火控，其他支持的轮式和履带底盘只控制行驶。维和驾驶员仍只使用带 `dr_un_patrol` 的指定车辆。

## 维和人员生成蛋

创造栏各标签页和搜索隐藏旧蛋。杂项栏、搜索和中键选取统一给出 `dragonrise_reforge:peacekeeper_spawn_egg`。实体种类、装备和旧刷怪蛋注册名保持不变，旧存档仍可使用。新蛋按实际生成方块的群系选取现有地区小队，组内四种实体等概率，包含两国的蓝盔与无盔版本。

| 群系 | 小队 | 变种 |
| --- | --- | --- |
| 热带草原、恶地 | `peacekeepers_africa` | 尼泊尔、加纳 |
| 沙漠、丛林、红树林沼泽 | `peacekeepers_asia` | 中国、印度尼西亚 |
| 平原、向日葵平原及其余群系 | `peacekeepers_europe` | 法国、意大利 |

群系对应沿用项目三种城市的地区主题和既有小队编制。对着刷怪笼使用时，按笼子所在群系选一次并写入实际实体类型。发射器按出口位置选择。
