# 双客户端联机测试

在项目根目录用 JDK 17 运行。主端照常启动，第二端在另一个终端启动。

| 客户端 | PowerShell 命令 | 开发身份 | 游戏目录 |
| --- | --- | --- | --- |
| 主端 | `.\gradlew.bat runClient --offline` | Dev | `run` |
| 第二端 | `.\gradlew.bat runClient2 --offline` | Dev2 | `runs/client2` |

Windows 也可双击 `_runclient2.bat`。IntelliJ IDEA 刷新 Gradle 后可直接运行 `runClient2`。若缺少应用配置，执行 `.\gradlew.bat genIntellijRuns --offline` 重新生成。

在主端进入测试世界并选择「对局域网开放」。第二端从「多人游戏」直接连接 `127.0.0.1` 加英文冒号和主端提示的端口，例如 `127.0.0.1:51234`。Dev2 使用由名称生成的固定离线 UUID，适用于开发环境。需要正版会话验证的服务器可能拒绝开发身份。

## 同步范围

- 每次启动第二端前，从主端镜像 `mods` 的 JAR 和 KubeJS 的 `startup_scripts`、`client_scripts`、`server_scripts`、`assets`、`data`。这些目录由 Gradle 管理，改动应写在主端。第二端单独添加的文件可能被清理。
- 资源包和光影 ZIP 随启动更新。龙之崛起、SBW、KubeJS 及光影的指定配置只在缺失时初始化。第二端的存档、日志、账号缓存、按键、地图及服务器列表独立。
- 两端读取同一套项目资源和 Forge 依赖，分别使用 `build/clientClasses` 和 `build/client2Classes`。第二端的启动准备任务为 `prepareRunClient2Compile`，只同步运行文件可用 `prepareClient2Files`。
- 启动异常时查看 `runs/client2/logs/latest.log`。同一个游戏目录只启动一个客户端。
