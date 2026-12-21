# DR 现代地面载具：本体调整与离线验收

适用 `1.20.1/lab`，SBW `0.8.10-snapshot-mc1.20.1-6eead5cfd8`。按[工作流 v0.4](vehicle-production-workflow.md)执行，数据源是项目实际 JAR，不含服务器数据包、FC 或附属的替换配置。**已通过构建与离线检查，未进游戏。**

## 范围和验收边界

- 94 个条目：50 履带、34 常规轮式、1 个特殊底盘 Strv 103、9 个固定武器。车辆箱按 85 个可驾驶实体核对，固定武器不套载具装配配方。含现代民用与轻型车，保留项目内已有的特殊型号。未纳入旧时代车辆、未注册的 Bkan 1C、测试条目以及架空/特殊装备 cav、cyborg_tank、darkbear、hyr0、silverhand_mk_iv、shield、npds114/514/810、pzbjy。没有改航空器和船。
- 94 个主模型通过 VehicleSkeleton 解析和 SimpleBedrockModel 离线烘焙，核对活动炮塔轴、轮、OBB、显式驻退骨。TrackedVehicleCompiler 通过 50/50，轮站 GroundVehicleLayouts.resolve 通过 34/34，传动解析 85/85。Strv 103 保持 WheelChair，不按普通履带计。边三轮 motuo 只有三个实际轮盒，右前保留虚拟支撑以满足每侧两个支撑的物理要求。
- 按有效配置核对 517 个座位、118 个炮塔、1,361 个 OBB 条目、257 个武器弹种组合。200 个组合按官方对应项校验伤害，196 个核对初速换算。所有现代可驾驶武装车辆都有弹药架。45 个新增弹架是依据游戏模型与本包样车作的局部估算，不是实车内构测绘；仅配合相应附属才有附加效果。已有装甲分区倍率保留。
- 19 个模型的非零 root/base 枢轴归零。轮式车按父骨变换后的可见位置分左右，单侧从前到后编号，仅最前轴保留 Turn。VN20 单侧单块履带盒；黄鼠狼、92B 补大斜面。共用观察口不再意味着脚点也重合。ZSL-92B 在 72 个水平角 × 14 个俯仰角抽检：机炮与同轴枪口误差均小于 0.00002 px，固定仰角 4°，抬炮无导弹/炮镜位置漂移。
- VN20 复用 ZBD04A 启停音色，ZSL-92B 复用 ZBL08；分别登记 56、55 tick。新增 36 份装配配方和 41 份生成式回收表，沿用 KamAZ、Kozak 原手写表。85 个可驾驶 ID 均核对装配结果与掉落 ID。452 份模型、清单、数据、装配、回收文件与构建产物逐字节一致。

## 逐车表

“公开”指车型公开质量与动力资料，不保证具体出厂批次、乘载状态或整条传动链；“暂估”含同族、同级、游戏拟合或变型未确认。链接是该行**底盘线索**，不代表该页载有所有字段。WT 为游戏资料。无资料的挡比、换挡节奏、倒车速度和发动机转速是游戏标定，不视作实车档案；表内车速是上限和理论换挡点，不是实测速率。按原始功率填 kW，不再沿用 0.75 限速或按吨位自动给功率。缺峰扭数据由 SBW 自行推导。高挡按本车极速衔接，慢车压缩前三挡；升挡回落比例高于降挡线。

