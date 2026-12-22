#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""把 Blockbench free-format（box_uv=false、纯 cube）转换为 Bedrock geometry 1.12。

坐标换算（与项目内 Blockbench <-> Bedrock 约定一致）：
  pivot / cube origin: X 取反，Y/Z 保持
  cube rotation:       [-rx, -ry, rz]
  face uv:             [[u1,v1], [u2-u1, v2-v1]]（允许负宽高保留镜像）

用法：python tools/bbmodel_cubes_to_geo.py SRC.bbmodel DST.geo.json [geometry_id]
"""
from __future__ import annotations

import json
import sys
from pathlib import Path

FACES = ("north", "south", "east", "west", "up", "down")


def flip(v):
    return [-float(v[0]), float(v[1]), float(v[2])]


def convert(src_path: Path, dst_path: Path, identifier: str | None = None):
    bb = json.loads(src_path.read_text(encoding="utf-8-sig"))
    res = bb.get("resolution", {"width": 512, "height": 512})
    tw, th = int(res.get("width", 512)), int(res.get("height", 512))
    groups = {g["uuid"]: g for g in bb.get("groups", [])}
    elements = {e["uuid"]: e for e in bb.get("elements", [])}

    # 每个 element 归属的直接 group；outliner 决定 group 层级与顺序
    owner = {}
    ordered_groups = []  # (name, parent_name, group_dict)

    def walk(node, parent_name):
        if isinstance(node, str):
            eid = node
            if eid in elements:
                owner[eid] = parent_name
            return
        gid = node.get("uuid")
        g = groups.get(gid)
        if g is None:
            return
        name = g["name"]
        ordered_groups.append((name, parent_name, g))
        for child in node.get("children", []):
            walk(child, name)

    for node in bb.get("outliner", []):
        walk(node, "root")

    # root 骨骼
    bones = [{"name": "root", "pivot": [0.0, 0.0, 0.0]}]
    bone_by_name = {"root": bones[0]}
    for name, parent, g in ordered_groups:
        b = {
            "name": name,
            "parent": parent,
            "pivot": [round(x, 6) for x in flip(g.get("origin", [0, 0, 0]))],
        }
        rot = g.get("rotation") or [0, 0, 0]
        if any(abs(float(x)) > 1e-9 for x in rot):
            b["rotation"] = [round(-float(rot[0]), 6), round(-float(rot[1]), 6), round(float(rot[2]), 6)]
        bones.append(b)
        bone_by_name[name] = b

    def parent_chain(name):
        out = []
        cur = name
        while cur and cur != "root" and cur in bone_by_name:
            out.append(cur)
            cur = bone_by_name[cur].get("parent")
        return out

    # element 计算世界包围盒用（仅统计尺寸，供 visible_bounds）
    all_x, all_y, all_z = [], [], []
    for e in bb.get("elements", []):
        if e.get("type", "cube") != "cube" or not e.get("export", True) or not e.get("visibility", True):
            continue
        owner_name = owner.get(e["uuid"], "root")
        # 归属到 root 的 element 挂在 root 骨骼；归属 group 的挂到该 group 骨骼（若 group 未出现在 outliner 则回退 root）
        target = owner_name if owner_name in bone_by_name else "root"
        x1, x2 = sorted((float(e["from"][0]), float(e["to"][0])))
        y1, y2 = sorted((float(e["from"][1]), float(e["to"][1])))
        z1, z2 = sorted((float(e["from"][2]), float(e["to"][2])))
        origin = [-x2, y1, z1]
        size = [x2 - x1, y2 - y1, z2 - z1]
        cube = {
            "origin": [round(v, 6) for v in origin],
            "size": [round(v, 6) for v in size],
        }
        inflate = e.get("inflate")
        if inflate:
            cube["inflate"] = round(float(inflate), 6)
        if e.get("origin") is not None:
            cube["pivot"] = [round(v, 6) for v in flip(e["origin"])]
        rot = e.get("rotation") or [0, 0, 0]
        if any(abs(float(v)) > 1e-9 for v in rot):
            cube["rotation"] = [round(-float(rot[0]), 6), round(-float(rot[1]), 6), round(float(rot[2]), 6)]
        if e.get("shade") is False:
            cube["shade"] = False

        uv = {}
        faces = e.get("faces", {})
        for d in FACES:
            f = faces.get(d)
            if not f or f.get("texture") is None:
                continue
            vals = f.get("uv")
            if not vals or len(vals) != 4:
                continue
            u1, v1, u2, v2 = [float(v) for v in vals]
            face = {
                "uv": [round(u1, 4), round(v1, 4)],
                "uv_size": [round(u2 - u1, 4), round(v2 - v1, 4)],
            }
            rot_face = f.get("rotation")
            if rot_face:
                face["rotation"] = int(rot_face)
            uv[d] = face
        if uv:
            cube["uv"] = uv
        bone_by_name[target].setdefault("cubes", []).append(cube)
        all_x.extend((origin[0], origin[0] + size[0]))
        all_y.extend((origin[1], origin[1] + size[1]))
        all_z.extend((origin[2], origin[2] + size[2]))

    if identifier is None:
        identifier = f"geometry.{src_path.parent.name}"
    if not identifier.startswith("geometry."):
        identifier = "geometry." + identifier
    span_z = (max(all_z) - min(all_z)) / 16.0 if all_z else 4.0

    out = {
        "format_version": "1.12.0",
        "minecraft:geometry": [{
            "description": {
                "identifier": identifier,
                "texture_width": tw,
                "texture_height": th,
                "visible_bounds_width": 12,
                "visible_bounds_height": 8,
                "visible_bounds_offset": [0, 2.5, 0],
            },
            "bones": bones,
        }],
    }
    dst_path.parent.mkdir(parents=True, exist_ok=True)
    dst_path.write_text(json.dumps(out, ensure_ascii=False, separators=(",", ":")) + "\n", encoding="utf-8")
    cubes = sum(len(b.get("cubes", [])) for b in bones)
    print(f"{src_path.name} -> {dst_path.name}: bones={len(bones)} cubes={cubes} sizeZ={span_z:.2f}")


if __name__ == "__main__":
    if len(sys.argv) < 3:
        raise SystemExit("usage: bbmodel_cubes_to_geo.py SRC.bbmodel DST.geo.json [geometry_id]")
    convert(Path(sys.argv[1]), Path(sys.argv[2]), sys.argv[3] if len(sys.argv) > 3 else None)
