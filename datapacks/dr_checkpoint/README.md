# 红、蓝、绿队检查点

Minecraft Forge 1.20.1。实例全局 KubeJS 文件为 `kubejs/data/dr_checkpoint`、`kubejs/server_scripts/dr_checkpoint.js` 和管理员指南针菜单。执行 `/reload` 刷新。使用电台既有原版队伍 `dr_radio_red`、`dr_radio_blue`、`dr_radio_green`。

## 管理员

权限 2+ 的管理员右键原版指南针，第四排领取检查点蛋。也可直接运行以下函数。

| 领取 | 作用 | 只移除最近的同类点 |
| --- | --- | --- |
| `/function dr_checkpoint:red` | 红队 | `/function dr_checkpoint:remove_red` |
| `/function dr_checkpoint:blue` | 蓝队 | `/function dr_checkpoint:remove_blue` |
| `/function dr_checkpoint:green` | 绿队 | `/function dr_checkpoint:remove_green` |
| `/function dr_checkpoint:all` | 三队共享 | `/function dr_checkpoint:remove_all` |

右键地面上表面布置染色盔甲架，每类可放多个。四种点位放置后持续发光；已放置的旧点在重载或加载区块时自动更新。请在附近为每位队员留一格安全地面和两格净空，避免把两个点重叠放置。

- `/function dr_checkpoint:status` 查询三队当前激活点。
- `/function dr_checkpoint:list` 列出已登记的点和维度。
- `/function dr_checkpoint:remove` 移除 16 格内最近的检查点。分类型移除也只影响 16 格内最近的一座。要指定位置可用 `/execute positioned X Y Z run function dr_checkpoint:remove_red`。
- 移除激活点会清除仍指向该点的记录，其他队伍和其他点不变。旧点可离开范围后重新进入。

## 激活

存活的队员进入同维度本队检查点 32 格球形范围（含边界）时更新本队复活点。进入全队检查点范围会同步更新三队。旁观和未入队玩家不激活。激活不消耗点位，不拉走存活玩家。

先进入 A，后进入 B，即使仍在 A 范围内也会切到 B。同一刻进入多个可用点时选最近的，同距离按固定顺序选一个。原地停留、重载或回到复活点不会反复抢占，离开范围后再进入可重新激活。

## 单人测试

唯一在线的真人玩家为已入队、权限 2+ 的创造管理员时，可以在激活后用 `/kill` 测试，保持创造模式且不扣解放度。多人在线时创造玩家不参与团灭。生存或冒险玩家按正常团灭规则结算，无需 `dr_event` 标签。

## 团灭

以在线同队生存、冒险玩家和已有死亡旁观记录的队员为准。普通旁观、创造、假玩家和带 `dr_event_admin` 的管理员不参与。仅当发生真实死亡且本队已经没有存活参战者时判定。离线或空队不会触发。未团灭时沿用各自重生及活动旁观规则。

- 解放度开启且未胜利时，每队每次团灭扣全服 10 点，不足扣至 0。无激活点也扣。两队同时团灭各扣一次。不会扣个人贡献点。
- 有有效检查点时，队员按原版死亡重生流程在该点附近分别找安全落脚处，已进入活动旁观的队员恢复原模式和自己的视角。不会改写个人床位。运输队脚本可查询 `global.drCheckpointPending(player)` 协调配车。
- 无点位、极限模式或无法安全落地时不强制传送。
