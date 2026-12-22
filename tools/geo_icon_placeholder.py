#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""生成载具图标占位图（透明背景）。
用法: py tmp_icon_placeholder.py <geo.json> <tex.png> <out.png> <W> <H> [view] [boost]
view: side(默认) / top / front
"""
import os
import sys
import numpy as np
from PIL import Image, ImageDraw

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import vehicle_icon_render as v  # noqa: E402


def collect(model, tex, boost):
    cache, out = {}, []
    tw, th = model.texture_width, model.texture_height
    arr = np.asarray(tex, dtype=np.float32)
    for bone in model.bone_list:
        # 跳过辅助骨骼（名字含 obb / Build），它们只是线框标记
        if "obb" in bone.name.lower() or bone.name == "Build":
            continue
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
                    continue
                out.append((pos[:3], tuple(int(c) for c in np.clip(col[:3] * boost, 0, 255))))
    return out


def main():
    geo, tex, out, W, H = sys.argv[1:6]
    view = sys.argv[6] if len(sys.argv) > 6 else "side"
    boost = float(sys.argv[7]) if len(sys.argv) > 7 else 1.0
    W, H = int(W), int(H)

    model = v.Model(geo)
    img = Image.open(tex).convert("RGBA")
    model.texture_width, model.texture_height = img.size
    tris = collect(model, img, boost)

    if view == "side":
        proj = lambda p: np.stack([-np.asarray(p)[..., 2], -np.asarray(p)[..., 1]], axis=-1)
        depth = lambda t: t[:, 0].mean()
    elif view == "top":
        proj = lambda p: np.stack([np.asarray(p)[..., 0], np.asarray(p)[..., 2]], axis=-1)
        depth = lambda t: -t[:, 1].mean()
    else:
        proj = lambda p: np.stack([np.asarray(p)[..., 0], -np.asarray(p)[..., 1]], axis=-1)
        depth = lambda t: t[:, 2].mean()

    pts = np.concatenate([t[0] for t in tris], axis=0)
    pa = proj(pts)
    plo, phi = pa.min(axis=0), pa.max(axis=0)
    span = phi - plo
    scale = min((W - 8) / span[0], (H - 8) / span[1])
    canvas = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    draw = ImageDraw.Draw(canvas)
    offx = (W - span[0] * scale) / 2
    offy = (H - span[1] * scale) / 2
    for tri, col in sorted(tris, key=lambda t: depth(t[0])):
        p = proj(tri)
        xy = [((p[i][0] - plo[0]) * scale + offx, (p[i][1] - plo[1]) * scale + offy) for i in range(3)]
        draw.polygon(xy, fill=col + (255,))
    canvas.save(out)
    print("写出", out, canvas.size, "scale=%.3f" % scale, "模型占位", int(span[0] * scale), "x", int(span[1] * scale))


if __name__ == "__main__":
    main()
