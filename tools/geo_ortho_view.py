#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""按骨骼着色的正交视图（侧/顶/前），用于核对模型结构与 OBB 摆位。
用法: py tmp_ortho_view.py <geo.json> <side|top|front> <out.png> [px]
"""
import os
import sys
import numpy as np
from PIL import Image, ImageDraw

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import vehicle_icon_render as v  # noqa: E402

# 骨骼配色（按名字关键词匹配，先匹配先得）
COLORS = [
    (("turret_1",), (255, 120, 0)),
    (("turret",), (230, 60, 60)),
    (("barrel",), (255, 230, 60)),
    (("body",), (90, 170, 90)),
    (("bone3",), (90, 120, 220)),
    (("bone4",), (140, 90, 200)),
    (("bone25",), (60, 200, 200)),
    (("wheel",), (40, 40, 40)),
    (("track", "Wheel"), (120, 120, 60)),
    (("base",), (200, 200, 200)),
    (("root",), (160, 160, 160)),
]


def color_of(name):
    low = name.lower()
    for keys, col in COLORS:
        for k in keys:
            if k.lower() in low:
                return col
    return (255, 0, 255)


def collect(model):
    """返回 [(tris, bone_name)]，tris 为世界空间三角形。"""
    cache = {}
    out = []
    tw, th = model.texture_width, model.texture_height
    for bone in model.bone_list:
        m = model.bone_matrix(bone.name, cache)
        for cube in bone.cubes:
            for t in v.cube_to_tris(cube, m, tw, th):
                pos = np.asarray(t[0], dtype=float)
                if pos.ndim == 1:
                    pos = pos.reshape(-1, 3)
                if pos.shape[0] >= 3:
                    out.append((pos[:3], bone.name))
    return out


def render(model, tris, view, out_path, px=1100):
    pts = np.concatenate([np.asarray(t[0], dtype=float).reshape(-1, 3) for t in tris], axis=0)
    lo, hi = pts.min(axis=0), pts.max(axis=0)

    if view == "side":      # 从 +X 看，水平=Z(前在左)，垂直=Y
        def proj(p):
            return np.stack([-p[:, 2], -p[:, 1]], axis=1)
        depth = lambda t: t[:, 0].mean()
    elif view == "top":     # 俯视，水平=X，垂直=Z(前在上)
        def proj(p):
            return np.stack([p[:, 0], p[:, 2]], axis=1)
        depth = lambda t: -t[:, 1].mean()
    else:                   # front: 从 -Z 看，水平=X，垂直=Y
        def proj(p):
            return np.stack([p[:, 0], -p[:, 1]], axis=1)
        depth = lambda t: t[:, 2].mean()

    proj_all = proj(pts)
    plo, phi = proj_all.min(axis=0), proj_all.max(axis=0)
    span = phi - plo
    scale = (px - 20) / max(span[0], span[1] * 2)
    w = int(span[0] * scale) + 20
    h = int(span[1] * scale) + 20
    img = Image.new("RGBA", (w, h), (255, 255, 255, 255))
    dr = ImageDraw.Draw(img)

    order = sorted(tris, key=lambda t: depth(t[0]))
    for tri, bone in order:
        p = proj(tri)
        xy = [((p[i][0] - plo[0]) * scale + 10, (p[i][1] - plo[1]) * scale + 10) for i in range(3)]
        dr.polygon(xy, fill=color_of(bone) + (255,))
    img.save(out_path)
    print("写出", out_path, img.size)
    print("投影范围(min/max, 模型单位):", np.round(plo, 1), np.round(phi, 1), " scale=%.2f" % scale)
    return plo, phi, scale


def main():
    path, view, out = sys.argv[1], sys.argv[2], sys.argv[3]
    px = int(sys.argv[4]) if len(sys.argv) > 4 else 1100
    model = v.Model(path)
    tris = collect(model)
    plo, phi, scale = render(model, tris, view, out, px)

    # 打印网格参考：把模型单位坐标换算到像素，便于读图定位
    print("\n参考：每 16 单位(=1 方块) 的刻度位置(像素)")
    for label, axis in (("水平", 0), ("垂直", 1)):
        vals = []
        start = int(np.floor(plo[axis] / 16.0)) * 16
        for u in range(start, int(phi[axis]) + 16, 16):
            vals.append("%d→%d" % (u, int((u - plo[axis]) * scale + 10)))
        print(" ", label, " ".join(vals))


if __name__ == "__main__":
    main()
