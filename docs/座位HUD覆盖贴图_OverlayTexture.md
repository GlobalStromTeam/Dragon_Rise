# 座位 HUD 覆盖贴图

座位 HUD 贴图直接写在载具数据包（`data/<ns>/sbw/vehicles/<载具>.json`）的每个座位对象里，字段名 `OverlayTexture`。修改服务端数据后执行 `/reload`，在线客户端即可收到更新。图片文件放进客户端资源包。

## 1. 为座位配置贴图

多座位载具的 `Seats` 是数组，在对应座位对象中加入 `OverlayTexture`；单人载具的 `Seats` 是对象，直接写在对象内即可。例如，以下片段给第一个座位指定贴图，同时关闭第二个座位的叠层：

```json
{
  "Seats": [
    {
      "HidePassenger": true,
      "CameraPos": { ... },
      "OverlayTexture": "dragonrise_reforge:textures/overlay/vehicle/hud/normalcroos1.png"
    },
    {
      "OverlayTexture": ""
    }
  ]
}
```

单人载具的写法：

```json
{
  "Seats": {
    "OverlayTexture": "dragonrise_reforge:textures/overlay/vehicle/hud/normalcroos1.png"
  }
}
```

| 写法 | 效果 |
| --- | --- |
| `"dragonrise_reforge:textures/overlay/vehicle/hud/normalcroos1.png"` | 使用完整资源路径 |
| `"normalcroos1"` 或 `"normalcroos1.png"` | 自动补全为上面的路径 |
| `""`、`"none"`、`"off"`、`"false"`、`"null"` 或 `"-"` | 显式关闭该座位的叠层 |
| 不写 `OverlayTexture` | 不显示叠层 |

[SeatOverlayTextureLoader](../src/main/java/com/redabysslucia/dragonrise_reforge/client/overlay/SeatOverlayTextureLoader.java) 按座位逐个读取 `OverlayTexture`。**只有写了贴图的座位才显示叠层；不填就不显示**，没有按武器位自动分配的默认规则。飞行载具（`EngineType` 为 `Aircraft` / `Helicopter` / `AirShip` / `Drone`，或 `Type` / `HudType` 标记为飞行器）默认不生成覆盖贴图，但允许手动配置：只要在对应座位写了 `OverlayTexture`，加载器同样会显示。不再使用 `EngineInfo.SeatOverlays`；旧文件里如果还留有它，批量脚本会把它搬回对应座位并删除旧字段。

贴图目录为 [assets/dragonrise_reforge/textures/overlay/vehicle/hud](../src/main/resources/assets/dragonrise_reforge/textures/overlay/vehicle/hud)，建议使用 21∶9 的图片，例如 2100 × 900。客户端模型和动画放在 [同名的客户端载具资源](../src/main/resources/assets/dragonrise_reforge/sbw/vehicles) 中。换挡参数使用 `EngineInfo.EngineAudio`，修改时保留其余引擎字段。

## 2. 同步和显示

服务端在资源重载时解析车辆数据，在玩家进服或执行 `/reload` 时用 `SeatOverlaySyncMessage` 同步座位贴图表。客户端的 `VehicleBackgroundOverlay` 按载具 ID 和当前座位号查表。游戏不会按武器位自动分配贴图。

## 3. 存量核对

当前检查了 215 个文件、795 个座位。127 辆非飞行载具的 176 个座位配置了 `OverlayTexture`，其中 2 个为空串（显式关闭）；62 辆飞行载具当前均未配置覆盖贴图（默认不生成，可按需手动添加）。以下座位号均从 0 开始。

| 载具 | 贴图分配 |
| --- | --- |
| `ztz99a` | 0 号位用 `testcroos3.png`，1 号位用 `testcroos2.png` |
| `t80` | 0 号位用 `testcroos1.png`，1 号位用 `testcroos2.png` |
| `m113` | 0 号位用 `testcroos2.png`，1 号位无叠层 |
| `m4a2_105` | 0 号位用 `testcroos2.png`，1 号位用 `shermancroos.png` |
| `pak40` | 1 号位用 `zf3x8.png`，0 号位无叠层 |
| `fav_a`、`sx1` | 2 号位显式关闭 |

## 4. 批量维护

先用以下命令只读检查。核对脚本会检查每个座位的 `OverlayTexture`、确认没有残留的 `EngineInfo.SeatOverlays`、统计飞行载具的显式配置，并核对指定车型的显示结果。

```bash
node tools/seat_overlay/verify_resolution.mjs
node tools/seat_overlay/seat_overlay_apply.mjs --dry-run
node tools/seat_overlay/seat_overlay_apply.mjs --dry-run --defaults
node tools/seat_overlay/seat_overlay_apply.mjs --dry-run --defaults --include-flight
```

去掉 `--dry-run` 后，脚本会写入缺失的座位 `OverlayTexture` 并生成 `tools/seat_overlay/seat_overlay_report.md`；碰到旧版 `EngineInfo.SeatOverlays` 会先搬回对应座位并删掉旧字段。默认只补上表列出的车型。加入 `--defaults` 会额外为其他非飞行载具的前两个武器位依次补入 `normalcroos1.png` 和 `testcroos2.png`。飞行载具默认跳过，不会被 `--defaults` 自动写入；手动配置的座位会保留。确实需要为飞行载具批量生成默认贴图时，可显式加上 `--include-flight`（例如 `--defaults --include-flight`）。已配置的座位与显式关闭的座位都会保留。

