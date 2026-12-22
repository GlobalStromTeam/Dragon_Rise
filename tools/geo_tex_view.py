#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""贴图着色正交视图：按三角形采样贴图颜色绘制（画家算法）。
用法: py tmp_tex_view.py <geo.json> <tex.png> <side|top|front> <out.png> [px]
"""
import os
import sys
import numpy as np
from PIL import Image, ImageDraw

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import vehicle_icon_render as v  # noqa: E402


def collect(model, tex):
    cache = {}
    tw, th = model.texture_width, model.texture_height
    arr = np.asarray(tex, dtype=np.float32)
    out = []
    for bone in model.bone_list:
        m = model.bone_matrix(bone.name, cache)
        for cube in bone.cubes:
            for pos, uv in v.cube_to_tris(cube, m, tw, th):
                pos = np.asarray(pos, dtype=float).reshape(-1, 3)
                if pos.shape[0] < 3:
                    continue
                uv = np.asarray(uv, dtype=float).reshape(-1, 2)
                cols = []
                for (u, vv) in uv[:3]:
                    x = int(min(max(u, 0.0), 0.999) * (arr.shape[1] - 1))
                    y = int(min(max(vv, 0.0), 0.999) * (arr.shape[0] - 1))
                    cols.append(arr[y, x])
                col = np.mean(cols, axis=0)
                if arr.shape[2] == 4 and col[3] < 32:
                    continue  # 透明面跳过
                boost = float(sys.argv[6]) if len(sys.argv) > 6 else 1.0
                col = np.clip(col[:3] * boost, 0, 255)
                out.append((pos[:3], tuple(int(c) for c in col)))
    return out


def render(tris, view, out_path, px=1100):
    pts = np.concatenate([t[0] for t in tris], axis=0)
    if view == "side":
        proj = lambda p: np.stack([-p[:, 2], -p[:, 1]], axis=1)
        depth = lambda t: t[:, 0].mean()
    elif view == "top":
        proj = lambda p: np.stack([p[:, 0], p[:, 2]], axis=1)
        depth = lambda t: -t[:, 1].mean()
    else:
        proj = lambda p: np.stack([p[:, 0], -p[:, 1]], axis=1)
        depth = lambda t: t[:, 2].mean()

    pa = proj(pts)
    plo, phi = pa.min(axis=0), pa.max(axis=0)
    span = phi - plo
    scale = (px - 20) / max(span[0], span[1] * 2)
    w, h = int(span[0] * scale) + 20, int(span[1] * scale) + 20
    img = Image.new("RGBA", (w, h), (245, 245, 250, 255))
    dr = ImageDraw.Draw(img)
    for tri, col in sorted(tris, key=lambda t: depth(t[0])):
        p = proj(tri)
        xy = [((p[i][0] - plo[0]) * scale + 10, (p[i][1] - plo[1]) * scale + 10) for i in range(3)]
        dr.polygon(xy, fill=col + (255,))
    img.save(out_path)
    print("写出", out_path, img.size, "scale=%.2f" % scale, "投影", np.round(plo, 1), np.round(phi, 1))
    for axis, label in ((0, "水平"), (1, "垂直")):
        vals = []
        for u in range(int(np.floor(plo[axis] / 16.0)) * 16, int(phi[axis]) + 16, 16):
            vals.append("%d=%d" % (u, int((u - plo[axis]) * scale + 10)))
        print(" ", label, " ".join(vals))


def main():
    geo, tex, view, out = sys.argv[1:5]
    px = int(sys.argv[5]) if len(sys.argv) > 5 else 1100
    model = v.Model(geo)
    img = Image.open(tex).convert("RGBA")
    model.texture_width, model.texture_height = img.size
    render(collect(model, img), view, out, px)


if __name__ == "__main__":
    main()
