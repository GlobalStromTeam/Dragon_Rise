# DragonRiseReforge / 龙之崛起


## 介绍

“卓越前线"的附属载具包。

## 开发工具（改模型/加护甲先看这里）

- **[tools/README.md](tools/README.md)** —— 全部工具与脚本索引；**护甲流水线**（`.bbmodel`/`.geo.json` → 护甲 geo → 校验 → 图标 → 注册）的入口
- **[docs/护甲模型规范.md](docs/护甲模型规范.md)** —— 护甲数据必须满足的骨骼/枢轴/贴图规范
- **[使用说明.md](使用说明.md)** —— 载具数据 + datagen 生成器体系

常用命令：

```bash
node tools/geo_to_armor.mjs --all "<源目录>" "src/main/resources/assets/dragonrise_reforge/models/bedrock/armor"
python tools/make_armor_icons.py
node tools/gen_armor_set.mjs
./gradlew armorGeoCheck        # 或 armorGeoFix
```

## 安装教程

和卓越前线本体同理，请使用[卓越前线0.8.9](https://www.curseforge.com/minecraft/mc-mods/superb-warfare/files/7292685)

## 协议

本模组的原创代码、模型、贴图、动画、音效等采用[龙之崛起署名、非商用、相同方式共享许可协议 1.0](LICENSE)（`LicenseRef-DragonRise-BY-NC-SA-1.0`）。源码公开，**禁止商用**。

- 可以非商用游玩、修改和再分发，也可以单独改编和分享原创资源。私下修改无须发布。
- 再分发时须注明项目名称和[来源](https://gitee.com/ly01lin/Dragon_Rise)，保留作者署名、版权及许可声明，附上协议全文。修改版须标明修改者、日期和主要改动，并沿用同一协议。
- 分发 JAR 时须免费提供对应版本的完整源码、构建脚本和必要说明，或提供有效的下载链接。
- 不得出售模组或素材，也不得将其用于收费整合包、收费服务器等商业项目。

第三方内容按各自许可处理，详见[第三方和历史许可声明](THIRD_PARTY_NOTICES.md)。旧版已授予的权利不受本次变更影响。

## 相关链接

QQ群: 828262126

[CurseForge](https://www.curseforge.com/minecraft/mc-mods/sbw-drr)

[Gitee](https://gitee.com/ly01lin/Dragon_Rise)

[Discord](https://discord.gg/zSEfkjwx6U)
