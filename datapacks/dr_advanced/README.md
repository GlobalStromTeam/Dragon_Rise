# 高级补给站

将本目录作为数据包启用，服务端还需运行 dr_advanced.js、dr_supply.js 和 dr_primary.js。依赖项目模组、卓越前线 0.8.10 快照 5fc11614、Cold War 0.51.0 和 KubeJS。脚本独立备份。

- 管理员执行 `/function dr_advanced:give`，右键空旷地面上表面。生成蛋部署要求权限等级至少为 2。高级站使用 `dr_advanced_shop` 标签，常驻且不计入电台冷却。
- 可选执行 `/function dr_advanced:kit`，在站旁 5 格内放下 3×3 共振基座，在中心上方放置武器重塑台。建议同一地面。高级站右下角调用原生高级界面，玩家须在重塑台 8 格内。原生操作检查材料和枪械条件。详情返回选枪页，关闭选枪页回到世界。
- 执行 `/function dr_advanced:remove` 清除附近 6 格内最近的高级站。实体方块另行拆除。
- 商品和定价在 dr_advanced.js 的 DR_ADV_ITEMS 中调整。购买需要空位，枪支附首个弹匣，主武器放入快捷栏一号位。

| 商品 | 点数 | 原型依据 |
| --- | ---: | --- |
| Cold War L85A1 | 10 | [英国国家陆军博物馆](https://collection.nam.ac.uk/detail.php?acc=1990-09-116-1) |
| Cold War FAMAS F1 | 10 | [法国国防部达盖行动影像](https://imagesdefense.gouv.fr/fr/operation-daguet-cassette-530-pool-tf1-riyad-pc-daguet-interpretation-photographique-poste-de-securite-itw-lt-1er-ri-lancements-journalistes.html)记录 FAMAS，F1 取自本机模型 |
| 卓越前线 M60 | 14 | [美国国家档案馆沙漠盾牌行动影像](https://nara.getarchive.net/media/spec-tracy-burgett-810th-military-police-company-mans-a-762mm-m60-machine-gun-d3e22e) |
| Cold War AT4 | 8 | 项目指定发射器 |
| PASGT 头盔、装甲板、ACOG、SUSAT | 6、3、5、5 | 额外装备 |
