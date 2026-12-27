# 平民 NPC · Forge 1.20.1

在创造栏的杂项页搜索“平民”，或在允许命令的测试世界里使用以下命令。两种实体均不会自然刷新，刷怪蛋、指令和地图脚本可以生成。平民没有武器和攻击目标，独立于敌军名单、战斗小队、击杀统计和袭村任务。

```mcfunction
/give @s dragonrise_reforge:civilian_male_spawn_egg
/give @s dragonrise_reforge:civilian_female_spawn_egg
/summon dragonrise_reforge:civilian_male ~2 ~ ~ {SkinVariant:2,VoiceVariant:1}
/summon dragonrise_reforge:civilian_female ~-2 ~ ~ {SkinVariant:4,VoiceVariant:2}
```

每种性别各有四套原创外观和两条固定声线。省略 NBT 时会随机选择。外观与声音独立选择，存档、重进和重新跟踪后保持一致。男款用经典臂宽，女款用细臂。每条声线均有两句英文求助、一个痛呼、一个目击惊叫、一个擦身惊呼。通过“友好生物”音量调节，打开字幕可见反应类别。

## 右键护送

准星对准一名平民，**单击右键**让这名平民跟随你。松开后再点同一个平民即可解除。建议使用空主手，避免其他模组优先拦截瞄准或标记键。提示只在操作者的快捷栏上方显示。

- 每名平民单独选择，一名玩家可带多人。已在跟随的平民不会被另一名玩家抢走。主手触发，副手不切换。同一玩家对同一人的连续输入会去重，松开后间隔约 0.3 秒再点。
- 对活平民的普通交互优先护送，手中缰绳、命名牌和刷怪蛋不会被消耗。两种平民均适用，任务标签不变。原本因 `NoAI:1b` 静止的平民在跟随期间暂时启用 AI，解除后恢复原状态。
- 约 3.4 格以外开始靠近，到约 2 格处等待。跟随使用地面寻路，不传送，玩家乘车后仍会追向玩家的位置。遇到危险时优先求救、逃离或进屋，避险结束后继续跟随。封闭地形或未加载区域可能使队伍掉队。
- 玩家死亡、离线、切换维度、进入旁观模式或服务器重启后解除。平民所在区块在同一玩家在线期间卸载再加载，可以恢复绑定。平民死亡后不再提供有效跟随者。

服务端脚本可直接读取 `String(civilian.getFollowingPlayerId())`。有效时返回带连字符的玩家 UUID，避险中保持不变。未绑定或绑定失效时返回空字符串。比较时请使用玩家实体本身的 UUID。

```js
const escort = String(civilian.getFollowingPlayerId())
const followsPlayer = escort !== '' && escort === String(player.getUUID())
```

这里只提供护送和查询功能。任务层自行判断装甲车范围、移除和计数。无需让脚本再次切换跟随状态或解析内部存档字段。

## 敌军目标选择

使用普通战斗感知的恐怖分子会主动识别可攻击的男性、女性平民。平民是后备目标。已有的合法战斗目标仍按原规则排序，可攻击玩家出现后优先于平民，原目标的距离优势不会锁住平民。玩家离开有效范围、死亡、退出或切到创造或旁观时可重新选择平民。队伍、被动命令、视线、载具武器限制、袭村期间的村民和铁傀儡判定沿用原规则。飞行、驾驶和专用发射器保留各自的目标限制。

可在独立测试世界里用两名玩家分别指定不同平民，再交叉右键验证归属，带队远离并回头验证停留。用带 `NoAI:1b` 的敌人测试避险。测试仇恨时敌人必须启用 AI，可用 `dr_hold` 让其原地观察。将一名平民放在近处，玩家在更远的无遮挡位置切换生存、创造与旁观，检查目标变化。测试生存模式前请使用专用测试世界。

## 在新测试世界中复现

选择普通难度、创造模式，站在有开阔地面的地方。每个独立场景可以新生成一组平民，防止上一个场景的个人冷却影响试听。

