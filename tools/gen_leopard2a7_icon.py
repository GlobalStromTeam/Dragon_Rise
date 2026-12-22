#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""leopard2a7 的两张图标：128 集装箱图 + 512×128 击杀横幅（贴德国旗）。

横幅的阵营旗沿用本项目既有做法——直接从同阵营（德国）载具的图标里裁一块贴到右下角，
不重画。这里参考图用 leopard2a4_icon.png。

用法：python tools/gen_leopard2a7_icon.py
"""
import os
import sys

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import make_vehicle_icons as mk  # noqa: E402
from PIL import Image  # noqa: E402

GUI = os.path.join(REPO, "src", "main", "resources", "assets", "dragonrise_reforge", "textures", "vehicle_icon")
CONTAINER = os.path.join(REPO, "src", "main", "resources", "assets", "superbwarfare", "textures", "vehicle_icon", "container")

FLAG_SOURCE = os.path.join(GUI, "leopard2a4_icon.png")
FLAG_BOX = (373, 84, 456, 127)      # leopard2a4_icon.png 里德国国旗（黑红金）的像素范围


def main():
    vehicle_id = "leopard2a7"
    geo = os.path.join(mk.VEHICLE_MODELS, vehicle_id + ".geo.json")
    tex = os.path.join(mk.VEHICLE_TEX, vehicle_id + ".png")
    for p in (geo, tex):
        if not os.path.exists(p):
            raise SystemExit("缺少文件: " + p)

    os.makedirs(CONTAINER, exist_ok=True)
    os.makedirs(GUI, exist_ok=True)

    container_path = os.path.join(CONTAINER, vehicle_id + ".png")
    mk.v.render_icon(geo, tex, container_path, size=128, fill=0.85,
                     yaw=mk.CONTAINER_YAW, pitch=mk.CONTAINER_PITCH,
                     ss=mk.CONTAINER_SUPERSAMPLE, near_smaller=False)
    print("集装箱图标 ->", os.path.relpath(container_path, REPO))

    banner_path = os.path.join(GUI, vehicle_id + "_icon.png")
    mk.make_banner(geo, tex, banner_path, flag=False)
    banner = Image.open(banner_path).convert("RGBA")
    if os.path.exists(FLAG_SOURCE):
        flag = Image.open(FLAG_SOURCE).convert("RGBA").crop(FLAG_BOX)
        banner.alpha_composite(flag, (FLAG_BOX[0], FLAG_BOX[1]))
        banner.save(banner_path)
        print("贴德国旗 ->", os.path.relpath(banner_path, REPO))
    else:
        print("!! 找不到参考图标，横幅未贴旗:", FLAG_SOURCE)


if __name__ == "__main__":
    main()
