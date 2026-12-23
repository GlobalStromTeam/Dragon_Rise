# 世界坐标指示标（Forge 1.20.1）

客户端和服务端均需安装含此接口的龙之崛起。Java 调用无需 KubeJS，也无需 Xaero。请在服务端主线程、玩家已进入世界后调用。

## Java

```java
import com.redabysslucia.dragonrise_reforge.api.marker.WorldMarkers;
import net.minecraft.server.level.ServerPlayer;

class Mission {
    static void start(ServerPlayer player) {
        WorldMarkers.set(player, "demo:goal", 100.5, 65, -20.5, "cyan", "龙之崛起测试标志");
        WorldMarkers.set(player, "demo:exit", 110.5, 65, -20.5, "white");
    }

    static void update(ServerPlayer player) {
        WorldMarkers.set(player, "demo:goal", 101.5, 66, -20.5, "red");
        WorldMarkers.remove(player, "demo:exit");
    }
}
```

- `set` 在该玩家当前维度创建或完整替换同 ID 标记。省略标签会清除旧标签。颜色支持 `cyan`（青蓝）、`white`、`red`。坐标为有限 double，方块中心可加 0.5。
- ID 区分大小写，不能为空或全为空白。ID 和标签各限 128 个 UTF-16 代码单元。建议按模组或脚本加前缀。
- `remove(player, id)` 可重复调用。`WorldMarkers.clear(player)` 会清除此玩家通过本 API 收到的所有标记。[任务标记望远镜](task-scope.md) 的点位单独管理。多人共享目标需分别调用，各玩家互不影响。
- 客户端卸载世界或退出时清空，切维度后不自动恢复。服务端不存档。需要跨重连、跨维度或脚本重载保留的任务，请自行保存进度并按需重发。脚本重载本身不清除客户端标记。
- 屏幕正向方框随世界坐标投影，固定 GUI 尺寸，受 HUD 显示设置影响。关闭深度测试与深度写入，地形不会遮挡。视野外、相机背后及紧贴相机的点不绘制。

## KubeJS 6 服务端示例

将下面的逻辑放在同一个 `kubejs/server_scripts` 文件中。在自定义任务蛋或标点蛋成功放置的回调中，对每名参与者调用 `showGoal(player, x + 0.5, y + 1, z + 0.5)`，其中 x、y、z 是放置方块的坐标。此示例只追踪每人一个临时目标，不注册物品。

```js
const DRMarkers = Java.loadClass('com.redabysslucia.dragonrise_reforge.api.marker.WorldMarkers')
const drGoals = {}
const drGoalId = 'demo:goal'

function showGoal(player, x, y, z) {
  DRMarkers.set(player, drGoalId, x, y, z, 'cyan', '龙之崛起测试标志')
  drGoals[String(player.uuid)] = { x: x, y: y, z: z, dim: String(player.level.dimension) }
}

PlayerEvents.tick(event => {
  const p = event.player
  const key = String(p.uuid)
  const goal = drGoals[key]
  if (!goal) return
  if (String(p.level.dimension) !== goal.dim) {
    delete drGoals[key]
    return
  }
  const dx = p.x - goal.x
  const dy = p.y - goal.y
  const dz = p.z - goal.z
  if (dx * dx + dy * dy + dz * dz <= 25) {
    DRMarkers.remove(p, drGoalId)
    delete drGoals[key]
  }
})

PlayerEvents.loggedOut(event => { delete drGoals[String(event.player.uuid)] })
```

距离按玩家脚下位置计算，进入半径 5 格的球形范围后仅本人看不到该目标。检查距离时无需每刻重新发送标记。
