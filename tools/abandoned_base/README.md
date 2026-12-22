# 07 号废弃军事基地

Forge 1.20.1 的主世界结构，随 Dragon Rise 加载。使用新版主模组时请移出旧的 Three Cities 独立模组。已生成区块不会补建。测试和生成都不需要往现有存档里粘贴建筑。

- `/drcity base` 查找附近的任意一座基地。追加 `plains` 或 `desert` 可以限定类型。返回坐标指向中央集结场。
- 原版结构 ID 为 `drcity:base_plains` 和 `drcity:base_desert`。也可使用 `/locate structure #drcity:bases`。平原版使用平原和向日葵平原，沙漠版使用沙漠。
- 首次进入可获得“无人应答”。门岗木桶中有交接便条。在营房宿舍、通信站上层平台、仓库夹层的带灯木桶中寻找三份文件。任意顺序拾取，完成“最后一班车”获得 150 经验值。记录可跨基地收集。其余木桶提供补给和零件，不会刷新。
- 保持废弃状态，不固定生成驻军。基地内保留原有生物生成规则。

## 布局

参考美国国家公园管理局的[戴维斯堡遗址平面图](https://www.nps.gov/foda/upload/Unigrid-front-and-back.pdf#page=2)，借用中央集结场、两侧生活区和独立后勤区的相对关系。现代设施改编自项目的 07 号基地建筑库。

每座基地保存为一个道路与围墙框架和七个独立地块。营区宽 184 格，四周各有 16 格地形过渡。主门可朝四个方向，生活区与后勤区可互换左右。按从主门向内看的顺序，一种布置如下。

| 位置 | 生活及指挥侧 | 中轴 | 后勤侧 |
| --- | --- | --- | --- |
| 后排 | 指挥掩体或营房 | 平原雷达站或沙漠碟形通信站 | 油库，或平原锅炉房、沙漠水塔 |
| 中排 | 营房或指挥掩体 | 集结场与停机坪 | 维修站或机库 |
| 前排 | 靶场或野战医院 | 门岗、停车区与废车 | 军需仓库 |

每个地块 48 × 48 格，道路间隔 9 格。地块坐标和旋转保存在结构起点中。已保存的布局依赖原模块文件名。调整模板时保留旧资源，避免影响已探索一半的基地。

## 重建与检查

运行目录为项目根目录。游戏直接读取 22 个压缩 NBT，无 Python 依赖。美术迭代时需要 Python、NumPy、nbtlib、Pillow 和原版 1.20.1 的方块报告，生成报告的方法见 [07 号基地说明](../cold_war_07/README.md)。

```powershell
python tools/abandoned_base/generate.py
```

生成器按原版状态表检查方块，从门岗走到每一种地块入口，再检查楼梯、建筑内目标点和物资桶。生成器和世界生成器的地块尺寸、朝向及槽位必须一起调整。

用全新的隔离目录运行下列命令。已有的城市、维和营地夹具也会运行。测试服务器使用种子 0 和普通主世界，先用生成条件搜索，再用原版定位与实际区块核对。检查结构保存和重新载入、每座基地的八处物资和三个任务条件。复核脚本从存档读取地块列表，按实际方向比对非空气方块，单列原生枝叶覆盖，并从门岗寻路到八个木桶。俯视图取自实际存档，轴测图按实测布局复原并将主门转向画面前方。

```powershell
New-Item -ItemType Directory -Force build/abandoned_base
.\gradlew.bat --offline -PdrCityGameTest "-PdrGameTestDir=build/abandoned_base/check" runGameTestServer *> build/abandoned_base/check.log
python tools/abandoned_base/review.py build/abandoned_base/check --render
.\gradlew.bat --offline --no-build-cache --rerun-tasks forgeJar
```

检查日志中两行 `BASE_VERIFIED` 以及 GameTest 成功报告。仅有 Gradle 的成功提示无法确认测试服务器已进入世界。Forge 正式包使用 `-forge.jar` 后缀，包内应包含 `dragonrise_reforge.refmap.json`。重新编译可避免直接恢复编译缓存时缺少该映射文件。