- 抗性表和默认开关取官方完整有序配置，血量列为 **官方 H₀ → 成品**，不是改前值。S=0，M₀ 分别为主战 55、履带步战 23、轮式步战及防空 20、轻甲 13、自行炮 40、卡车 10、轻车 3 吨。倍率为 `clamp(1 + 0.20 × log₂(M/M₀), 0.85, 1.20)`，向最近的 5 取整。27 辆按公开质量参与计算，其余有模板的用 H₀。BMP 衍生取 bmp_2，美德步战与普通西方履带车优先 bradley；轻型防空与防空导弹车为用途近似；BMPT 按坦克底盘，M270 按自行炮。对无直接对应者保留原表：VN20 待选重甲或步战；ZTZ-100、ZTQ-15、M10 待选轻坦或步战；边三轮和固定机枪等不套皮卡、TOW。
- 角速度列依 JSON 的轴顺序 **俯仰/水平，°/tick**，以点分隔各塔。能匹配的按 [WT](https://wiki.warthunder.com/) 对应平台 RB 数据暂拟合，乘 1.5、各轴封顶 90°/秒后除 20；缺轴保留原值并限幅。不是对原 JSON 再乘倍数。受限射界和锁轴独立保留。步战镜头和尾枪的射向不能从转速列推断。
- 代表性对照：[ZTZ-99A](https://wiki.warthunder.com/unit/cn_ztz_99a)、[M1A2 SEP v2](https://wiki.warthunder.com/unit/us_m1a2_sep2_abrams)、[ZBD04A](https://wiki.warthunder.com/unit/cn_zbd_04a)、[黄鼠狼](https://wiki.warthunder.com/unit/germ_marder_1a1)、[Puma](https://wiki.warthunder.com/unit/germ_schutzenpanzer_puma)、[ZSL-92](https://wiki.warthunder.com/unit/cn_zsl_92)。92B 借用 92 家族底盘与双机，并非 25 mm 版武器；CV90 借用 Mk IV，ZTQ-15 以 VT-5 作参考。高低机应优先用实车手册复核。

| ID | t / kW · 质量依据 | 前/倒 · 前三升挡 km/h | 官方表与 HP | 各塔俯仰/水平 | 检查项 |
|---|---|---|---|---|---|
| 2s25m | 18 / 368 · 暂估 [车型](https://en.wikipedia.org/wiki/2S25_Sprut-SD) | 70/20 · 10/15/43 | bmp_2 300→300 | 0.2625/2.625 · 4.5/4.5 | 双履带 4席 弹架估 归零 |
| 2s38 | 21.5 / 368 · 暂估 [WT](https://wiki.warthunder.com/unit/ussr_2s38) | 70/20 · 10/15/43 | bmp_2 300→300 | 3/4.5 | 双履带 1席 弹架估 归零 |
| 625e | 21 / 330 · 暂估 [车型](https://en.wikipedia.org/wiki/Type_08) | 100/17 · 18/32/57 | lav_ad 300→300 | 4.5/4.5 | 8轮 1席 弹架估 |
| 9m133 | — | — | tow 60→60 | 4.5/4.5 | 固定 1席 弹架原 归零 |
| aav7a1 | 29.1 / 390 · 公开 [车型](https://en.wikipedia.org/wiki/Assault_Amphibious_Vehicle) | 72/15 · 10/15/43 | bradley 300→320 | 4.5/3.295 | 双履带 21席 弹架原 分座/视角 |
| aavc7c1 | 29.1 / 390 · 暂估 [车型](https://en.wikipedia.org/wiki/Assault_Amphibious_Vehicle) | 72/15 · 10/15/43 | bradley 300→300 | 4.5/3.295 | 双履带 21席 分座/视角 |
| akm | 17.5 / 220 · 公开 [车型](https://en.wikipedia.org/wiki/9K33_Osa) | 80/17 · 18/32/57 | lav_ad 300→290 | 4.5/4.5 | 6轮 1席 弹架估 |
| amx56 | 53.7 / 1100 · 暂估 [车型](https://en.wikipedia.org/wiki/Leclerc_tank) | 72/38 · 10/18/40 | ztz_99a 500→500 | 2.25/3 · 4.5/4.5 | 双履带 5席 弹架估 归零 |
| bmd4m | 13.5 / 368 · 暂估 [车型](https://en.wikipedia.org/wiki/BMD-4) | 70/20 · 10/15/43 | bmp_2 300→300 | 4.5/4.5 | 双履带 4席 弹架估 |
| bmp3 | 18.7 / 375 · 公开 [车型](https://en.wikipedia.org/wiki/BMP-3) | 70/20 · 10/15/43 | bmp_2 300→280 | 2.625/2.625 | 双履带 8席 弹架原 分座/视角 |
| bmpt72 | 44 / 736 · 暂估 [WT](https://wiki.warthunder.com/unit/ussr_bmpt_72) | 60/4 · 10/18/40 | t_90a 500→500 | 0.75/3.375 | 双履带 1席 弹架估 |
| brdm2 | 7 / 104 · 公开 [车型](https://en.wikipedia.org/wiki/BRDM-2) | 100/20 · 18/32/57 | lav_150 270→230 | 4.5/3.295 | 4轮 4席 弹架估 |
| btr90 | 20.9 / 380 · 公开 [车型](https://en.wikipedia.org/wiki/BTR-90) | 100/20 · 18/32/57 | lav_25 300→305 | 2.625/2.625 · 2.625/2.625 | 8轮 10席 弹架原 |
| challenger_ds | 63.7 / 980 · 暂估 [WT](https://wiki.warthunder.com/unit/uk_challenger_1_mk_3_gulf) | 56/36 · 10/18/40 | m_1a_2 500→500 | 1.6875/2.325 · 4.5/4.5 | 双履带 4席 弹架估 |
| chonmaho5 | 40 / 560 · 暂估 [车型](https://en.wikipedia.org/wiki/Chonma-ho) | 50/6 · 10/18/37 | t_90a 500→500 | 4/3 · 4.5/4.5 | 双履带 4席 弹架估 归零 |
| cm34 | 22 / 336 · 暂估 [车型](https://en.wikipedia.org/wiki/CM-32_armoured_vehicle) | 100/17 · 18/32/57 | lav_25 300→300 | 4.5/4.5 · 4.5/4.5 | 8轮 7席 弹架估 分座/视角 |
| csk181 | 8 / 184 · 暂估 [车型](https://en.wikipedia.org/wiki/Dongfeng_Mengshi) | 120/25 · 18/32/57 | lav_150 270→270 | 4.5/4.5 | 4轮 9席 弹架原 |
| cv90 | 37 / 735 · 暂估 [WT](https://wiki.warthunder.com/unit/sw_cv_90_mk4) | 70/45 · 10/15/43 | bradley 300→300 | 1.7475/2.6175 | 双履带 9席 弹架估 归零 |
| dshk | — | — | 保留 40 | 4.5/4.5 | 固定 1席 弹架原 归零 |
| fav_a | 1.5 / 150 · 暂估 [车型](https://en.wikipedia.org/wiki/Desert_Patrol_Vehicle) | 70.56/20 · 18/32/52.2 | sodayo_pick_up_hmg 175→175 | 4.5/4.5 | 4轮 6席 弹架估 |
| flarakpz1 | 32.5 / 441 · 暂估 [WT](https://wiki.warthunder.com/unit/germ_flarakpz_1) | 75/75 · 10/15/43 | bradley 300→300 | 3/4.5 | 双履带 1席 弹架估 |
| hj8 | — | — | tow 60→60 | 4.5/4.5 | 固定 1席 弹架原 归零 |
| humvee | 3.85 / 142 · 暂估 [车型](https://en.wikipedia.org/wiki/Humvee) | 110/25 · 18/32/57 | sodayo_pick_up_hmg 175→175 | 4.5/4.5 | 4轮 5席 弹架估 |
| humveetow | 3.85 / 142 · 暂估 [车型](https://en.wikipedia.org/wiki/Humvee) | 110/25 · 18/32/57 | sodayo_pick_up_tow 175→175 | 4.5/4.5 | 4轮 5席 弹架估 |
| k1a1 | 53.2 / 890 · 公开 [车型](https://en.wikipedia.org/wiki/K1_88-Tank) | 65/32 · 10/18/40 | ztz_99a 500→495 | 3.6/4 · 4.5/4.5 | 双履带 4席 弹架估 |
| kamaz_typhoon | 21 / 336 · 公开 [车型](https://en.wikipedia.org/wiki/Kamaz_Typhoon) | 105/20 · 18/32/57 | lav_150 270→305 | — | 6轮 16席 |
| kozak5 | 10 / 246 · 暂估 [车型](https://en.wikipedia.org/wiki/Kozak_%28armored_personnel_carrier%29) | 120/25 · 18/32/57 | lav_150 270→270 | 3.6/3.2 | 4轮 5席 弹架估 |
| kraka_commander | 1.61 / 19 · 暂估 包内拟合 | 55/15 · 18/29.7/40.7 | sodayo_pick_up 175→175 | — | 4轮 3席 |
| kraka_milan_f1 | 1.61 / 19 · 暂估 包内拟合 | 55/15 · 18/29.7/40.7 | sodayo_pick_up_tow 175→175 | 4.5/4.5 | 4轮 3席 弹架估 |
| l1a2 | 47.5 / 610 · 公开 [车型](https://en.wikipedia.org/wiki/Flakpanzer_Gepard) | 65/25 · 10/15/43 | bradley 300→360 | 3.15/4.5 | 双履带 3席 弹架估 清孤项 |
| leopard2a4 | 55.2 / 1100 · 公开 [车型](https://en.wikipedia.org/wiki/Leopard_2) | 68/31 · 10/18/40 | m_1a_2 500→500 | 3/3 · 4.5/4.5 | 双履带 4席 弹架估 |
| leopard2a7 | 66.5 / 1100 · 暂估 [车型](https://en.wikipedia.org/wiki/Leopard_2) | 63/29 · 10/18/40 | m_1a_2 500→500 | 3/3 | 双履带 4席 弹架估 归零 |
| m10booker | 38.1 / 600 · 暂估 [车型](https://en.wikipedia.org/wiki/M10_Booker) | 67/40 · 10/18/40 | 保留 250 | 0.75/3 · 4.5/4.5 | 双履带 4席 弹架估 归零 |
| m1126 | 16.47 / 260 · 公开 [车型](https://en.wikipedia.org/wiki/M1126_Infantry_Carrier_Vehicle) | 96/12 · 18/32/57 | lav_25 300→285 | 4.5/4.5 | 8轮 11席 弹架原 分座/视角 |
| m1128 | 21.351 / 260 · 公开 [车型](https://en.wikipedia.org/wiki/M1128_mobile_gun_system) | 96/12 · 18/32/57 | lav_25 300→305 | 2.7/3 · 4.5/4.5 | 8轮 2席 弹架原 |
| m113 | 12.3 / 205 · 公开 [车型](https://en.wikipedia.org/wiki/M113_armored_personnel_carrier) | 68/15 · 10/15/43 | bradley 300→255 | 4.5/4.5 | 双履带 14席 弹架原 分座/视角 |
| m1296 | 24.9 / 260 · 暂估 [WT](https://wiki.warthunder.com/unit/us_m1296_dragoon) | 100/13 · 18/32/57 | lav_25 300→300 | 4.5/4.5 · 4.5/4.5 | 8轮 10席 弹架原 分座/视角 清孤项 |
| m1a1hc | 61.3 / 1120 · 暂估 [车型](https://en.wikipedia.org/wiki/M1_Abrams) | 68/38 · 20/26/46 | m_1a_2 500→500 | 1.8/3 · 4.5/4.5 | 双履带 4席 弹架原 |
| m1a2sepv1 | 63 / 1120 · 暂估 [车型](https://en.wikipedia.org/wiki/M1_Abrams) | 68/38 · 20/26/46 | m_1a_2 500→500 | 1.8/3 · 4.5/4.5 | 双履带 4席 弹架原 |
| m1a2sepv2 | 64.6 / 1120 · 公开 [车型](https://en.wikipedia.org/wiki/M1_Abrams) | 68/38 · 20/26/46 | m_1a_2 500→525 | 1.8/3 · 4.5/4.5 | 双履带 4席 弹架原 |
| m2 | — | — | 保留 40 | 4.5/4.5 | 固定 1席 弹架原 |
| m270 | 24.04 / 373 · 公开 [车型](https://en.wikipedia.org/wiki/M270_Multiple_Launch_Rocket_System) | 64/15 · 10/15/43 | plz_05 450→385 | 4.5/4.5 | 双履带 1席 弹架估 清孤项 |
| m3a3 | 29.9 / 447 · 暂估 [WT](https://wiki.warthunder.com/unit/us_m3a3_bradley) | 66/15 · 10/15/43 | bradley 300→300 | 4.5/1.875 | 双履带 9席 弹架原 归零 分座/视角 |
| marder_1a1_milan_f1 | 28.5 / 441 · 公开 [车型](https://en.wikipedia.org/wiki/Marder_%28IFV%29) | 65/65 · 10/15/43 | bradley 300→320 | 1.125/1.8 · 4.5/4.5 | 双履带 8席 弹架估 分座/视角 |
| marder_1a2_milan_f1 | 28.5 / 441 · 公开 [车型](https://en.wikipedia.org/wiki/Marder_%28IFV%29) | 65/65 · 10/15/43 | bradley 300→320 | 1.125/1.8 | 双履带 7席 弹架估 分座/视角 |
| merkava_mk4 | 65 / 1100 · 公开 [车型](https://en.wikipedia.org/wiki/Merkava) | 64/32 · 10/18/40 | m_1a_2 500→525 | 1.125/2.55 · 4.5/4.5 | 双履带 8席 弹架估 分座/视角 清孤项 |
| milan_f1 | — | — | tow 60→60 | 4.5/4.5 | 固定 1席 |
| mk19 | — | — | 保留 40 | 4.5/4.5 | 固定 1席 归零 |
| motuo | 0.28 / 15 · 暂估 包内拟合 | 70.56/5 · 18/32/52.2 | 保留 100 | — | 3轮 2席 |
| mv3 | 12 / 206 · 暂估 包内拟合 | 97.2/17 · 18/32/57 | truck 300→300 | — | 6轮 17席 清孤项 |
| mv3_armed | 12 / 206 · 暂估 包内拟合 | 97.2/17 · 18/32/57 | truck 300→300 | 3/3 | 6轮 13席 弹架原 |
| mv3_supply | 12 / 206 · 暂估 包内拟合 | 97.2/17 · 18/32/57 | truck 300→300 | — | 6轮 9席 |
| project640 | 48 / 919 · 暂估 [WT](https://wiki.warthunder.com/unit/ussr_t_80bvm) | 70/11 · 20/26/46 | t_90a 500→500 | 4.5/3.765 · 4.5/4.5 | 双履带 4席 弹架估 归零 |
| puma | 43 / 800 · 公开 [车型](https://en.wikipedia.org/wiki/Puma_%28German_infantry_fighting_vehicle%29) | 70/30 · 10/15/43 | bradley 300→355 | 3.375/3.375 · 4.5/4.5 | 双履带 9席 弹架估 |
| qjz89 | — | — | 保留 40 | 4.5/4.5 | 固定 1席 弹架原 归零 |
| santana | 1.3 / 70 · 暂估 [车型](https://en.wikipedia.org/wiki/Volkswagen_Santana) | 112/25 · 18/32/57 | sodayo_pick_up 175→175 | — | 4轮 5席 |
| sba60k2 | 15.9 / 179 · 暂估 [车型](https://en.wikipedia.org/wiki/SBA-60K2_Bulat) | 90/20 · 18/32/57 | lav_150 270→270 | — | 6轮 8席 分座/视角 |
| sbc | 1.61 / 19 · 暂估 包内拟合 | 55/15 · 18/29.7/40.7 | sodayo_pick_up 175→175 | — | 4轮 3席 |
| spg9 | — | — | 保留 100 | 4.5/4.5 | 固定 1席 |
| strv103 | 42.5 / 581 · 公开 [车型](https://en.wikipedia.org/wiki/Stridsvagn_103) | 49/49 · 10/18/36.3 | ztz_99a 500→465 | 1/0 · 4.5/4.5 | 特殊 2席 弹架估 归零 清孤项 |
| sx1 | 1.5 / 150 · 暂估 [车型](https://en.wikipedia.org/wiki/Desert_Patrol_Vehicle) | 70.56/20 · 18/32/52.2 | sodayo_pick_up_hmg 175→175 | 4.5/4.5 | 4轮 6席 弹架估 |
| t72b3 | 46 / 831 · 暂估 [车型](https://en.wikipedia.org/wiki/T-72) | 60/4 · 10/18/40 | t_90a 500→500 | 3/3 · 4.5/4.5 | 双履带 4席 弹架原 |
| t80 | 46 / 919 · 暂估 [WT](https://wiki.warthunder.com/unit/ussr_t_80bvm) | 70/11 · 20/26/46 | t_90a 500→500 | 3/3 · 4.5/4.5 | 双履带 4席 弹架估 归零 |
| t80b | 42.5 / 735 · 公开 [车型](https://en.wikipedia.org/wiki/T-80) | 70/11 · 20/26/46 | t_90a 500→465 | 0.2475/1.8 · 4.5/4.5 | 双履带 4席 弹架估 |
| t90mh | 48 / 831 · 暂估 [车型](https://en.wikipedia.org/wiki/T-90) | 60/4 · 10/18/40 | t_90a 500→500 | 3/3 · 4.5/4.5 | 双履带 4席 弹架原 归零 |
| toyota_seiki | 2.4 / 206 · 暂估 [车型](https://en.wikipedia.org/wiki/Toyota_Century) | 112/25 · 18/32/57 | sodayo_pick_up 175→175 | — | 4轮 5席 |
| tunguska | 35 / 529 · 公开 [车型](https://en.wikipedia.org/wiki/2K22_Tunguska) | 65/20 · 10/15/43 | bmp_2 300→335 | 4.5/4.5 | 双履带 3席 弹架估 归零 |
| type100 | 48 / 1103 · 暂估 包内拟合 | 70/30 · 10/18/40 | 保留 300 | 4.5/3.765 · 4.5/4.5 | 双履带 4席 弹架估 |
| ural4320 | 15 / 176 · 暂估 [车型](https://en.wikipedia.org/wiki/Ural-4320) | 85/17 · 18/32/57 | truck 300→300 | — | 6轮 14席 清孤项 |
| ural4320_supply | 15 / 176 · 暂估 [车型](https://en.wikipedia.org/wiki/Ural-4320) | 85/17 · 18/32/57 | truck 300→300 | — | 6轮 8席 清孤项 |
| ural4320_zu23 | 15 / 176 · 暂估 [车型](https://en.wikipedia.org/wiki/Ural-4320) | 85/17 · 18/32/57 | truck 300→300 | 3/3 | 6轮 3席 弹架原 |
| vn20 | 52 / 956 · 暂估 [WT](https://wiki.warthunder.com/unit/cn_vn_20) | 70/17 · 10/15/43 | 保留 480 | 2.625/2.625 · 4.5/4.5 · 4.5/4.5 | 双履带 8席 弹架估 |
| vt4a1 | 52 / 895 · 暂估 [车型](https://en.wikipedia.org/wiki/VT-4) | 70/17 · 10/18/40 | ztz_99a 500→500 | 1.125/2.85 · 4.5/4.5 | 双履带 5席 弹架估 |
| vt4b | 52 / 956 · 暂估 [WT](https://wiki.warthunder.com/unit/cn_vt_4b) | 70/17 · 10/18/40 | ztz_99a 500→500 | 1.125/2.85 · 4.5/4.5 | 双履带 5席 弹架估 |
| wlhgzu23 | 1.6 / 75 · 暂估 [车型](https://en.wikipedia.org/wiki/Wuling_Hongguang) | 70.56/20 · 18/32/52.2 | sodayo_pick_up 175→175 | 4.5/4.5 | 4轮 6席 弹架估 |
| wlsc | 1.4 / 75 · 暂估 [车型](https://en.wikipedia.org/wiki/Wuling_Rongguang) | 70.56/20 · 18/32/52.2 | sodayo_pick_up 175→175 | — | 4轮 5席 |
| zbd04a | 24 / 500 · 公开 [车型](https://en.wikipedia.org/wiki/ZBD-04) | 70/17 · 10/15/43 | bmp_2 300→305 | 2.625/2.625 | 双履带 8席 弹架原 |
| zbd05 | 26.5 / 410 · 公开 [车型](https://en.wikipedia.org/wiki/Type_05_amphibious_fighting_vehicle) | 65/17 · 10/15/43 | bmp_2 300→310 | 4.5/3.295 | 双履带 10席 弹架原 分座/视角 |
| zbl08 | 21 / 330 · 公开 [车型](https://en.wikipedia.org/wiki/Type_08) | 100/17 · 18/32/57 | lav_25 300→305 | 4.5/3.295 | 8轮 7席 弹架原 分座/视角 |
| zlt11 | 23 / 330 · 暂估 [车型](https://en.wikipedia.org/wiki/Type_08) | 100/17 · 18/32/57 | lav_25 300→300 | 0.45/1.95 · 4.5/4.5 | 8轮 2席 弹架原 |
| zsd05 | 26.5 / 410 · 暂估 [车型](https://en.wikipedia.org/wiki/Type_05_amphibious_fighting_vehicle) | 65/17 · 10/15/43 | bmp_2 300→300 | 4.5/3.295 | 双履带 7席 弹架原 分座/视角 |
| zsd89a | 14.3 / 240 · 暂估 [车型](https://en.wikipedia.org/wiki/Type_89_AFV) | 65/15 · 10/15/43 | bmp_2 300→300 | 4.5/3.295 | 双履带 7席 弹架估 分座/视角 |
| zsd89a_covered | 14.3 / 240 · 暂估 [车型](https://en.wikipedia.org/wiki/Type_89_AFV) | 65/15 · 10/15/43 | bmp_2 300→300 | 4.5/3.295 | 双履带 9席 弹架原 分座/视角 |
| zsl10 | 21 / 330 · 暂估 [车型](https://en.wikipedia.org/wiki/Type_08) | 100/17 · 18/32/57 | lav_25 300→300 | 4.5/3.295 | 8轮 7席 弹架原 分座/视角 |
| zsl92b | 15.8 / 235 · 暂估 [车型](https://en.wikipedia.org/wiki/WZ-551) | 88/7 · 18/32/57 | lav_25 300→300 | 3/3.375 | 6轮 8席 弹架估 |
| zsu234 | 19 / 209 · 公开 [车型](https://en.wikipedia.org/wiki/ZSU-23-4) | 50/12 · 10/15/37 | bmp_2 300→285 | 4.5/4.5 | 双履带 1席 弹架估 |
| ztd05 | 26.5 / 410 · 暂估 [车型](https://en.wikipedia.org/wiki/Type_05_amphibious_fighting_vehicle) | 65/17 · 10/15/43 | bmp_2 300→300 | 4.5/3.295 · 4.5/4.5 | 双履带 2席 弹架原 |
| ztq15 | 33 / 650 · 暂估 [WT](https://wiki.warthunder.com/unit/cn_vt_5) | 71/33 · 10/18/40 | 保留 300 | 1.5/3 · 4.5/4.5 | 双履带 3席 弹架原 |
| ztz59a | 36 / 390 · 暂估 [车型](https://en.wikipedia.org/wiki/Type_59_tank) | 50/8 · 10/18/37 | ztz_99a 500→500 | 0.3375/0.75 · 4.5/4.5 | 双履带 2席 弹架估 |
| ztz96a | 42.8 / 636 · 公开 [车型](https://en.wikipedia.org/wiki/Type_96_tank) | 59/6 · 10/18/40 | ztz_99a 500→465 | 0.45/2.25 · 4.5/4.5 | 双履带 2席 弹架原 |
| ztz99a | 55 / 1119 · 公开 [车型](https://en.wikipedia.org/wiki/ZTZ-99) | 80/34 · 10/18/40 | ztz_99a 500→500 | 1.125/2.85 · 4.5/4.5 | 双履带 4席 弹架原 |
| ztz99ah | 55 / 1119 · 暂估 [车型](https://en.wikipedia.org/wiki/ZTZ-99) | 80/34 · 10/18/40 | ztz_99a 500→500 | 1.125/2.85 · 4.5/4.5 | 双履带 5席 弹架估 |
| ztz99bh | 55 / 1119 · 暂估 [车型](https://en.wikipedia.org/wiki/ZTZ-99) | 80/34 · 10/18/40 | ztz_99a 500→500 | 1.125/2.85 · 4.5/4.5 | 双履带 5席 弹架估 归零 |
| zu23 | — | — | 保留 120 | 4.5/4.5 | 固定 1席 弹架原 |

## 弹种对照与待核

按弹种名称和弹体而不是槽位顺序核对，下面列的是此次换算的参考值。名称按资源键末段小写归并。常规弹按参考 m/s ÷ 40；导弹和火箭动力学单独保留，不用巡航速度反推离架速度。参考包含同弹族拟合，非全部逐型号原厂验证。公开资料例：[Rh 202](https://en.wikipedia.org/wiki/Rheinmetall_Mk_20_Rh-202)、[2A70](https://en.wikipedia.org/wiki/2A70)、[2A42](https://en.wikipedia.org/wiki/2A42)、[M242](https://en.wikipedia.org/wiki/M242_Bushmaster)、[M2](https://en.wikipedia.org/wiki/M2_Browning)、[M829](https://en.wikipedia.org/wiki/M829)、[MG3](https://en.wikipedia.org/wiki/Rheinmetall_MG_3)、[QJY-88](https://en.wikipedia.org/wiki/QJY-88)。DTC10-125、DTB 系、Strv 103、3BM60、M900 等另取同平台 WT 对照。125 mm 高爆借 DTB-125；北约 30 mm HE 与东系 30 mm HE 分开取值。

| 参考 m/s | Velocity | 名称 |
|---:|---:|---|
| 185 | 4.625 | ag17 |
| 190 | 4.75 | 87 |
| 240 | 6 | mk19 |
| 355 | 8.875 | 3of70 |
| 680 | 17 | m61a |
| 732 | 18.3 | m393a2 |
| 745 | 18.625 | rpk |
| 820 | 20.5 | mg3、qjz89 |
| 825 | 20.625 | 88c、w85 |
| 830 | 20.75 | m39c |
| 840 | 21 | m240、t74、58mg |
| 845 | 21.125 | nsvt |
| 850 | 21.25 | 3of46、54t、dshk、dtb10125 |
| 853 | 21.325 | m60e2 |
| 855 | 21.375 | pktm、pktm_rcws、pkt、weapon.superbwarfare.7_62mm_coax、pkmt |
| 860 | 21.5 | kord |
| 890 | 22.25 | m2hb、crc_f1、k6 |
| 895 | 22.375 | qjt |
| 900 | 22.5 | type59he |
| 960 | 24 | 30mm_apt_ap、30mm_hefi_he、cannon_30mm_aa、30mm_dty02_30_hei、30mm_dtb02_30_he |
| 970 | 24.25 | cannon_23mm_aa |
| 1000 | 25 | or-281u |
| 1005 | 25.125 | kpvt |
| 1015 | 25.375 | dm11 |
| 1044 | 26.1 | rh202_he |
| 1080 | 27 | weapon.superbwarfare.30mm_2a42_he、30mm_hefi_he |
| 1100 | 27.5 | weapon.superbwarfare.25mm_cannon_aa、occ120f1、weapon.superbwarfare.25mm_cannon_he、rh202_ap |
| 1120 | 28 | 30mm_3ubr8_apds、30mm_dtc04_30_apds |
| 1140 | 28.5 | dm12 |
| 1175 | 29.375 | cannon_35mm_aa |
| 1345 | 33.625 | 25mm_m791_apds |
| 1410 | 35.25 | m908 |
| 1430 | 35.75 | 30mm_mk258_apfsds |
| 1432 | 35.8 | type59ap |
| 1450 | 36.25 | m66 |
| 1500 | 37.5 | 3ubm22 |
| 1505 | 37.625 | m900 |
| 1575 | 39.375 | m829a1 |
| 1650 | 41.25 | dm33 |
| 1660 | 41.5 | 3bm60 |
| 1720 | 43 | dm63 |
| 1770 | 44.25 | dtc10125 |
| 1790 | 44.75 | ofl_120_f1 |

官方伤害取样详工作流 §6.4。20、25、30 mm 分别对应 lav_150、bradley、bmp_2；常规防空机炮暂取 lav_ad，同轴与重机枪取 ztz_99a，架射线导按 bradley / tow。炮射、攻顶、低压炮、无同类的特殊弹不强行套主战炮。**待核列保持原伤害/初速**。清除项仅指原来没有任何席位使用的武器键，不新增乘员权限，不删除模型或共享资源。

| ID | 未套官方伤害 | 待核常规初速 | 清除孤立武器键 |
|---|---|---|---|
| 2s25m | 9m119m1 | — | — |
| 2s38 | 3ubm22、or-281u | — | — |
| aav7a1 | mk19 | — | — |
| akm | missile_9m37 | — | — |
| bmd4m | 3of70、9m117m1 | — | — |
| bmp3 | 3of70、9m117m1 | — | — |
| btr90 | ag17 | — | — |
| challenger_ds | — | l27a1 | — |
| chonmaho5 | — | chonmaho5_115mm、chonmaho5_115mm_he | — |
| csk181 | 87 | — | — |
| cv90 | spike_lr_entity、spike_lr_point | — | — |
| flarakpz1 | roland | — | — |
| k1a1 | — | k279、k280 | — |
| kozak5 | — | kozak5_hmg | — |
| l1a2 | — | — | MachineGun |
| m10booker | m900、m393a2 | — | — |
| m1128 | m900、m393a2、lahat | — | — |
| m1296 | — | — | PassengerMachineGun |
| m270 | mlrs_rocket | — | Cannon |
| m3a3 | tow_top_attack | — | — |
| merkava_mk4 | — | — | PassengerMachineGun |
| mk19 | mk19 | — | — |
| mv3 | — | — | Cannon |
| puma | spike_lr_entity、spike_lr_point | — | — |
| spg9 | pg9 | pg9 | — |
| strv103 | m66、m61a | — | PassengerMachineGun |
| t72b3 | 9m119m1 | — | — |
| t80 | 9m119m1 | — | — |
| t80b | 9m112 | — | — |
| t90mh | 9m119m1 | — | — |
| tunguska | missile_9m311 | — | — |
| type100 | dtc10105、dtb10105 | dtc10105、dtb10105 | — |
| ural4320 | — | — | Cannon |
| ural4320_supply | — | — | Cannon |
| vn20 | 3of70、aps03、hj12 | — | — |
| vt4a1 | gp125 | — | — |
| vt4b | gp125 | — | — |
| zbd04a | 3of70、aps03 | — | — |
| zlt11 | dtc10105、dtb10105、gp105 | dtc10105、dtb10105 | — |
| ztd05 | dtc10105、dtb10105、gp105 | dtc10105、dtb10105 | — |
| ztq15 | dtc10105、dtb10105、gp105、87 | dtc10105、dtb10105 | — |
| ztz59a | type59ap、type59he | type54lmg | — |
| ztz96a | gp125 | — | — |
| ztz99a | gp125 | — | — |
| ztz99ah | gp125 | — | — |
| ztz99bh | gp125 | — | — |

## 上线前仍须实测

1. 不装覆盖包启动客户端和专服。检查启动声音、松键取消、熄火 P、转速与一至三挡、倒车和换挡回落。先测 ZTZ99A、M1A2 SEP v2、ZBD04A、ZBL08，特别注意功率回归后的轮式车加速与爬坡。
2. 92B、斯崔克、CSK-181、Kraka、边三轮核对静止沉降、转向和倒车轮相；Puma、M113、M270、VN20 核对履带触地与制动。测两栖车上下岸。离线解析不能证明动态接触、换挡或极速。
3. 按席位实测镜头、下车安全与多人可见性。主副塔同时操作并检查极限角；VN20、黄鼠狼 1A1 重点测后站，主炮、机炮、同轴和导弹分弹种打靶。再加附属验证弹架与命中分区，最后单独加载服务器数据包检查覆盖。
