# 高地沙尘 · Highland Dust

适用于 Minecraft Forge 1.20.1 开发客户端。实测组合为 Embeddium 0.3.31 和 [Oculus 1.8.0](https://modrinth.com/mod/oculus/version/iQ1SwGc3)。通过深度缓冲估算水平距离，沿视线采样三个高度。地势越低，沙尘越浓。水下保留原画面，夜间沙尘转暗。

## 安装与还原

1. 本机开发环境执行 `./shaderpacks/Install-Oculus.ps1`。脚本校验本机 Gradle 缓存的官方原包与已测试映射包，将开发版放入 `run/mods`。需要这两项缓存。普通 Forge 客户端请使用官方原包，避免同时安装两个版本。
2. 执行 `./shaderpacks/Install-HighlandDust.ps1` 打包到 `run/shaderpacks`。已有同名文件时请先备份移走。已有 Oculus 设置会保留，在视频设置的光影列表选择 HighlandDust-1.0.zip。
3. 首次装加载器需重启客户端。暂时关闭效果可在光影列表禁用。卸载时移走上述 ZIP 和本次新增的 oculus-1.8.0-dev.jar。保留原有其他模组和选项。

## 调整

在 `HighlandDust/shaders/final.fsh` 中，16 格内保留原色，16 至 54 格平滑起雾。Y=74 以下最浓，Y=188 以上最淡。以白天露天、水平观察 56 格为例，低地雾混合约 72%，高处约 15%。实际能看多远还取决于目标反差、天气与游戏区块视距。

密度由 `mix(0.004,0.032,basin)` 控制，前一个值用于高地，后一个值用于谷底。修改后重新打包并在光影菜单重载。这个包仅做大气和色彩处理，不引入动态阴影或光线追踪。
