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

**禁止将本项目或其衍生作品的全部或部分移植到《我的世界》网易版（中国版）。** 此禁令同时适用于商用和非商用移植，包括自用、免费或已公开源码的移植。

其他非商用移植仍按[许可协议 1.2](LICENSE) 执行。本协议（`LicenseRef-DragonRise-BY-NC-SA-1.2`）适用于制作组及贡献者有权授权的原创代码、脚本、数据、模型、贴图、动画、音效等。网易版移植以外的商业使用须另行取得相关权利人的授权，即使免费下载，以直接或间接获利为目的的使用仍属商业使用。

### 什么时候必须公开源码？

- **完成移植时**，即使只供自己使用，也须免费向公众公开对应源码。将作品的全部或部分适配到其他平台、游戏版本、加载器或运行环境，并已能实现所移植的功能或呈现相应内容，就算完成移植。
- **向他人分发时**，无论是否移植、是否编译、是否完工，都须同时公开该版本的对应源码。只发给一个人也适用。

满足任一条件就须公开。普通私下修改只要没有完成移植，也没有分发，就无须公开。

### 如何公开和分发？

- **公开完整可修改源码。** 包括你自己新增和修改的代码、脚本、适配逻辑、配置、构建文件及必要说明。不能只给未包含你所作改动的上游源码。仅涉及非代码资源时，提供对应的可修改文件及相关脚本和说明即可。无须披露无关独立作品、密钥、凭据或无权公开的第三方源码。须说明必要依赖的版本和获取或配置方法。
- **提供免费公开链接。** 把对应版本的源码按本协议 1.2 版公开，任何人无需购买或审批即可获取。分发时在发布页或随附说明中标明链接。平台无法托管源码时可使用外部仓库或下载地址，无法设置超链接时列出可复制的完整网址。使用移植版或分发期间须保持源码公开可用。
- **署名并相同方式共享。** 分发时注明[龙之崛起（DragonRise:Reforge）及项目地址](https://gitee.com/ly01lin/Dragon_Rise)，保留作者署名、版权及许可声明，附上协议全文。修改版标明修改者、日期和主要改动，不得暗示原作者认可。衍生作品整体沿用 1.2 版，不得附加限制接收者行使协议权利的条款或技术措施。

第三方内容按各自许可处理，详见[第三方和历史许可声明](THIRD_PARTY_NOTICES.md)。此前依其他许可取得的权利和法定例外不受影响。

[协议 1.0 存档](LICENSES/DragonRise-1.0.txt)和[协议 1.1 存档](LICENSES/DragonRise-1.1.txt)仅供核对历史版本，不为新版内容另行授权。

## 相关链接

QQ群: 828262126

[CurseForge](https://www.curseforge.com/minecraft/mc-mods/sbw-drr)

[Gitee](https://gitee.com/ly01lin/Dragon_Rise)

[Discord](https://discord.gg/zSEfkjwx6U)