1. **逃跑和求助**。在自己身边生成平民，再执行下方第一条命令。测试敌人不会行动。平民看到它后会远离、转向附近玩家求助。敌人背向的逃跑方向上若有约 4 至 10 格外、有地板和屋顶、入口为木门的房屋，可观察进屋和关门。把入口封死可对照另选退路的行为。第二条命令可清理该测试敌人。
2. **受伤**。第三条命令会对 8 格内最近的女性平民造成 1 点伤害。高频重复命中不会让同一角色连续叠音。
3. **未命中**。清空其他实体，让一名平民站在开阔地带。用弓箭或 SBW 枪弹从其胸口旁约 1 格处横向穿过。也可以对一名刚生成的男性平民使用第四条命令，注意保持其左右各 8 格畅通。平民会受惊，擦身判定本身不造成伤害。
4. **目击与人群**。在同一片空地摆放多人，用第五条命令生成一个带专用标签的测试目标。让其他平民在距目标 2 至 5 格内，然后使用第六条命令触发高伤害碎裂。也可以使用 SBW 爆头。不同平民会错峰叫喊，实体背后的实心墙可遮断视线。普通完整倒地不触发碎裂目击。
5. **单独试听**。最后两条命令分别播放一条男声求助、一条女声惊叫。可替换为 `male_1`、`male_2`、`female_1`、`female_2` 与 `help`、`hurt`、`scream`、`startle` 的任一组合。

```mcfunction
/summon dragonrise_reforge:terrorist ~ ~ ~7 {NoAI:1b,Tags:["dr_civ_demo_enemy"]}
/kill @e[type=dragonrise_reforge:terrorist,tag=dr_civ_demo_enemy,distance=..24]
/damage @e[type=dragonrise_reforge:civilian_female,distance=..8,sort=nearest,limit=1] 1 minecraft:generic
/execute at @e[type=dragonrise_reforge:civilian_male,distance=..8,sort=nearest,limit=1] run summon minecraft:arrow ~-8 ~0.9 ~1.2 {Motion:[16.0d,0.0d,0.0d],NoGravity:1b}
/summon dragonrise_reforge:civilian_male ~ ~ ~3 {NoAI:1b,Tags:["dr_civ_demo_target"]}
/damage @e[type=dragonrise_reforge:civilian_male,tag=dr_civ_demo_target,distance=..12,sort=nearest,limit=1] 100 minecraft:generic
/playsound dragonrise_reforge:civilian.male_1.help neutral @s
/playsound dragonrise_reforge:civilian.female_2.scream neutral @s
```

## 判定与边界

- 视线内的敌对恐怖分子在 24 格内触发警戒，排除同队及 `dr_passive`。平民记住危险约 8 秒，向 16 格内存活、非旁观且未刚刚伤害自己的玩家求助。不会发送聊天消息。
- 先在已加载区域内采样半径 12 格的有顶隐蔽点，检验可达路径和危险方块。没有适合房屋时，优先考虑远离危险的玩家附近，再尝试向外或侧向逃离。受地形、门、区块加载和寻路预算影响，无法保证每次都找到房屋。
- 目击使用同一套 NPC 死亡判定，覆盖恐怖分子、维和兵和其他平民的单肢、暴击、爆头及全身碎裂。一次死亡只通知一次，封闭座舱死亡与完整倒地不通知。6 格内看见时必尝试发声，至 10 格概率为 72%，至 16 格为 36%。
- 弹丸按服务端 `Projectile` 每刻的真实飞行线段判定，支持 SBW 枪弹和原版箭。最近点到身体中心 1.5 格以内必尝试发声，至 2.5 格为 55%。排除命中本人、射手、隔墙、鱼钩、慢于每刻 0.5 格和长于每刻 1024 格的位移。纯射线武器没有实体飞行轨迹，不会触发擦身。
- 每人同类声音的冷却分别为求助 12 至 18 秒、痛呼 1.6 至 2.5 秒、目击 6 至 10 秒、擦身 4 至 7 秒。另留出 1.2 或 2 秒让本人的前一句播完。多人的声音使用不同实体位置，随机延迟最多 0.6 秒，受伤最多 0.1 秒。按附近人数降低音量，12 格局部范围常规同时最多 6 人，直接受伤保留至 8 人的余量。声音受限时仍可逃跑。

## 验证入口

`src/gameTest/java/com/redabysslucia/dragonrise_reforge/entities/Civilian*GameTests.java` 覆盖刷怪蛋、身份存取、房屋、求助、四种声音、群体重叠、弹道遮挡和两种臂宽的碎片 UV。使用 JDK 17，从工程根目录运行下面的 PowerShell 命令可启动项目完整 GameTest 集合，包含其他模块的用例。隔离目录由命令新建。

```powershell
$testDir = Join-Path 'F:/' ('DragonRise-Civilian-' + [guid]::NewGuid())
New-Item -ItemType Directory -Path $testDir | Out-Null
Set-Content -LiteralPath (Join-Path $testDir 'server.properties') -Encoding ascii -Value @('level-type=minecraft\:flat','spawn-protection=0','level-seed=29246309')
.\gradlew.bat --offline -PdrKubeJS=false "-PdrGameTestDir=$testDir" runGameTestServer
```
