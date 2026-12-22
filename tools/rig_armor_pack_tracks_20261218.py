#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""为 2026-12-18 装甲包生成可跑履带。

读取 datagen 后的根目录 geo（静态 trackL/trackR 大网格），把每条履带按
每节履带板拆成 trackMov{side}{i} / trackRot{side}{i} 骨骼，写入 runtime/，
并输出 tracks/{id}.json。Granby 变体写入 runtime/challenger_1_mk3_granby.geo.json，
与标准型共享 tracks/challenger_1_mk3.json。

用法：python tools/rig_armor_pack_tracks_20261218.py
"""
from __future__ import annotations

import copy
import json
import math
from pathlib import Path

import numpy as np

ROOT = Path(__file__).resolve().parent.parent
DRI = ROOT / "src/main/resources/assets/dragonrise_reforge"
VEH_DIR = DRI / "models/bedrock/vehicle"
RUNTIME_DIR = VEH_DIR / "runtime"
TRACKS_DIR = DRI / "tracks"

TARGETS = [
    ("m109g", "m109g"),
    ("challenger_1_mk3", "challenger_1_mk3"),
    ("chieftain_mk10", "chieftain_mk10"),
    ("amx_30b", "amx_30b"),
    ("leopard_1", "leopard_1"),
    ("m48ga2_448_edge", "m48ga2_448_edge"),
    ("challenger_1_mk3_granby", "challenger_1_mk3"),  # 变体：共享标准型 tracks json
]


def read_json(p: Path):
    return json.loads(p.read_text(encoding="utf-8-sig"))


def write_text(p: Path, text: str):
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(text, encoding="utf-8")


def r5(v):
    return round(float(v), 5)


def detect_chunks(V: np.ndarray, P: np.ndarray):
    """返回 (每板顶点数, 每板面数, 板数)。"""
    nverts = len(V)
    nfaces = len(P)
    for cs, fpg in ((24, 15), (8, 6)):
        if nverts % cs == 0 and nfaces % (nverts // cs) == 0:
            groups = nverts // cs
            if nfaces // groups == fpg:
                ok = True
                for j in range(groups):
                    block = P[j * fpg:(j + 1) * fpg, :, 0]
                    if block.min() < j * cs or block.max() >= (j + 1) * cs:
                        ok = False
                        break
                if ok:
                    return cs, fpg, groups
    raise RuntimeError(f"无法识别履带板分块: verts={nverts}, faces={nfaces}")


def plate_mesh(V, P, normals, uvs, j, cs, fpg):
    """把第 j 节履带板拆成独立 poly_mesh，顶点保持绝对模型坐标。"""
    start = j * cs
    block = P[j * fpg:(j + 1) * fpg]
    pos_map = {}
    nrm_map = {} if normals is not None else None
    uv_map = {}
    new_pos = []
    new_nrm = []
    new_uv = []
    new_polys = []
    for face in block:
        ring = []
        for vi, ni, ui in face:
            vi, ni, ui = int(vi), int(ni), int(ui)
            if vi not in pos_map:
                pos_map[vi] = len(new_pos)
                new_pos.append([round(float(x), 6) for x in V[vi]])
            if normals is not None and ni not in nrm_map:
                nrm_map[ni] = len(new_nrm)
                new_nrm.append([round(float(x), 6) for x in normals[ni]])
            if ui not in uv_map:
                uv_map[ui] = len(new_uv)
                new_uv.append([round(float(x), 8) for x in uvs[ui]])
            ring.append([pos_map[vi], nrm_map[ni] if normals is not None else ni, uv_map[ui]])
        new_polys.append(ring)
    pm = {
        "normalized_uvs": True,
        "positions": new_pos,
        "uvs": new_uv,
        "polys": new_polys,
    }
    if normals is not None:
        pm["normals"] = new_nrm
    return pm, start, cs


def rig_track(bone, side, ident, profile_name, links_out):
    pm = bone["poly_mesh"]
    V = np.asarray(pm["positions"], dtype=float)
    P = np.asarray(pm["polys"], dtype=int)
    normals = np.asarray(pm["normals"], dtype=float) if "normals" in pm else None
    uvs = np.asarray(pm["uvs"], dtype=float)
    cs, fpg, groups = detect_chunks(V, P)

    centers = []
    meshes = []
    for j in range(groups):
        mesh, start, _ = plate_mesh(V, P, normals, uvs, j, cs, fpg)
        meshes.append(mesh)
        used = np.unique(P[j * fpg:(j + 1) * fpg, :, 0])
        centers.append(V[used].mean(axis=0))
    c = np.asarray(centers, dtype=float)

    # 闭合中心线（按履带板顺序）；切线取前后板中心差
    pts = []
    for j in range(groups):
        prev = c[(j - 1) % groups]
        nxt = c[(j + 1) % groups]
        dy = float(nxt[1] - prev[1])
        dz = float(nxt[2] - prev[2])
        ang = math.degrees(math.atan2(-dy, dz))
        pts.append([r5(c[j][1]), r5(c[j][2]), round(ang, 4)])
    length = float(np.sum(np.linalg.norm(np.diff(np.vstack([c, c[:1]]), axis=0), axis=1)))
    pts.append(copy.deepcopy(pts[0]))

    new_bones = []
    for j in range(groups):
        pivot = [r5(x) for x in c[j]]
        ang = pts[j][2]
        mov = f"trackMov{side}{j}"
        rot = f"trackRot{side}{j}"
        new_bones.append({"name": mov, "parent": profile_name, "pivot": pivot})
        new_bones.append({
            "name": rot,
            "parent": mov,
            "pivot": pivot,
            "rotation": [round(-ang, 4), 0, 0],
            "poly_mesh": meshes[j],
        })
    links_out.append({
        "side": side,
        "first": 0,
        "links": groups,
        "length": round(length, 5),
        "radius": 6.0,
        "points": pts,
    })
    return new_bones, groups, length


def rig_model(ident: str, profile_id: str):
    root_geo = VEH_DIR / f"{ident}.geo.json"
    doc = read_json(root_geo)
    geom = doc["minecraft:geometry"][0]
    bones = geom["bones"]
    by = {b["name"]: b for b in bones}
    for needed in ("trackL", "trackR", "runningGear"):
        if needed not in by:
            raise RuntimeError(f"{ident}: 缺少骨骼 {needed}")

    profile_name = f"trackProfile_{ident}"
    links_out = []
    all_links = []
    summary = []
    for side in ("L", "R"):
        bname = "track" + side
        links, count, length = rig_track(by[bname], side, ident, profile_name, links_out)
        all_links.extend(links)
        summary.append((side, count, length))

    kept = [b for b in bones if b["name"] not in ("trackL", "trackR") and b["name"] != profile_name
            and not b["name"].startswith("trackMov") and not b["name"].startswith("trackRot")]
    kept.append({"name": profile_name, "parent": "runningGear", "pivot": [0, 0, 0]})
    kept.extend(all_links)
    geom["bones"] = kept

    names = [b["name"] for b in kept]
    assert len(names) == len(set(names)), f"{ident}: 履带骨骼重名"
    assert {lo["side"] for lo in links_out} == {"L", "R"}

    runtime_path = RUNTIME_DIR / f"{ident}.geo.json"
    out_text = json.dumps(doc, ensure_ascii=False, separators=(",", ":")) + "\n"
    write_text(runtime_path, out_text)

    profile = {
        "model": f"dragonrise_reforge:models/bedrock/vehicle/runtime/{ident}.geo.json",
        "loops": links_out,
    }
    if ident == profile_id:
        write_text(TRACKS_DIR / f"{ident}.json",
                   json.dumps(profile, ensure_ascii=False, separators=(",", ":")) + "\n")
    print(f"rig {ident}: " + ", ".join(f"{s} {n} plates / {l:.2f}px" for s, n, l in summary))


def main():
    for ident, profile_id in TARGETS:
        rig_model(ident, profile_id)
    print("track rig done")


if __name__ == "__main__":
    main()
