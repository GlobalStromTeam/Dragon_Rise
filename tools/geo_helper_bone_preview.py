#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""把候选辅助骨骼（OBB 盒/座位/炮口点/接地点）叠加渲染到模型上做目视校验。
用法: py tmp_box_view.py <geo.json> <tex.png> <side|top|front> <out.png> <boxes.json> [px] [boost]
boxes.json: [{"name":"CollisionObb","kind":"box","center":[x,y,z],"size":[x,y,z]},
             {"name":"SeatsPos1","kind":"point","center":[x,y,z]}]
坐标单位=模型像素（16=1格）。
"""
import json
import os
import sys
import numpy as np
from PIL import Image, ImageDraw

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import vehicle_icon_render as v  # noqa: E402

PALETTE = [(255, 0, 0), (0, 120, 255), (0, 170, 0), (255, 140, 0), (170, 0, 200),
           (0, 180, 180), (255, 0, 180), (120, 90, 0), (0, 0, 0), (90, 90, 255),
           (200, 200, 0), (0, 90, 0), (150, 60, 60), (60, 150, 150), (90, 0, 90),
           (255, 90, 90), (0, 0, 160), (120, 200, 60), (200, 120, 60), (60, 60, 60)]


def collect(model, tex, boost):
    cache, out = {}, []
    tw, th = model.texture_width, model.texture_height
    arr = np.asarray(tex, dtype=np.float32)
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
                    continue
                out.append((pos[:3], tuple(int(c) for c in np.clip(col[:3] * boost, 0, 255))))
    return out


def cube_edges(center, size):
    c = np.array(center, dtype=float)
    h = np.array(size, dtype=float) / 2.0
    signs = []
    for i in (-1, 1):
        for j in (-1, 1):
            for k in (-1, 1):
                signs.append([i, j, k])
    corners = [c + h * np.array(s) for s in signs]
    edges = []
    for a in range(8):
        for b in range(a + 1, 8):
            if sum(1 for t in range(3) if signs[a][t] != signs[b][t]) == 1:
                edges.append((corners[a], corners[b]))
    return edges


def main():
    geo, tex, view, out, boxes_path = sys.argv[1:6]
    px = int(sys.argv[6]) if len(sys.argv) > 6 else 1200
    boost = float(sys.argv[7]) if len(sys.argv) > 7 else 1.0
    boxes = json.load(open(boxes_path, encoding="utf-8"))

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
    scale = (px - 20) / max(span[0], span[1] * 2)
    w, h = int(span[0] * scale) + 20, int(span[1] * scale) + 20
    img_out = Image.new("RGBA", (w, h), (245, 245, 250, 255))
    dr = ImageDraw.Draw(img_out)
    for tri, col in sorted(tris, key=lambda t: depth(t[0])):
        p = proj(tri)
        xy = [((p[i][0] - plo[0]) * scale + 10, (p[i][1] - plo[1]) * scale + 10) for i in range(3)]
        dr.polygon(xy, fill=col + (255,))

    def to_px(p):
        pr = proj(np.array(p, dtype=float))
        return ((pr[0] - plo[0]) * scale + 10, (pr[1] - plo[1]) * scale + 10)

    for i, b in enumerate(boxes):
        col = PALETTE[i % len(PALETTE)]
        if b.get("kind", "box") == "box":
            for (a, c) in cube_edges(b["center"], b["size"]):
                dr.line([to_px(a), to_px(c)], fill=col + (255,), width=2)
        else:
            x, y = to_px(b["center"])
            dr.line([(x - 5, y), (x + 5, y)], fill=col + (255,), width=3)
            dr.line([(x, y - 5), (x, y + 5)], fill=col + (255,), width=3)

    img_out.save(out)
    print("写出", out, img_out.size, "scale=%.2f" % scale)
    print("参考刻度:")
    for axis, label in ((0, "水平"), (1, "垂直")):
        vals = []
        for u in range(int(np.floor(plo[axis] / 16.0)) * 16, int(phi[axis]) + 16, 16):
            vals.append("%d=%d" % (u, int((u - plo[axis]) * scale + 10)))
        print(" ", label, " ".join(vals))


if __name__ == "__main__":
    main()
