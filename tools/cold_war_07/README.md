# 07 号基地 · 重新生成

从项目根目录运行。建筑和图纸均由同一组方块坐标生成，模型不依赖外部图片。游戏文件只写入 `art/cold_war_07`，不修改存档。

- `structures.py` 提供方块操作和四个基础建筑。`expansion.py` 定义阵营外观、两座军营、苏联系列与草坡机库。
- `airfield.py` 定义两座航站楼、两处油库、机场消防站、锅炉房、雷达通信站和装甲车辆维修站。苏联建筑以红砖和浅色窗楣为主。
- `desert.py` 定义 D01–D09 沙漠设施。主体使用浅灰混凝土、磨制安山岩和平滑石，靠外挑板、混凝土肋和支座形成轮廓。渲染器上的模板孔为图示细节。
- `export.py` 使用 NumPy、nbtlib 2.0.4 和 litemapy 0.11.0b0。先在 `build/cw_atlas` 内用 Java 17 运行 1.20.1 原版服务端的 `net.minecraft.data.Main --reports`，以生成 `generated/reports/blocks.json`，随后执行 `python tools/cold_war_07/export.py`。
- `axon.py` 使用 Pillow 绘制轴测图。完整重绘执行 `python tools/cold_war_07/axon.py`，单座重绘可在命令末尾加建筑编号。
- `plates.py` 使用 Pillow、ReportLab 和 Windows 系统字体。轴测图完成后执行 `python tools/cold_war_07/plates.py` 生成印刷图与带书签的 A3 图册。
- 最后执行 `python tools/cold_war_07/package.py`。它检查结构连通性、D01 和 X01 门洞净空、内外层压缩包，再输出分系列收藏包、沙漠数据包和总合集。

导出程序测试站位可达性，检查方块状态，并用独立读取器比对投影和原版结构。本版在 Java 1.20.1 原版 GameTest 临时世界中放置 28 座建筑，10 个游戏刻后对照 1,255,166 个格位，方块类型和状态均吻合，995 个方块实体均在位。
