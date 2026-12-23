# 区域解放度

全队共用一条蓝色 BossBar。无需部署 S-75 或防守点即可开启。适用于本工程 Forge 1.20.1。将 dr_liberation 放进世界 datapacks，配套实例脚本为 kubejs/server_scripts/dr_s75.js，独立交付。旧档升级时同时更新 dr_s75，删除旧包中废弃的启动和计分函数，执行 /reload 或重新进入世界。

## 管理员操作

- `/function dr_liberation:help` 仅向执行者列出常用指令。
- `/function dr_liberation:start` 开启或继续，显示进度条。重复执行保留分数。
- `/function dr_liberation:status` 全服显示当前状态、分数和总分。
- `/function dr_liberation:reset` 停止全局计分、隐藏进度条、清零当前分。保留总分、S-75 布点和其他任务状态。
- `/function dr_s75:reset` 仅清理 S-75 分目标，不改变全局进度。整局重新布点时可依次执行两个重置。

## 手动设置为 25/100

```mcfunction
/scoreboard players set #goal dr_liberation 100
/scoreboard players set #score dr_liberation 25
```

若计划把总分降到当前分以下，先将当前分设为 0，避免提前触发胜利。下一游戏刻自动刷新，自动计分从手动值继续。当前分限制在 0 到总分之间，无效总分恢复为 100。满分全服胜利一次并停分。将当前分调到未满或提高上限后可再次计分、获胜。旧档首次加载自动继承原分数、上限、开启和胜利状态，移除旧蓝条，兼容原 #score 和 #goal 调分写法。

## 计分

开启后，玩家每击杀一名恐怖分子 NPC、击毁一座任务 S-75 或一辆带敌方标签的 T-55A，各加 1。按伤害归属识别玩家、投射物主人或载具驾驶员。防守波坦克沿用 dr_def_owned。手动标记附近的敌方坦克：

```mcfunction
/tag @e[type=dragonrise_reforge:t55a,sort=nearest,distance=..8,limit=1] add dr_s75_enemy
```

管理清理、卸载、无玩家归属的伤害和普通载具不计分。可用 `/scoreboard players get #active dr_liberation` 私下查看开启状态，1 为开启。查询当前分和总分分别用 #score 和 #goal。
