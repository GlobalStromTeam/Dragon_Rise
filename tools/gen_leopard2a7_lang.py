# -*- coding: utf-8 -*-
"""leopard2a7 的 lang 键注入（幂等，按锚点行插入，不重排整个文件）。"""
import io
import os
import sys

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
LANG = os.path.join(REPO, "src", "main", "resources", "assets", "dragonrise_reforge", "lang")

INFO_ZH = ("豹2A7 主战坦克，德国克劳斯-玛菲·威格曼（KMW）在豹2A6 基础上发展的最新改进型。"
           "换装莱茵金属 Rh-120 L/55 120毫米滑膛炮，配 DM63/DM73 尾翼稳定脱壳穿甲弹与 DM11 可编程多用途弹，"
           "初速与穿深较 L/44 明显提升；炮塔采用模块化 AMAP 复合装甲，车体增设防雷底板与减震座椅，"
           "正面防护和抗简易爆炸装置能力大幅增强。动力为 MTU MB 873 Ka-501 1500马力柴油机配 RENK HSWL 354 变速箱，"
           "公路最高时速 72 公里、倒车 31 公里，战斗全重约 67.5 吨。"
           "车顶装 FLW 200 遥控武器站（12.7毫米 M2HB），同轴 7.62毫米 MG3，烟幕发射器 16 管；"
           "2A7A1 进一步加装 Trophy 主动防护系统。首批于 2014 年交付德国联邦国防军。")

INFO_EN = ("Leopard 2A7 main battle tank, the latest upgrade developed by Krauss-Maffei Wegmann on the Leopard 2A6. "
           "It mounts the Rheinmetall Rh-120 L/55 120mm smoothbore gun firing DM63/DM73 APFSDS and the DM11 "
           "programmable multi-purpose round, giving noticeably higher muzzle velocity and penetration than the L/44. "
           "The turret uses modular AMAP composite armour while the hull adds a mine-protection floor and shock-absorbing "
           "seats, greatly improving frontal protection and resistance to improvised explosive devices. "
           "Power comes from an MTU MB 873 Ka-501 1500 hp diesel paired with a RENK HSWL 354 transmission, "
           "for 72 km/h on road and 31 km/h in reverse at a combat weight of about 67.5 tonnes. "
           "A FLW 200 remote weapon station with a 12.7mm M2HB sits on the roof alongside a coaxial 7.62mm MG3 and "
           "16 smoke-grenade tubes; the 2A7A1 adds the Trophy active protection system. "
           "The first vehicles were handed over to the German Bundeswehr in 2014.")

ENTRIES = {
    "zh_cn.json": [
        ('"dragonrise_reforge:DM12"', '"dragonrise_reforge:DM11": "DM11 可编程多用途弹",'),
        ('"dragonrise_reforge:DM33"', '"dragonrise_reforge:DM63": "DM63 尾翼稳定脱壳穿甲弹",'),
        ('"entity.dragonrise_reforge.leopard2a4"', '"entity.dragonrise_reforge.leopard2a7": "豹2A7 主战坦克",'),
        ('"info.dragonrise_reforge.leopard2a4"',
         '"info.dragonrise_reforge.leopard2a7": "%s",' % INFO_ZH),
    ],
    "en_us.json": [
        ('"dragonrise_reforge:DM12"', '"dragonrise_reforge:DM11": "120mm DM11 Programmable Multi-Purpose Shell",'),
        ('"dragonrise_reforge:DM33"', '"dragonrise_reforge:DM63": "120mm DM63 APFSDS",'),
        ('"entity.dragonrise_reforge.leopard2a4"', '"entity.dragonrise_reforge.leopard2a7": "Leopard 2A7 Main Battle Tank",'),
        ('"info.dragonrise_reforge.leopard2a4"',
         '"info.dragonrise_reforge.leopard2a7": "%s",' % INFO_EN),
    ],
}


def main():
    for name, items in ENTRIES.items():
        path = os.path.join(LANG, name)
        with io.open(path, encoding="utf-8", newline="") as fp:
            text = fp.read()
        eol = "\r\n" if "\r\n" in text else "\n"
        lines = text.split(eol)
        added, filled = [], []
        for anchor, newline in items:
            # 键本身含冒号（如 "dragonrise_reforge:DM63"），不能按 ':' 切
            key = newline[:newline.index('":') + 1]
            existing = next((i for i, ln in enumerate(lines) if key in ln), None)
            if existing is not None:
                # datagen 语言生成器会先插入空值键，这里把它填上
                if lines[existing].rstrip().rstrip(",").endswith(": \"\"") or ": \"\"" in lines[existing]:
                    indent = lines[existing][:len(lines[existing]) - len(lines[existing].lstrip())]
                    lines[existing] = indent + newline
                    filled.append(key)
                continue
            idx = next((i for i, ln in enumerate(lines) if anchor in ln), None)
            if idx is None:
                print("!! %s 未找到锚点 %s" % (name, anchor))
                continue
            indent = lines[idx][:len(lines[idx]) - len(lines[idx].lstrip())]
            lines.insert(idx + 1, indent + newline)
            added.append(key)
        with io.open(path, "w", encoding="utf-8", newline="") as fp:
            fp.write(eol.join(lines))
        print("%s: 新增 %s / 填空 %s" % (name, added or "无", filled or "无"))


if __name__ == "__main__":
    main()
