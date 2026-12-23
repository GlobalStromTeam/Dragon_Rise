# 区域防守（Java 版 1.20.1）

将本目录完整复制到目标世界的 datapacks 目录，保留 dr_defense 目录名。执行 `/reload`，通过 `/datapack list enabled` 确认启用。无需模组或脚本辅助。

## 管理员指令

- `/function dr_defense:place` 给执行指令的玩家一枚「区域防守 · 待机点」史莱姆生成蛋，领取时不布点。手持专用蛋右键普通地面上表面，放置隐身发光、无 AI、不可推动的最小史莱姆。不要对准刷怪笼。建议用创造模式布点，生存或冒险模式的布点者也会触发。普通史莱姆生成蛋不参与防守。
- `/function dr_defense:reset` 将 16 格内最近的活动或已完成防守点直接恢复为待机史莱姆，不发蛋。若最近的是待机点，保持原状。有人在圈内时下一刻会重新启动。
- `/function dr_defense:remove` 移除 16 格内最近的一个任务点。多点靠近时可用 `/execute positioned X Y Z run function dr_defense:remove` 指定查找中心。
- `/scoreboard players get @e[type=minecraft:armor_stand,tag=dr_defense_trigger,sort=nearest,limit=1] dr_def` 查询最近任务盔甲架的累计防守刻数。

## 规则

- 待机史莱姆带有 `dr_defense_site` 和 `dr_defense_idle`。生存或冒险玩家进入 12 格球形范围后，原地生成带 `dr_defense_site` 和 `dr_defense_trigger` 的盔甲架，移除最小史莱姆。普通史莱姆和盔甲架不参与。请勿在和平难度布点，原版会清除敌对生物。
- 进度保存在各自盔甲架的计分项上。每刻每点最多加 1。无人暂停，回来继续。完成后标记 `dr_defense_done`，通知圈内玩家并关闭进度条。保留盔甲架供重置。无额外怪物、奖励或活动标签依赖。
- 创造、旁观和死亡玩家不参与。管理员身份、参赛标签和布点者身份均不影响判断。
- 1.20.1 的原版 BossBar 需要预先命名。本包同时显示最多 8 个有玩家防守的点，编号按当刻处理顺序分配。超出时额外的点仍计时，改用动作栏显示。结束、离开或移除后释放显示位置。
- 修改 `data/dr_defense/functions/load.mcfunction` 的 `#goal` 可设置目标刻数，默认 1200 刻，正常速度约 60 秒。半径由 `internal/near.mcfunction`、`internal/bar*.mcfunction`、`internal/finish.mcfunction` 和 `internal/show.mcfunction` 的 `distance=..12` 共同控制。修改后重新加载。默认检测主世界、下界和末地。
