# 恐怖分子 NPC 的实体参数和武器切换

适用于龙之崛起 Forge 1.20.1 和 SBW 0.8.10 快照 5fc11614。首次使用需加载新版模组。参数由服务器按实体保存，加载新版后可直接使用原版命令调整。

## 命令示例

每次复制一行。下例生成带有 `dr_demo` 标记的普通步兵，初始散布减半、伤害加倍、关闭避机。后续命令只选距离命令执行位置最近的一名带标记的同类实体。多次生成时，可为每名 NPC 使用不同标签。

```mcfunction
/summon dragonrise_reforge:terrorist ~ ~ ~ {Tags:["dr_demo"],DrSpreadMultiplier:0.5f,DrDamageMultiplier:2.0f,DrAvoidAircraft:0b}
```

调整为零额外散布、半伤、开启避机。只改一个参数时，花括号里只写该字段即可。

```mcfunction
/data merge entity @e[type=dragonrise_reforge:terrorist,tag=dr_demo,sort=nearest,limit=1] {DrSpreadMultiplier:0.0f,DrDamageMultiplier:0.5f,DrAvoidAircraft:1b}
```

读取当前值。最后的 `100` 把倍率按百分比显示，去掉它可读取原始浮点数。

```mcfunction
/data get entity @e[type=dragonrise_reforge:terrorist,tag=dr_demo,sort=nearest,limit=1] DrSpreadMultiplier 100
/data get entity @e[type=dragonrise_reforge:terrorist,tag=dr_demo,sort=nearest,limit=1] DrDamageMultiplier 100
/data get entity @e[type=dragonrise_reforge:terrorist,tag=dr_demo,sort=nearest,limit=1] DrAvoidAircraft
```

恢复三个参数的默认值，保留原有武器、弹药和任务命令。

```mcfunction
/data merge entity @e[type=dragonrise_reforge:terrorist,tag=dr_demo,sort=nearest,limit=1] {DrSpreadMultiplier:1.0f,DrDamageMultiplier:1.0f,DrAvoidAircraft:1b}
```

修改地图里已有的 NPC 时，也可去掉 `tag=dr_demo,`，在选择器中加入 `distance=..10,` 限制选择范围。用下面的 ID 替换示例里的实体类型。

| 角色 | 实体 ID |
|---|---|
| 普通步兵 | `dragonrise_reforge:terrorist` |
| 狙击手 | `dragonrise_reforge:terrorist_sniper` |
| 反坦克手 | `dragonrise_reforge:terrorist_anti_tank` |
| 防空兵 | `dragonrise_reforge:terrorist_anti_air` |
| 驾驶员 | `dragonrise_reforge:terrorist_driver` |
| 飞行员 | `dragonrise_reforge:terrorist_pilot` |
| 自爆兵 | `dragonrise_reforge:terrorist_bomber` |

## 范围与限制

| 字段 | 默认 | 有效范围 | 生效位置 |
|---|---|---|---|
| `DrSpreadMultiplier` | `1.0f` | 0 至 10 | 手持武器的随机散布，数值越大越不准。0 消除本模组传入的随机偏差，弹道、目标移动、遮挡、导引与武器自身机制仍会影响命中。 |
| `DrDamageMultiplier` | `1.0f` | 0 至 100 | 归属于该 NPC 的对外伤害。0 阻止扣血，允许小数。不会改变该 NPC 本身的承伤。 |
| `DrAvoidAircraft` | `1b` | `0b` 或 `1b` | 关闭时释放已在执行的对空疏散和任务坦克驾驶员找屋顶掩护的动作，开启后恢复该角色原来的判断。 |

旧存档缺字段时使用默认值。倍率超出范围会截到边界，非数值或非有限值回退到 1。原本没有遇机疏散行为的防空兵、飞行员和自爆兵不会多出该行为。避机开关不改变地面掩体、躲避友军车辆、阵营、视线和防空武器锁定。

伤害按每段实际结算一次。生物使用扣血前的最终伤害，SBW 载具使用经过装甲修正后、分配到部件和车体前的伤害。枪弹、穿甲分段、近战、可识别所有者的爆炸均适用。不会把仅归属于载具的伤害猜给当前驾驶员。无法找到攻击者、方块破坏、击退、环境伤害和其他模组直接设置生命值的操作不受控制。吸收盾和护甲耐久按各自机制处理。

## 半砖和屋顶

徒步枪手从服务器实际发射位置检查玩家胸口。胸口被挡时，按当前姿态检查眼位、头顶内侧、两侧和下身。寻敌和射击使用同一个可见部位。长方体碰撞、半砖的实际碰撞形状、已生效的 SBW 烟幕和友军射线检查仍然生效。

## 手持武器

- 去除普通步兵 AK 的 300 RPM 覆盖，以及本体枪表附加的半自动等待。射击读取当前枪的 RPM、RPM 倍率、射击模式和 SBW 半自动附加间隔。整刻无法精确表示时保留余量，每刻最多一发。弹药、瞄准、装填、拉栓、友军挡线和服务器 TPS 均可能降低实际射速。
- 反坦克手和防空兵徒步遇到步行玩家时使用 SKS。优先处理符合本兵种条件且可见的载具目标，反坦克手使用 RPG 对付地面车辆，防空兵用 Igla 对付离地且未入水的航空器。沿用发射器最小距离 12 格、目标有效性、阵营和射线检查。机组和固定炮位保持自己的火控。
- 两把枪各自保存弹匣、备弹、武器数据和开火冷却。只在第一次需要 SKS 时发放，收起的枪不占副手，也不另走一遍掉落。避免手动编辑内部状态 `DrFireDelay`、`DrStowedWeapon` 以及 SBW 的枪械存档。
