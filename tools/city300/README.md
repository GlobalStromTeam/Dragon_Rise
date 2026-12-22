# 三城生成器维护

运行目录为项目根目录。Dragon Rise 在主模组入口注册 CityModule，沿用 drcity 命名空间，读取 data/drcity/layouts 下的 12 份城市布局和 data/drcity/camps 下的 3 份营地布局。普通编译和进游戏均不需要 Python。独立 Forge 项目复用主工程中的代码与资源。使用内置版时请移出 Three Cities 独立模组，并停用旧版同名数据包。

## Dragon Rise 主工程

使用本项目的 Java 17 和 SBW 开发依赖。下面的测试在单独目录中启动完整模组，检查没有加载独立版，随后验证三组城市和营地的自然生成、群系、距离及指令。每次测试请使用新目录。

```powershell
.\gradlew.bat --offline -PdrCityGameTest "-PdrGameTestDir=build/city300/dragon-check" runGameTestServer
.\gradlew.bat --offline forgeJar
```

正式文件在 build/libs 中，文件名以 -forge.jar 结尾。常规实体测试继续使用原有的 -PdrGameTestDir 参数。两套夹具均不进入正式包。

在主世界用 `/drcity find` 定位城市，使用 `/drcity camp` 定位营地。两条指令均可追加 `elms`、`oasis` 或 `market`，分别对应欧洲平原、中东沙漠和非洲热带草原。旧存档中已经生成的区块不会补建。

## 代码与数据

- blocks.py 根据三种城市的用地表生成每种风格的四个布局。外围工业与住宅按完整地块退让。Columns 按 Z、X、高度递增排列，0 为未指定地面或建筑内的空气。Fade 是到实际建成区的近似平面距离，最大 16。
- CityStructure 对候选城址进行地形与水面采样。保存 20 个街区高程、所选布局名和四个进城方向的干地长度。提高版本时请保留老布局名，避免未生成完的区块重新抽签。
- CityPiece 在地物生成后按区块写入。只在建筑之间插值街区高度，坡地根据实际占地边线、世界坐标和原生地形渐变。Approaches 按西、东、北、南排列，20 表示按蓝图铺设至末端。
- CampPlanner 复用城市的群系和地形检查，从城外向外寻找半径 1000 格内的干燥地块。CampPiece 负责按区块放置主体与 16 格宽的地形过渡带。营地布局由 tools/peace_atlas/generate.py 从审阅稿导出。
- 检查用的 GameTest 在 forge/src/check 内。主工程使用上面的两个参数，独立项目使用 -PverifyCity，附加 -PverifyCamps 可在独立项目中复测三组营地。

## 验证与导出

使用 JDK 17 和项目现有 Gradle Wrapper。在 PowerShell 中可按下列顺序复核。每次运行自然生成测试请使用新的 testWorld 名称，以免沿用上次的区块。

```powershell
.\gradlew.bat -p tools/city300/forge -PverifyCity -PtestWorld=world7 runGameTestServer *> build/city300/run7.log
.\gradlew.bat -p tools/city300/forge jar reobfJar
.\gradlew.bat compileJava processResources
```

新机器首次运行请先创建 build/city300 目录。可选参数 -Pelms=X,Z、-Poasis=X,Z 和 -Pmarket=X,Z 仅改变三次测试的搜索起点。服务器仍然使用原版定位方法和正常区块生成，不会在给定位置强制粘贴城市。

导出工具沿用项目的 city30、town_atlas 与 cold_war_07 脚本，需将这些工具目录及 tools/city300 放入 PYTHONPATH。依赖 numpy、Pillow、nbtlib、litemapy、reportlab、pypdf 和 pypdfium2。重新设计建筑时先准备 Minecraft 1.20.1 方块状态报告 build/cw_atlas/generated/reports/blocks.json，运行 blocks.py 与 artwork.py，再执行上面的游戏测试和构建。只改 Java 逻辑时可复用现有布局和轴测图。

```powershell
python tools/city300/audit.py 7
python tools/city300/maps.py 7
python tools/city300/book.py
python tools/city300/bundle.py
```

audit.py 从保存的区块中读取结构起点与方块。footprintEdgePairs 检查实际用地和紧邻原生地形的高差，boundaryPairs 记录 300 × 256 外框处的自然起伏，外框可能经过未经处理的洞穴或河岸。bundle.py 会核对独立成品、主工程资源和地图的生成时序，确认没有将测试类打包。
