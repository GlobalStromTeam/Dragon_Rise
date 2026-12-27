# 地面载具变速箱分配

在[载具数据](../src/main/resources/data/dragonrise_reforge/sbw/vehicles)的 `EngineInfo` 中配置 `TransmissionType`。左下角按车型显示 `MT` 或 `AT`，右边是当前挡位。驾驶模式、按键和服务端策略见[地面载具换挡](ground-vehicle-shifting.md)。

- 可以自行升降挡的车型用 `AT`，包括可自动选挡的 AMT 和手自一体。高级和进阶模式下也无需手动选挡。
- 仍需驾驶员逐挡操作的车型用 `MT`。液力变矩器、自动离合器或动力换挡机构本身不能证明车辆会自动选挡。
- 游戏数据中的挡数和转速沿用现有物理设置。表中链接只支持相应的原型或部件。对没有注明批次的改型、同底盘衍生车和资料不足的型号，按备注作游戏内取舍。表中使用文件名，去掉了 `.json` 后缀。

## 自动挡 AT（69 份）

| 车系 | 载具 ID | 配置依据与假设 |
| --- | --- | --- |
| M1 艾布拉姆斯车系 | `m1a1hc`、`m1a2sepv1`、`m1a2sepv2` | M1 的四速自动变速箱，按同系列配置。[美国陆军 M1 资料](https://asc.army.mil/docs/wsh2/1991-wsh.pdf#page=19) |
| M113 车系 | `m106`、`m113`、`m163` | M106 和 M113 有自动选挡，M163 沿用同底盘判断。[丹麦装甲博物馆](https://www.pansermuseet.dk/en/the-exhibition/armored-vehicles/m113-family/) |
| 悍马 | `humvee`、`humveetow` | 按 AM General 的自动挡车型。[AM General HMMWV](https://www.amgeneral.com/wp-content/uploads/2019/12/M1165-INT.pdf#page=2) |
| 美国其他装甲车辆 | `aav7a1`、`aavc7c1`、`m109g`、`m10booker`、`m270`、`m3a3` | 按 AAV7、M109、Booker、MLRS 和 Bradley 车系的动力包推定。[美国陆军 Bradley 资料](https://asc.army.mil/docs/wsh2/2004-wsh.pdf#page=242) |
| 斯特赖克 | `m1126`、`m1128`、`m1296` | 按 Stryker 家族的自动变速箱归类。 |
| 豹 1 与猎豹 | `leopard_1`、`l1a2` | 按 ZF 4HP 250 带自动选挡的版本。 |
| 豹 2 | `leopard2a4`、`leopard2a7` | HSWL 354 具备全自动模式。[RENK HSWL 354](https://staging.renk.com/_Resources/Persistent/e/0/b/f/e0bfd0555531ffa8a52b59c801eff5742a433796/HSWL%20354.pdf#page=2) |
| 黄鼠狼及同底盘衍生车 | `marder_1a1_milan_f1`、`marder_1a2_milan_f1`、`flarakpz1` | 按具备自动选挡的黄鼠狼车系归类。 |
| 德国其他装甲车 | `puma`、`luchs_a1`、`tpz1_fuchs` | 按美洲狮、山猫和狐狸的自动变速箱版本。[RENK HSWL 256 EVO](https://www.renk.com/_Resources/Persistent/e/a/d/9/ead961812978d88d2f36ab8b3f9a46131cfec744/HSWL%20256%20EVO.pdf#page=2) |
| 英国与法国 | `challenger_1_mk3`、`challenger_ds`、`mcv_80_warrior`、`amx56`、`vab` | 挑战者 1 按 TN37，武士和勒克莱尔按相应自动变速箱。VAB 按后期改进型推定。 |
| 瑞典 | `strv103`、`bkan1c`、`cv90` | Strv 103 以 103C 为参考。Bkan 1C 和 CV90 按各自车系推定。[瑞典 Arsenalen 博物馆](https://www.arsenalen.se/vehiclecollection/stridsvagn-strv-103c-strv-s/) |
| 以色列 | `merkava_mk1`、`merkava_mk2`、`merkava_mk3`、`merkava_mk4`、`namer_30`、`eitan`、`spyder_aio` | 按各代梅卡瓦、雌虎、埃坦动力包归类。SPYDER 按配自动挡的卡车底盘推定。[RENK HSWL 284C](https://www.renk.com/en/products/vehicles/transmissions/hswl-284-c) |
| 韩国 | `k1a1` | 按 K1 系列的自动变速箱。 |
| T-90M | `t90mh` | 驾驶员可启用自动换挡。[T-90M 使用手册](https://www.military-references.com/wp-content/uploads/books/tanks/russia/t-90/TANK_T-90M_Part_2_Intended_use_188_M_RE1.pdf.pdf#page=30) |
| 俄乌其他装甲车辆 | `btr90`、`kamaz_typhoon`、`kozak5`、`tunguska` | 按 BTR-90、台风、Kozak-5 和 GM-352 底盘推定。 |
| 99A 车系与轻坦 | `ztz99a`、`ztz99ah`、`ztz99bh`、`ztq15` | 99A 可自动换挡。衍生型按同车系配置，15 式按自动挡使用。[《黄埔》99A 介绍](https://www.huangpu.org.cn/hpzz/hpzz201906/202001/t20200109_12231350.html) |
| 国产出口车 | `vt4a1`、`vt4b`、`vn20` | 按 VT-4 系列及配套重型装甲底盘推定。 |
| 国产两栖与履带战车 | `zbd04a`、`zbd05`、`zsd05`、`ztd05` | 按 04A 与 05 系列的综合传动版本推定。 |
| 轮式装甲车 | `cm34`、`zbl08`、`zlt11`、`zsl10`、`625e` | 按云豹、08 车系和 625E 所用轮式底盘推定。 |
| 通用军车 | `mv3`、`mv3_armed`、`mv3_supply`、`csk181` | MV3 的 AMT 可自动选挡。CSK-181 存在不同配置，选自动挡版。[东风猛士车型表](https://www.dongfengmengshi.com/products) |
| 乘用车 | `toyota_seiki` | 按丰田世纪自动挡版本。[丰田车型资料](https://global.toyota/en/newsroom/toyota/22217332.html) |

## 手动挡 MT（71 份）

| 车系 | 载具 ID | 配置依据与假设 |
| --- | --- | --- |
| 早期及二战车型 | `ba10`、`bm13n`、`churchill_vii`、`comet`、`is2`、`kv1`、`kv2`、`lvt`、`m3stuart`、`m4a2`、`m4a2_105`、`markv`、`panzer4`、`t26b`、`t3476`、`t3485`、`tiger`、`type3`、`type97`、`type97q` | 按早期手动变速箱选挡。 |
| 需要驾驶员选挡的变速箱 | `pershing`、`m48ga2_448_edge`、`chieftain_mk10`、`amx_10p` | 含液力或半自动机构，仍由驾驶员选择挡位。 |
| 其他传统履带战车 | `amx_30b`、`chonmaho5`、`pt_76b`、`t55a`、`t62_obr67`、`t62m`、`t80`、`t80b`、`zsu234`、`ztz59a`、`ztz96a` | 按手动选挡版。T-80BVM 沿用机械选挡，未按驾驶轻便程度推断。 |
| T-72 系 | `t72b3`、`bmpt72` | T-72B3 按早期基础型处理。厂方确认自动选挡的 B3M 属于升级版本。[Rostec 对 B3M 的说明](https://rostec.ru/media/news/i-tanki-nashi-bystry/) |
| BMP 及空降车系 | `bmp3`、`2s38`、`bmd4m`、`2s25m` | BMP-3 的操作手册要求用选挡杆换挡。其余暂按同类底盘手动选挡处理，具体批次待确认。[BMP-3 使用手册](https://www.military-references.com/wp-content/uploads/books/ifv/ussr/bmp-3/%D0%91%D0%BE%D0%B5%D0%B2%D0%B0%D1%8F_%D0%BC%D0%B0%D1%88%D0%B8%D0%BD%D0%B0_%D0%BF%D0%B5%D1%85%D0%BE%D1%82%D1%8B_%D0%91%D0%9C%D0%9F-3_%D0%A0%D1%83%D0%BA%D0%BE%D0%B2%D0%BE%D0%B4%D1%81%D1%82%D0%B2%D0%BE_%D0%BF%D0%BE_%D1%8D%D0%BA%D1%81%D0%BF%D0%BB%D1%83%D0%B0%D1%82%D0%B0%D1%86%D0%B8%D0%B8_%D0%A7%D0%B0%D1%81%D1%82%D1%8C_2_2015.pdf#page=121) |
| 传统轮式车辆 | `akm`、`brdm2`、`karak_640`、`karak_640_commander`、`karak_640_milan_f1`、`motuo`、`sba60k2`、`ural4320`、`ural4320_supply`、`ural4320_zu23` | 按现有底盘的手动选挡版本。 |
| 国产早期装甲车辆 | `92b`、`zsl92`、`zsd89a`、`zsd89a_covered` | 按早期手动选挡配置。 |
| 乘用车及改装车 | `santana`、`wlhgzu23`、`wlsc` | 按手动挡桑塔纳与五菱宏光。 |
| 特殊传动、原型和非标准载具 | `maus`、`pak40`、`project640` | 缺少可直接套用的自动选挡依据，沿用旧驾驶规则。 |
| 虚构、未识别或测试车辆 | `cav`、`cyborg_tank`、`darkbear`、`fav_a`、`hyr0`、`pzbjy`、`silverhand_mk_iv`、`sx1`、`test`、`type100` | 无可靠原型或版本未明确，沿用旧驾驶规则。 |
