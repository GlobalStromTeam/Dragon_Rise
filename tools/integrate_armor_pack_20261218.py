#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""2026-12-18 装甲包接入：luchs_a1 / m109g / challenger_1_mk3 / chieftain_mk10 /
amx_30b / leopard_1 / m48ga2_448_edge。

prepare:
  - 复制/整理 7 台车的 geo 与贴图；
  - 修正轮组命名（适配 SBW 的 wheel[LR].* / *Turn）；
  - 把车顶机枪改成可旋转的 passengerWeaponStationYaw/Pitch；
  - 补 Obb/Build/OBB 盒、SeatsPos/SeatsCameraPos、TerrainCompatPos 锚点；
  - 写完整载具数据、武器数据、资产回退配置、涂装、配方。
finalize:
  - 补中英文语言键；校验数据/模型/贴图/配方/涂装。
rig:
  - 交给 rig_armor_pack_tracks_20261218.py（datagen 之后再跑）。

用法：
  python tools/integrate_armor_pack_20261218.py prepare
  python tools/integrate_armor_pack_20261218.py finalize
"""
from __future__ import annotations

import copy
import json
import math
import shutil
import sys
from pathlib import Path

import numpy as np

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "src/main/resources/assets"
DRI = ASSETS / "dragonrise_reforge"
SBW_ASSETS = ASSETS / "superbwarfare"
VEH_DIR = DRI / "models/bedrock/vehicle"
RUNTIME_DIR = VEH_DIR / "runtime"
TEX_DIR = DRI / "textures/entity"
DATA_VEH = ROOT / "src/main/resources/data/dragonrise_reforge/sbw/vehicles"
DATA_SKINS = ROOT / "src/main/resources/data/dragonrise_reforge/sbw/vehicle_skins"
RECIPES = ROOT / "src/main/resources/data/dragonrise_reforge/recipes"
LANG_DIR = DRI / "lang"
ART = ROOT / "art"
META_PATH = ROOT / "build/_armor_pack_20261218/meta.json"

DUMMY_UV = {
    "north": {"uv": [477, 510], "uv_size": [-2, 2]},
    "east": {"uv": [477, 510], "uv_size": [27, 2]},
    "south": {"uv": [477, 510], "uv_size": [-2, 2]},
    "west": {"uv": [477, 510], "uv_size": [-2, 2]},
    "up": {"uv": [475, 512], "uv_size": [2, -2]},
    "down": {"uv": [475, 512], "uv_size": [2, -2]},
}

# 涂装里的车顶机枪：yaw/pitch 允许用同一个骨骼（单网格机枪），
# orig_parents 用于重复执行脚本时先把骨骼恢复回原状。
PACKS = [
    {
        "id": "luchs_a1",
        "tracked": False,
        "container": "gm_land.png",
        "art_geo": ART / "luchs_a1" / "Luchs_A1.bbmodel",  # 仅说明来源；源 geo 已在 VEH_DIR
        "source_geo": VEH_DIR / "luchs_a1.geo.json",
        "source_tex": TEX_DIR / "luchs_a1.png",
        "pws": {
            "yaw": "mg3_mount",
            "pitch": "mg3",
            "orig_parents": {"mg3_mount": "turret", "mg3": "mg3_mount"},
        },
        "muzzle_bone": "barrel",
        "roof_muzzle_bone": "mg3",
        "turret_weapons": ["Cannon", "MachineGun"],
        "pws_pitch": [-10, 60],
        "thermal": False,
    },
    {
        "id": "m109g",
        "tracked": True,
        "container": "gm_land.png",
        "source_geo": VEH_DIR / "m109g.geo.json",
        "source_tex": TEX_DIR / "m109g.png",
        "pws": {
            "yaw": "roofMG",
            "pitch": "roofMG",
            "orig_parents": {"roofMG": "cupola"},
        },
        "muzzle_bone": "barrel",
        "roof_muzzle_bone": "roofMG",
        "turret_weapons": ["Cannon"],
        "pws_pitch": [-8, 65],
        "thermal": False,
    },
    {
        "id": "challenger_1_mk3",
        "tracked": True,
        "container": "uk_land.png",
        "source_geo": VEH_DIR / "challenger_1_mk3.geo.json",
        "source_tex": TEX_DIR / "challenger_1_mk3.png",
        "pws": {
            "yaw": "roofMG",
            "pitch": "roofMG",
            "orig_parents": {"roofMG": "cupola"},
        },
        "muzzle_bone": "barrel",
        "roof_muzzle_bone": "roofMG",
        "turret_weapons": ["Cannon", "MachineGun"],
        "pws_pitch": [-8, 60],
        "thermal": True,
    },
    {
        "id": "chieftain_mk10",
        "tracked": True,
        "container": "uk_land.png",
        "source_geo": VEH_DIR / "chieftain_mk10.geo.json",
        "source_tex": TEX_DIR / "chieftain_mk10.png",
        "pws": {
            "yaw": "roofMG",
            "pitch": "roofMG",
            "orig_parents": {"roofMG": "cupola"},
        },
        "muzzle_bone": "barrel",
        "roof_muzzle_bone": "roofMG",
        "turret_weapons": ["Cannon", "MachineGun"],
        "pws_pitch": [-8, 60],
        "thermal": False,
    },
    {
        "id": "amx_30b",
        "tracked": True,
        "container": "fr_land.png",
        "source_geo": VEH_DIR / "amx_30b.geo.json",
        "source_tex": TEX_DIR / "amx_30b.png",
        "pws": {
            "yaw": "roofMG",
            "pitch": "roofMG",
            "orig_parents": {"roofMG": "cupola"},
        },
        "muzzle_bone": "barrel",
        "roof_muzzle_bone": "roofMG",
        "turret_weapons": ["Cannon", "MachineGun"],
        "pws_pitch": [-8, 60],
        "thermal": False,
    },
    {
        "id": "leopard_1",
        "tracked": True,
        "container": "gm_land.png",
        "source_geo": VEH_DIR / "leopard_1.geo.json",
        "source_tex": TEX_DIR / "leopard_1.png",
        "pws": {
            "yaw": "roofMG",
            "pitch": "roofMG",
            "orig_parents": {"roofMG": "turret"},
        },
        "muzzle_bone": "barrel",
        "roof_muzzle_bone": "roofMG",
        "turret_weapons": ["Cannon", "MachineGun"],
        "pws_pitch": [-8, 60],
        "thermal": False,
    },
    {
        "id": "m48ga2_448_edge",
        "tracked": True,
        "container": "gm_land.png",
        "art_geo": ART / "M48GA2_448_edge" / "m48ga2_448_edge.geo.json",
        "art_tex": ART / "M48GA2_448_edge" / "m48ga2_448_edge.png",
        "source_geo": VEH_DIR / "m48ga2_448_edge.geo.json",
        "source_tex": TEX_DIR / "m48ga2_448_edge.png",
        "pws": {
            "yaw": "mg",
            "pitch": "mg",
            "orig_parents": {"mg": "cupola"},
        },
        "muzzle_bone": "barrel",
        "roof_muzzle_bone": "mg",
        "turret_weapons": ["Cannon", "MachineGun"],
        "pws_pitch": [-8, 60],
        "thermal": False,
    },
]

GRANBY = {
    "id": "challenger_1_mk3_granby",
    "tracked": True,
    "source_geo": VEH_DIR / "challenger_1_mk3_granby.geo.json",
    "source_tex": TEX_DIR / "challenger_1_mk3_granby.png",
    "pws": {
        "yaw": "roofMG",
        "pitch": "roofMG",
        "orig_parents": {"roofMG": "cupola"},
    },
    "muzzle_bone": "barrel",
    "roof_muzzle_bone": "roofMG",
}

WHEEL_RENAMES = {
    "luchs_a1": {
        "steer_l1": "wheelL1Turn", "wheel_l1": "wheelL1",
        "steer_r1": "wheelR1Turn", "wheel_r1": "wheelR1",
        "steer_l2": "wheelL2Turn", "wheel_l2": "wheelL2",
        "steer_r2": "wheelR2Turn", "wheel_r2": "wheelR2",
        "steer_l3": "wheelL3Turn", "wheel_l3": "wheelL3",
        "steer_r3": "wheelR3Turn", "wheel_r3": "wheelR3",
        "steer_l4": "wheelL4Turn", "wheel_l4": "wheelL4",
        "steer_r4": "wheelR4Turn", "wheel_r4": "wheelR4",
    },
    "leopard_1": {
        "endWheelL1": "wheelLEnd1", "endWheelL2": "wheelLEnd2",
        "endWheelR1": "wheelREnd1", "endWheelR2": "wheelREnd2",
    },
    "m48ga2_448_edge": {
        "endWheelL1": "wheelLEnd1", "endWheelL2": "wheelLEnd2",
        "endWheelR1": "wheelREnd1", "endWheelR2": "wheelREnd2",
    },
}

HELPER_PREFIXES = (
    "Obb", "TurretObb", "MainEngineObb", "WheelLeftObb", "WheelRightObb",
    "CollisionObb", "Build", "SeatsPos", "SeatsCameraPos", "TerrainCompatPos",
    "passengerWeaponStation",
)


def read_json(p: Path):
    return json.loads(p.read_text(encoding="utf-8-sig"))


def write_json(p: Path, obj, pretty=True, compact_arrays=False):
    p.parent.mkdir(parents=True, exist_ok=True)
    if pretty:
        text = json.dumps(obj, ensure_ascii=False, indent=2)
    else:
        text = json.dumps(obj, ensure_ascii=False, separators=(",", ":"))
    p.write_text(text + "\n", encoding="utf-8")


def r3(v):
    return round(float(v), 3)


def r4(v):
    return round(float(v), 4)


def r6(v):
    return round(float(v), 6)


def is_helper(name: str) -> bool:
    return any(name == p or name.startswith(p) for p in HELPER_PREFIXES)


def bone_map(geo):
    return {b["name"]: b for b in geo["bones"]}


def bone_vertices(b):
    pts = []
    pm = b.get("poly_mesh")
    if pm:
        pts.extend(pm.get("positions", []))
    for c in b.get("cubes", []) or []:
        o = c["origin"]
        s = c["size"]
        for dx in (0.0, 1.0):
            for dy in (0.0, 1.0):
                for dz in (0.0, 1.0):
                    pts.append([o[0] + dx * s[0], o[1] + dy * s[1], o[2] + dz * s[2]])
    return pts


def subtree_names(bones, root_name):
    children = {}
    for b in bones:
        children.setdefault(b.get("parent"), []).append(b["name"])
    out = set()
    stack = [root_name]
    while stack:
        n = stack.pop()
        if n in out:
            continue
        out.add(n)
        stack.extend(children.get(n, []))
    return out


def bounds_of(pts):
    a = np.asarray(pts, dtype=float)
    return {"min": a.min(axis=0), "max": a.max(axis=0), "pts": a}


def restore_and_strip_helpers(geo, cfg):
    """把 PWS 骨骼名恢复成原车顶机枪名，然后清掉所有自动锚点。"""
    by = bone_map(geo)
    pws = cfg.get("pws")
    if pws:
        orig_yaw, orig_pitch = pws["yaw"], pws["pitch"]
        if orig_yaw != orig_pitch:
            if "passengerWeaponStationYaw" in by:
                by["passengerWeaponStationYaw"]["name"] = orig_yaw
                by[orig_yaw] = by.pop("passengerWeaponStationYaw")
            if "passengerWeaponStationPitch" in by:
                by["passengerWeaponStationPitch"]["name"] = orig_pitch
                by[orig_pitch] = by.pop("passengerWeaponStationPitch")
        else:
            if "passengerWeaponStationPitch" in by:
                by["passengerWeaponStationPitch"]["name"] = orig_pitch
                by[orig_pitch] = by.pop("passengerWeaponStationPitch")
        for child, parent in pws["orig_parents"].items():
            if child in by:
                by[child]["parent"] = parent
    # 重新构建 name map（改名后的骨骼）
    by = bone_map(geo)
    for b in geo["bones"]:
        if is_helper(b["name"]):
            continue
    geo["bones"] = [b for b in geo["bones"] if not is_helper(b["name"])]
    # parent 若指向被删掉的辅助骨骼，回退到 root
    names = {b["name"] for b in geo["bones"]}
    for b in geo["bones"]:
        if b.get("parent") not in (None, "root") and b["parent"] not in names:
            b["parent"] = "root"
    assert len(geo["bones"]) == len(names), "duplicate bone names after helper strip"


def rename_wheels(geo, mapping):
    if not mapping:
        return
    for b in geo["bones"]:
        if b["name"] in mapping:
            b["name"] = mapping[b["name"]]
    for b in geo["bones"]:
        if b.get("parent") in mapping:
            b["parent"] = mapping[b["parent"]]
    names = [b["name"] for b in geo["bones"]]
    assert len(names) == len(set(names)), "duplicate bone names after wheel rename"


def apply_pws(geo, cfg):
    pws = cfg["pws"]
    by = bone_map(geo)
    orig_yaw, orig_pitch = pws["yaw"], pws["pitch"]
    assert orig_yaw in by and orig_pitch in by, (orig_yaw, orig_pitch)
    yaw_b = by[orig_yaw]
    pitch_b = by[orig_pitch]
    yaw_pivot = [float(v) for v in yaw_b["pivot"]]
    pitch_pivot = [float(v) for v in pitch_b["pivot"]]

    turret = by["turret"]
    # passengerWeaponStation 挂在 turret 下
    base = {"name": "passengerWeaponStation", "parent": "turret", "pivot": yaw_pivot}
    if orig_yaw == orig_pitch:
        # 单网格：roofMG / mg → passengerWeaponStationPitch，另建同枢轴 yaw。
        pitch_b["name"] = "passengerWeaponStationPitch"
        pitch_b["parent"] = "passengerWeaponStationYaw"
        geo["bones"].append({
            "name": "passengerWeaponStationYaw",
            "parent": "passengerWeaponStation",
            "pivot": yaw_pivot,
        })
        geo["bones"].append(base)
    else:
        yaw_b["name"] = "passengerWeaponStationYaw"
        yaw_b["parent"] = "passengerWeaponStation"
        pitch_b["name"] = "passengerWeaponStationPitch"
        pitch_b["parent"] = "passengerWeaponStationYaw"
        geo["bones"].append(base)
    names = [b["name"] for b in geo["bones"]]
    assert len(names) == len(set(names)), "duplicate bone names after PWS"
    return {
        "yaw_pivot": yaw_pivot,
        "pitch_pivot": pitch_pivot,
    }


def make_obb_bone(name, mn, mx):
    mn = [float(v) for v in mn]
    mx = [float(v) for v in mx]
    origin = [r4(v) for v in mn]
    size = [r4(mx[i] - mn[i]) for i in range(3)]
    pivot = [r4((mn[i] + mx[i]) * 0.5) for i in range(3)]
    return {
        "name": name,
        "parent": "Obb",
        "pivot": pivot,
        "cubes": [{"origin": origin, "size": size, "uv": copy.deepcopy(DUMMY_UV)}],
    }


def top_front_point(geo, bone_name):
    """取骨骼网格最前端（min Z）一圈顶点的中心，用作炮口。"""
    b = bone_map(geo)[bone_name]
    pts = np.asarray(b["poly_mesh"]["positions"], dtype=float)
    zmin = pts[:, 2].min()
    ring = pts[pts[:, 2] <= zmin + 0.75]
    return [r4(ring[:, 0].mean()), r4(ring[:, 1].mean()), r4(ring[:, 2].mean())]


def prepare_model(cfg, is_variant=False):
    src_geo = cfg["source_geo"]
    src_tex = cfg["source_tex"]
    if not src_geo.is_file():
        if cfg.get("art_geo") and Path(cfg["art_geo"]).is_file():
            shutil.copyfile(cfg["art_geo"], src_geo)
        else:
            raise SystemExit(f"缺少模型 {src_geo}")
    if not src_tex.is_file():
        if cfg.get("art_tex") and Path(cfg["art_tex"]).is_file():
            shutil.copyfile(cfg["art_tex"], src_tex)
        else:
            raise SystemExit(f"缺少贴图 {src_tex}")

    doc = read_json(src_geo)
    geom = doc["minecraft:geometry"][0]
    bones = geom["bones"]

    restore_and_strip_helpers(geom, cfg)
    rename_wheels(geom, WHEEL_RENAMES.get(cfg["id"], {}))
    pws_info = apply_pws(geom, cfg)
    bones = geom["bones"]
    by = bone_map(geom)

    # 收集几何点
    lower_pts = []
    turret_sub = subtree_names(bones, "turret")
    barrel_sub = subtree_names(bones, "barrel")
    pws_sub = subtree_names(bones, "passengerWeaponStation")
    for b in bones:
        n = b["name"]
        if n in turret_sub or not bone_vertices(b):
            continue
        lower_pts.extend(bone_vertices(b))
    assert lower_pts, cfg["id"]

    core_pts = []
    for b in bones:
        n = b["name"]
        if n in turret_sub or not bone_vertices(b):
            continue
        if n in ("hull", "body") or n.startswith(("sponson", "fender")):
            core_pts.extend(bone_vertices(b))
    if not core_pts:
        core_pts = lower_pts
    # chieftain 的 body 骨骼只挖了一小块首上附加件；确保核心盒包含 hull 的完整包围
    hull_b = by.get("hull")
    if hull_b and bone_vertices(hull_b):
        core_pts.extend(bone_vertices(hull_b))

    turret_pts = []
    for b in bones:
        n = b["name"]
        if n not in turret_sub or n in barrel_sub or n in pws_sub or not bone_vertices(b):
            continue
        turret_pts.extend(bone_vertices(b))
    assert turret_pts, f"{cfg['id']} turret bounds empty"

    side_pts = []
    for b in bones:
        n = b["name"]
        if n in turret_sub or not bone_vertices(b):
            continue
        if n.startswith(("track", "wheel")) or n in ("runningGear", "suspension"):
            side_pts.extend(bone_vertices(b))
    if not side_pts:
        side_pts = lower_pts
    side_arr = np.asarray(side_pts, dtype=float)
    pos_side = side_arr[side_arr[:, 0] > 0.5]
    neg_side = side_arr[side_arr[:, 0] < -0.5]
    assert len(pos_side) and len(neg_side), f"{cfg['id']} side bounds empty"

    lower_b = bounds_of(lower_pts)
    core_b = bounds_of(core_pts)
    turret_b = bounds_of(turret_pts)
    pos_b = bounds_of(pos_side)
    neg_b = bounds_of(neg_side)

    # 关键锚点
    turret = by["turret"]
    barrel = by["barrel"]
    turret_p = [float(v) for v in turret["pivot"]]
    barrel_p = [float(v) for v in barrel["pivot"]]

    # hull 核心盒（用 hull_core 的 x/z，y 用 hull_core）
    hull_mn = core_b["min"].copy()
    hull_mx = core_b["max"].copy()
    # 防止把 M48 的炮塔环/观瞄盒算进 hull 核心盒：hull_core 只包含 hull/body/sponson/fender
    collision_mn = [lower_b["min"][0], 0.0, lower_b["min"][2]]
    collision_mx = [lower_b["max"][0], max(core_b["max"][1], lower_b["max"][1] * 0.55), lower_b["max"][2]]

    engine_dz = hull_mx[2] - hull_mn[2]
    eng_mn = [
        hull_mn[0] + (hull_mx[0] - hull_mn[0]) * 0.12,
        hull_mn[1] + (hull_mx[1] - hull_mn[1]) * 0.16,
        hull_mx[2] - engine_dz * 0.27,
    ]
    eng_mx = [
        hull_mx[0] - (hull_mx[0] - hull_mn[0]) * 0.12,
        hull_mx[1] - (hull_mx[1] - hull_mn[1]) * 0.05,
        hull_mx[2] - engine_dz * 0.03,
    ]

    obb_bones = [
        {"name": "Obb", "parent": "root", "pivot": [0, 0, 0]},
        make_obb_bone("Obb1", hull_mn, hull_mx),
        make_obb_bone("CollisionObb", collision_mn, collision_mx),
        make_obb_bone("MainEngineObb", eng_mn, eng_mx),
        make_obb_bone("WheelLeftObb", pos_b["min"], pos_b["max"]),
        make_obb_bone("WheelRightObb", neg_b["min"], neg_b["max"]),
        make_obb_bone("TurretObb1", turret_b["min"], turret_b["max"]),
        {"name": "Build", "parent": "Obb", "pivot": [0, 0, 0]},
    ]

    # 坐标换算
    def mc_abs(px, py, pz):
        return [px / 16.0, py / 16.0, -pz / 16.0]

    def block_to_px(mc, height_offset=0.0):
        return [mc[0] * 16.0, (mc[1] + height_offset) * 16.0, -mc[2] * 16.0]

    # 座位 1：炮塔内炮手/车长
    seat1_rel = [-0.15, -0.92, 0.30]
    seat1_anchor = [
        turret_p[0] + seat1_rel[0] * 16.0,
        turret_p[1] + (seat1_rel[1] + 1.61) * 16.0,
        turret_p[2] - seat1_rel[2] * 16.0,
    ]
    turret_cx = (turret_b["min"][0] + turret_b["max"][0]) * 0.5
    turret_cz = (turret_b["min"][2] + turret_b["max"][2]) * 0.5
    cam_abs_px = [turret_cx, turret_b["max"][1] + 2.0, turret_cz]
    cam_rel = [
        (cam_abs_px[0] - turret_p[0]) / 16.0,
        (cam_abs_px[1] - turret_p[1]) / 16.0,
        -(cam_abs_px[2] - turret_p[2]) / 16.0,
    ]
    cam_anchor = [
        turret_p[0] + cam_rel[0] * 16.0,
        turret_p[1] + cam_rel[1] * 16.0,
        turret_p[2] - cam_rel[2] * 16.0,
    ]

    # 座位 2：车顶武器站（武器站相对坐标 [0,-0.94,0]）
    yaw_p = pws_info["yaw_pivot"]
    seat2_anchor = [yaw_p[0], yaw_p[1] + (1.61 - 0.94) * 16.0, yaw_p[2]]
    seat2_rel = [0.0, -0.94, 0.0]

    # 座位 3/4：车体前部两名乘员（绝对坐标）
    z_front = -core_b["min"][2] / 16.0
    z_back = -core_b["max"][2] / 16.0
    half_w = (core_b["max"][0] - core_b["min"][0]) / 32.0
    sx = min(0.55, max(0.36, half_w * 0.38))
    seat3_rel = [-sx, 0.86, max(z_back + 1.5, z_front - 1.25)]
    seat4_rel = [sx, 0.86, max(z_back + 1.5, z_front - 1.55)]
    seat_anchors = []
    for idx, rel in enumerate((seat1_rel, seat2_rel, seat3_rel, seat4_rel), 1):
        if idx == 1:
            px = seat1_anchor
        elif idx == 2:
            px = seat2_anchor
        else:
            px = block_to_px(rel, 1.61)
        rot = None
        bone = {"name": f"SeatsPos{idx}", "parent": "Obb", "pivot": [r4(v) for v in px]}
        seat_anchors.append(bone)

    cam_bone = {
        "name": "SeatsCameraPos1",
        "parent": "turret",
        "pivot": [r4(v) for v in cam_anchor],
    }

    # 地形适配四角
    terrain_bones = []
    pad = 2.0
    corners = [
        (lower_b["max"][0] + pad, 0.0, lower_b["min"][2] + pad),
        (lower_b["min"][0] - pad, 0.0, lower_b["min"][2] + pad),
        (lower_b["max"][0] + pad, 0.0, lower_b["max"][2] - pad),
        (lower_b["min"][0] - pad, 0.0, lower_b["max"][2] - pad),
    ]
    for i, c in enumerate(corners, 1):
        terrain_bones.append({
            "name": f"TerrainCompatPos{i}",
            "parent": "Obb",
            "pivot": [r4(c[0]), r4(c[1]), r4(c[2])],
        })

    geom["bones"].extend(obb_bones + seat_anchors + [cam_bone] + terrain_bones)
    names = [b["name"] for b in geom["bones"]]
    assert len(names) == len(set(names)), f"{cfg['id']} duplicate bones"

    write_json(src_geo, doc, pretty=False)

    # 炮口计算
    main_muzzle = top_front_point(geom, cfg["muzzle_bone"])
    roof_muzzle = top_front_point(geom, "passengerWeaponStationPitch")
    return {
        "id": cfg["id"],
        "tracked": bool(cfg.get("tracked")),
        "is_variant": is_variant,
        "turret_pivot": turret_p,
        "barrel_pivot": barrel_p,
        "yaw_pivot": yaw_p,
        "pitch_pivot": pws_info["pitch_pivot"],
        "main_muzzle": main_muzzle,
        "roof_muzzle": roof_muzzle,
        "seat1_rel": [r3(v) for v in seat1_rel],
        "seat1_cam_rel": [r3(v) for v in cam_rel],
        "seat2_rel": [r3(v) for v in seat2_rel],
        "seat3_rel": [r3(v) for v in seat3_rel],
        "seat4_rel": [r3(v) for v in seat4_rel],
        "hull_core_bounds": {"min": core_b["min"].tolist(), "max": core_b["max"].tolist()},
        "lower_bounds": {"min": lower_b["min"].tolist(), "max": lower_b["max"].tolist()},
        "obb_cubes": {
            "Obb1": [hull_mn.tolist(), hull_mx.tolist()],
            "CollisionObb": [collision_mn, collision_mx],
            "MainEngineObb": [eng_mn, eng_mx],
            "WheelLeftObb": [pos_b["min"].tolist(), pos_b["max"].tolist()],
            "WheelRightObb": [neg_b["min"].tolist(), neg_b["max"].tolist()],
            "TurretObb1": [turret_b["min"].tolist(), turret_b["max"].tolist()],
        },
        "terrain_px": [list(c) for c in corners],
    }


# ============================================================================
# 武器与数据
# ============================================================================

SND_M256 = {
    "Fire1P": "dragonrise_reforge:m256_fire_1p",
    "Fire3P": "dragonrise_reforge:m256_fire_3p",
    "Fire3PFar": "dragonrise_reforge:m256_fire_3p_far",
    "Fire3PVeryFar": "dragonrise_reforge:m256_fire_3p_very_far",
    "VehicleReload": "dragonrise_reforge:manual_reload_5s",
    "Change": "dragonrise_reforge:change_weapon",
    "CancellableSounds": ["dragonrise_reforge:manual_reload_5s"],
    "VehicleReload3p": "minecraft:intentionally_empty",
    "VehicleReloadSoundTime": 0,
}

SND_25MM = {
    "Fire1P": "dragonrise_reforge:cannon_25mm_fire_1p",
    "Fire3P": "dragonrise_reforge:cannon_25mm_fire_3p",
    "Fire3PFar": "dragonrise_reforge:cannon_25mm_fire_3p_far",
    "Fire3PVeryFar": "dragonrise_reforge:cannon_25mm_fire_3p_very_far",
    "Change": "dragonrise_reforge:change_weapon",
}

SND_M240 = {
    "Fire1P": "dragonrise_reforge:m240_fire_1p",
    "Fire3P": "dragonrise_reforge:m240_fire_3p",
    "Fire3PFar": "dragonrise_reforge:m240_fire_3p_far",
    "Fire3PVeryFar": "dragonrise_reforge:m240_fire_3p_very_far",
    "Change": "dragonrise_reforge:change_weapon",
    "VehicleReload": "dragonrise_reforge:coax_reload_8s",
    "VehicleReload3p": "minecraft:intentionally_empty",
    "VehicleReloadSoundTime": 0,
    "CancellableSounds": ["dragonrise_reforge:coax_reload_8s"],
}

SND_M2HB = {
    "Fire1P": "dragonrise_reforge:m2hb_fire_1p",
    "Fire3P": "dragonrise_reforge:m2hb_fire_3p",
    "Fire3PFar": "dragonrise_reforge:m2hb_fire_3p_far",
    "Fire3PVeryFar": "dragonrise_reforge:m2hb_fire_3p_very_far",
    "Change": "dragonrise_reforge:change_weapon",
    "VehicleReload": "dragonrise_reforge:hmg_reload_5s",
    "VehicleReload3p": "minecraft:intentionally_empty",
    "VehicleReloadSoundTime": 0,
    "CancellableSounds": ["dragonrise_reforge:hmg_reload_5s"],
}

SND_PLZ = {
    "Fire1P": "superbwarfare:plz_05_fire_1p",
    "Fire3P": "superbwarfare:plz_05_fire_3p",
    "Fire3PFar": "superbwarfare:plz_05_far",
    "Fire3PVeryFar": "superbwarfare:plz_05_veryfar",
    "VehicleReload": "superbwarfare:plz_05_reload",
    "CancellableSounds": ["superbwarfare:plz_05_reload"],
}

ICON_AP = "superbwarfare:textures/overlay/vehicle/weapon/icons/ap_shell.png"
ICON_HE = "superbwarfare:textures/overlay/vehicle/weapon/icons/he_shell.png"
ICON_CM = "superbwarfare:textures/overlay/vehicle/weapon/icons/cm_shell.png"
ICON_WP = "superbwarfare:textures/overlay/vehicle/weapon/icons/wp_shell.png"
ICON_20_AP = "superbwarfare:textures/overlay/vehicle/weapon/icons/cannon_20mm_ap.png"
ICON_20_HE = "superbwarfare:textures/overlay/vehicle/weapon/icons/cannon_20mm_he.png"
ICON_MG = "superbwarfare:textures/overlay/vehicle/weapon/icons/gun_7_62mm.png"
ICON_HMG = "superbwarfare:textures/overlay/vehicle/weapon/icons/gun_12_7mm.png"


def shoot_pos(transform, pos, direction=None):
    return {
        "Transform": transform,
        "Positions": [[r4(pos[0]), r4(pos[1]), r4(pos[2])]],
        "Directions": [direction or transform],
    }


def muzzle_offset(muzzle_abs, pivot):
    return [
        (muzzle_abs[0] - pivot[0]) / 16.0,
        (muzzle_abs[1] - pivot[1]) / 16.0,
        -(muzzle_abs[2] - pivot[2]) / 16.0,
    ]


def tank_cannon(name, ap_vel, ap_dmg, reload, zoom, he_name, he_vel, he_dmg, he_edmg, he_erad,
                shoot, crosshair="@VehicleUsTank", ap_edmg=80, ap_erad=4,
                shoot_shake=(8, 10, 60), ap_icon=ICON_AP):
    return {
        "Icon": ap_icon,
        "DefaultFireMode": "Semi",
        "AvailableFireModes": "Semi",
        "Projectile": "superbwarfare:cannon_shell",
        "IsArmorPiercingProjectile": True,
        "DefaultZoom": zoom,
        "Magazine": 1,
        "EmptyReloadTime": reload,
        "Velocity": ap_vel,
        "Gravity": 0.05,
        "Damage": ap_dmg,
        "ExplosionDamage": ap_edmg,
        "ExplosionRadius": ap_erad,
        "RecoilTime": 42,
        "RecoilForce": 0.1,
        "ShootShake": list(shoot_shake),
        "Spread": 0.02,
        "ShootAnimationTime": 40,
        "Crosshair": crosshair,
        "CrosshairColor": "0x00ff66",
        "Name": name,
        "AmmoType": [
            "superbwarfare:large_shell_ap",
            {
                "Ammo": "superbwarfare:large_shell_he",
                "Override": {
                    "Icon": ICON_HE,
                    "IsArmorPiercingProjectile": False,
                    "IsHighExplosiveProjectile": True,
                    "Velocity": he_vel,
                    "Damage": he_dmg,
                    "ExplosionDamage": he_edmg,
                    "ExplosionRadius": he_erad,
                    "Name": he_name,
                },
            },
        ],
        "SoundInfo": copy.deepcopy(SND_M256),
        "SoundRadius": 32,
        "ShootPos": shoot_pos("Barrel", shoot, "Barrel"),
    }


def mg762(name, shoot, transform="Barrel", rpm=700, mag=500, reload=160, heat=3.75,
          roof=False, sound=None, crosshair="@VehicleCommonGun"):
    return {
        "Icon": ICON_MG,
        "DefaultFireMode": "Auto",
        "AvailableFireModes": "Auto",
        "Spread": 0.25,
        "CrosshairColor": "0x00ff66",
        "Projectile": "superbwarfare:projectile",
        "DefaultZoom": 3,
        "RPM": rpm,
        "Damage": 10,
        "BypassesArmor": 0.2,
        "Velocity": 26.0,
        "Gravity": 0.05,
        "RecoilTime": 16,
        "RecoilForce": 0.05,
        "Magazine": mag,
        "EmptyReloadTime": reload,
        "HeatPerShoot": heat,
        "NaturalCooldown": 1,
        "ShootAnimationTime": 1,
        "AmmoType": "@RifleAmmo",
        "ShootPos": shoot_pos(transform, shoot, transform),
        "Crosshair": crosshair,
        "Name": name,
        "SoundInfo": copy.deepcopy(sound or SND_M240),
        "SoundRadius": 12,
    }


def hmg127_m2hb(shoot):
    return {
        "Icon": ICON_HMG,
        "DefaultFireMode": "Auto",
        "AvailableFireModes": "Auto",
        "Spread": 0.25,
        "CrosshairColor": "0x00ff66",
        "Projectile": "superbwarfare:projectile",
        "DefaultZoom": 3,
        "RPM": 575,
        "Damage": 40,
        "BypassesArmor": 0.2,
        "Velocity": 28.4333,
        "Gravity": 0.05,
        "RecoilTime": 16,
        "RecoilForce": 0.05,
        "Magazine": 500,
        "EmptyReloadTime": 140,
        "HeatPerShoot": 4,
        "NaturalCooldown": 1,
        "ShootAnimationTime": 1,
        "AmmoType": "@HeavyAmmo",
        "ShootPos": shoot_pos("WeaponStationBarrel", shoot, "WeaponStationBarrel"),
        "Crosshair": "@VehicleCommonGun",
        "Name": "dragonrise_reforge:M2HB",
        "SoundInfo": copy.deepcopy(SND_M2HB),
        "SoundRadius": 16,
    }


def autocannon_20(name_ap, ap_icon, he_name, he_icon, rpm, vel, dmg, edmg, erad,
                  he_vel, he_dmg, he_edmg, he_erad, mag, reload, shoot,
                  color="0xFFC700", crosshair="@VehicleUsApc"):
    return {
        "DefaultFireMode": "Auto",
        "AvailableFireModes": "Auto",
        "DefaultZoom": 3,
        "RPM": rpm,
        "Velocity": vel,
        "Gravity": 0.05,
        "Damage": dmg,
        "ExplosionDamage": edmg,
        "ExplosionRadius": erad,
        "HeatPerShoot": 3.0,
        "NaturalCooldown": 1,
        "RecoilTime": 24,
        "RecoilForce": 0.06,
        "ShootAnimationTime": 3,
        "Spread": 0.45,
        "ProjectileLife": 50,
        "Crosshair": crosshair,
        "CrosshairColor": color,
        "Name": name_ap,
        "Projectile": "superbwarfare:small_cannon_shell",
        "SoundInfo": copy.deepcopy(SND_25MM),
        "SoundRadius": 24,
        "Icon": ap_icon,
        "AmmoType": [
            "superbwarfare:small_shell_ap",
            {
                "Ammo": "superbwarfare:small_shell_he",
                "Override": {
                    "Icon": he_icon,
                    "Velocity": he_vel,
                    "Gravity": 0.05,
                    "Damage": he_dmg,
                    "ExplosionDamage": he_edmg,
                    "ExplosionRadius": he_erad,
                    "Name": he_name,
                },
            },
        ],
        "Magazine": mag,
        "EmptyReloadTime": reload,
        "ShootPos": shoot_pos("Barrel", shoot, "Barrel"),
    }


def m109_cannon(shoot):
    return {
        "Icon": ICON_HE,
        "DefaultFireMode": "Semi",
        "AvailableFireModes": "Semi",
        "Projectile": "superbwarfare:cannon_shell",
        "DefaultZoom": 3,
        "Magazine": 1,
        "EmptyReloadTime": 140,
        "Velocity": 18.0,
        "Gravity": 0.065,
        "Damage": 520,
        "ExplosionDamage": 280,
        "ExplosionRadius": 15,
        "ShellType": "HE",
        "RecoilTime": 48,
        "RecoilForce": 1.1,
        "ShootShake": [12, 14, 80],
        "Spread": 0.06,
        "ProjectileLife": 800,
        "ShootAnimationTime": 30,
        "Crosshair": "@VehicleRuApc",
        "CrosshairColor": "0x00ff66",
        "Name": "dragonrise_reforge:155mm_m126_he",
        "AmmoType": [
            {
                "Ammo": "superbwarfare:large_shell_he",
                "Override": {
                    "Icon": ICON_HE,
                    "ShellType": "HE",
                    "Velocity": 18.0,
                    "Gravity": 0.065,
                    "Damage": 520,
                    "ExplosionDamage": 280,
                    "ExplosionRadius": 15,
                    "Name": "dragonrise_reforge:155mm_m126_he",
                },
            },
            {
                "Ammo": "superbwarfare:large_shell_cm",
                "Override": {
                    "Icon": ICON_CM,
                    "ShellType": "CM",
                    "SpreadAmount": 22,
                    "SpreadAngle": 8,
                    "Damage": 600,
                    "ExplosionDamage": 240,
                    "ExplosionRadius": 7,
                    "Name": "dragonrise_reforge:155mm_m126_cm",
                },
            },
            {
                "Ammo": "superbwarfare:large_shell_wp",
                "Override": {
                    "Icon": ICON_WP,
                    "ShellType": "WP",
                    "SpreadAmount": 128,
                    "SpreadAngle": 16,
                    "Damage": 300,
                    "ExplosionDamage": 40,
                    "ExplosionRadius": 11,
                    "Name": "dragonrise_reforge:155mm_m126_wp",
                },
            },
        ],
        "SoundInfo": copy.deepcopy(SND_PLZ),
        "SoundRadius": 32,
        "ShootPos": shoot_pos("Barrel", shoot, "Barrel"),
    }


DMG_TANK = [
    "minecraft:arrow 0", "minecraft:trident 0", "minecraft:mob_attack 0",
    "minecraft:mob_attack_no_aggro 0", "minecraft:mob_projectile 0",
    "minecraft:player_attack 0", "#superbwarfare:projectile 0",
    "All - 20", "minecraft:lava + 20", "minecraft:lava * 10",
    "@minecraft:tnt * 4", "@minecraft:tnt_minecart * 4",
    "@#superbwarfare:aerial_bomb * 12", "All * 0.2", "minecraft:explosion * 2",
    "superbwarfare:custom_explosion * 0.65", "superbwarfare:projectile_explosion * 0.65",
    "superbwarfare:mine * 0.5", "superbwarfare:lunge_mine * 0.5",
    "superbwarfare:projectile_hit * 1.3", "superbwarfare:grapeshot_hit * 0.1",
    "#superbwarfare:projectile_absolute * 0.15", "@#superbwarfare:aa_missile * 0.3",
    "@superbwarfare:small_cannon_shell * 0.25", "@superbwarfare:c4 * 4",
    "@#superbwarfare:at_rocket * 1.1", "@superbwarfare:gun_grenade * 1.25",
    "@superbwarfare:mortar_shell * 1.25", "@superbwarfare:tm_62 * 2.5",
    "$entity.getSourceAngle(source, 0.25) * damage",
]

DMG_LIGHT = [
    "All - 13", "minecraft:lava + 13", "minecraft:lava * 10",
    "@minecraft:tnt * 3", "@minecraft:tnt_minecart * 3", "All * 0.2",
    "minecraft:arrow * 1.5", "minecraft:trident * 1.5",
    "minecraft:mob_attack * 2.5", "minecraft:mob_attack_no_aggro * 2",
    "minecraft:mob_projectile * 1.5", "minecraft:explosion * 6",
    "minecraft:player_explosion * 6", "superbwarfare:custom_explosion * 2",
    "superbwarfare:projectile_explosion * 2", "superbwarfare:mine * 0.7",
    "superbwarfare:lunge_mine * 0.9", "superbwarfare:projectile_hit * 1.35",
    "superbwarfare:grapeshot_hit * 0.25", "superbwarfare:laser * 1.25",
    "@#superbwarfare:aerial_bomb * 3", "@#superbwarfare:aa_missile * 0.5",
    "#superbwarfare:projectile * 0.1", "#superbwarfare:projectile_absolute * 0.7",
    "@superbwarfare:mortar_shell * 1.1", "@superbwarfare:gun_grenade * 1.5",
    "@superbwarfare:javelin_missile * 0.8",
    "$entity.getSourceAngle(source, 0.25) * damage",
]

DMG_ARTY = [
    "All - 15", "minecraft:lava + 15", "minecraft:lava * 8.33",
    "@minecraft:tnt * 5", "@minecraft:tnt_minecart * 5",
    "minecraft:arrow 0", "minecraft:trident 0", "minecraft:mob_attack 0",
    "minecraft:mob_attack_no_aggro 0", "minecraft:mob_projectile 0",
    "minecraft:player_attack 0", "@#superbwarfare:aerial_bomb * 12",
    "#superbwarfare:projectile 0", "All * 0.24",
    "superbwarfare:vehicle_strike * 2.5", "minecraft:explosion * 2.3",
    "superbwarfare:custom_explosion * 0.72", "superbwarfare:projectile_explosion * 0.72",
    "superbwarfare:mine * 0.65", "superbwarfare:lunge_mine * 0.75",
    "superbwarfare:projectile_hit * 1.34", "superbwarfare:grapeshot_hit * 0.12",
    "#superbwarfare:projectile_absolute * 0.18", "@#superbwarfare:aa_missile * 0.3",
    "@superbwarfare:small_cannon_shell * 0.29", "@superbwarfare:c4 * 6",
    "@#superbwarfare:at_rocket * 1.4", "@superbwarfare:gun_grenade * 1.45",
    "@superbwarfare:mortar_shell * 1.45", "@superbwarfare:tm_62 * 2.8",
    "$entity.getSourceAngle(source, 0.3) * damage",
]

COLLISION_TANK = {
    "Level": 4,
    "PowerLimits": [[0, 0, True], [0, 0, True], [0.1, 0.05, False], [1, 0.3, False]],
}
COLLISION_LIGHT = {
    "Level": 3,
    "PowerLimits": [[0, 0, True], [0, 0, True], [0.15, 0.09, False]],
}


def obb_from_meta(meta):
    out = []
    part = {
        "Obb1": None,
        "CollisionObb": "Collision",
        "MainEngineObb": "MainEngine",
        "WheelLeftObb": "WheelLeft",
        "WheelRightObb": "WheelRight",
        "TurretObb1": "Turret",
    }
    for name in ["Obb1", "CollisionObb", "MainEngineObb", "WheelLeftObb", "WheelRightObb", "TurretObb1"]:
        mn, mx = meta["obb_cubes"][name]
        pos = [r3((mn[i] + mx[i]) * 0.5 / 16.0) for i in range(3)]
        pos[2] = -pos[2]
        size = [r3((mx[i] - mn[i]) / 32.0) for i in range(3)]
        e = {"Size": size, "Position": pos}
        if name == "TurretObb1":
            e["Part"] = "Turret"
            e["Transform"] = "Turret"
            e["Rotation"] = "Turret"
        elif part[name]:
            e["Part"] = part[name]
        out.append(e)
    return out


def make_seats(meta, cfg):
    seat1 = {
        "HidePassenger": True,
        "Transform": "Turret",
        "Position": meta["seat1_rel"],
        "Weapons": cfg["turret_weapons"],
        "CameraPos": {
            "UseFixedCameraPos": True,
            "Transform": "Turret",
            "Direction": "Barrel",
            "ZoomDirection": "Barrel",
            "Position": meta["seat1_cam_rel"],
            "ZoomPosition": meta["seat1_cam_rel"],
        },
        "OverlayTexture": "dragonrise_reforge:textures/overlay/vehicle/hud/normalcroos1.png",
        "CanRotateHead": False,
        "MinPitch": cfg["pitch_range"][0],
        "MaxPitch": cfg["pitch_range"][1],
        "Sensitivity": cfg.get("sensitivity", [0.54, 0.75, 0.9]),
        "HasThermalImaging": bool(cfg.get("thermal")),
    }
    seat2 = {
        "HidePassenger": True,
        "Transform": "WeaponStation",
        "Position": meta["seat2_rel"],
        "Weapons": ["PassengerMachineGun"],
        "CameraPos": {
            "Transform": "WeaponStation",
            "Direction": "WeaponStationBarrel",
        },
        "OverlayTexture": "dragonrise_reforge:textures/overlay/vehicle/hud/testcroos2.png",
        "CanRotateHead": False,
        "MinPitch": cfg["pws_pitch"][0],
        "MaxPitch": cfg["pws_pitch"][1],
        "Sensitivity": [0.57, 0.75, 0.9],
        "HasThermalImaging": bool(cfg.get("thermal")),
    }
    turret_mc = [
        meta["turret_pivot"][0] / 16.0,
        meta["turret_pivot"][1] / 16.0,
        -meta["turret_pivot"][2] / 16.0,
    ]

    def passenger_seat(rel):
        # 无独立相机锚点的乘员位：沿用 challenger_ds 的 Turret/Barrel 自由视角，
        # 放大位置 = 座位上方 1.61 格换算到炮塔坐标系。
        zoom = [
            r3(rel[0] - turret_mc[0]),
            r3(rel[1] + 1.61 - turret_mc[1]),
            r3(rel[2] - turret_mc[2]),
        ]
        return {
            "Transform": "Vehicle",
            "IsEnclosed": True,
            "BanHand": True,
            "HidePassenger": True,
            "Position": rel,
            "CameraPos": {
                "UseFixedCameraPos": False,
                "Transform": "Turret",
                "Direction": "Barrel",
                "ZoomPosition": zoom,
            },
        }

    seat3 = passenger_seat(meta["seat3_rel"])
    seat4 = passenger_seat(meta["seat4_rel"])
    return [seat1, seat2, seat3, seat4]


def build_vehicle_data(cfg, meta):
    vid = cfg["id"]
    model_rel = f"models/bedrock/vehicle/{'runtime/' if cfg['tracked'] else ''}{vid}.geo.json"
    tex = f"dragonrise_reforge:textures/entity/{vid}.png"
    entry = {"Model": f"dragonrise_reforge:{model_rel}", "Texture": tex}
    shoot_main = muzzle_offset(meta["main_muzzle"], meta["barrel_pivot"])
    shoot_roof = muzzle_offset(meta["roof_muzzle"], meta["pitch_pivot"])
    shoot_coax = [-0.18, -0.05, 0.9]

    weapons = {}
    if vid == "luchs_a1":
        weapons["Cannon"] = autocannon_20(
            "dragonrise_reforge:20mm_rh202_apds", ICON_20_AP,
            "dragonrise_reforge:20mm_rh202_he", ICON_20_HE,
            900, 35.0, 40, 6, 2, 32.0, 14, 16, 4, 400, 80, shoot_main,
            color="0xFFC700", crosshair="@VehicleUsApc")
        weapons["MachineGun"] = mg762("dragonrise_reforge:MG3", shoot_coax, "Barrel", rpm=750, mag=500, reload=160)
        weapons["PassengerMachineGun"] = mg762(
            "dragonrise_reforge:MG3", shoot_roof, "WeaponStationBarrel", rpm=750, mag=400, reload=140, heat=3.2, roof=True)
    elif vid == "m109g":
        weapons["Cannon"] = m109_cannon(shoot_main)
        weapons["PassengerMachineGun"] = hmg127_m2hb(shoot_roof)
    elif vid == "challenger_1_mk3":
        weapons["Cannon"] = tank_cannon(
            "dragonrise_reforge:L23A1", 52.0, 500, 110, 4,
            "dragonrise_reforge:L31A7", 23.5, 260, 150, 9, shoot_main,
            shoot_shake=(8, 10, 60))
        weapons["MachineGun"] = mg762("dragonrise_reforge:L8A1", shoot_coax, "Barrel", rpm=750, mag=600, reload=160)
        weapons["PassengerMachineGun"] = mg762(
            "dragonrise_reforge:L37A1", shoot_roof, "WeaponStationBarrel", rpm=750, mag=400, reload=140, heat=3.2, roof=True)
    elif vid == "chieftain_mk10":
        weapons["Cannon"] = tank_cannon(
            "dragonrise_reforge:L15A4", 47.0, 480, 120, 3,
            "dragonrise_reforge:L31A7", 23.0, 250, 150, 9, shoot_main,
            shoot_shake=(8, 10, 60))
        weapons["MachineGun"] = mg762("dragonrise_reforge:L8A1", shoot_coax, "Barrel", rpm=750, mag=600, reload=160)
        weapons["PassengerMachineGun"] = mg762(
            "dragonrise_reforge:L37A1", shoot_roof, "WeaponStationBarrel", rpm=750, mag=400, reload=140, heat=3.2, roof=True)
    elif vid == "amx_30b":
        weapons["Cannon"] = tank_cannon(
            "dragonrise_reforge:OFL_105_F1", 49.5, 440, 100, 3,
            "dragonrise_reforge:OCC_105_F1", 30.0, 260, 120, 8, shoot_main,
            crosshair="dragonrise_reforge:textures/overlay/vehicle/crosshair/fr_tank_cannon_cross.png",
            shoot_shake=(8, 10, 60))
        weapons["MachineGun"] = autocannon_20(
            "dragonrise_reforge:20mm_f2_ap", ICON_20_AP,
            "dragonrise_reforge:20mm_f2_he", ICON_20_HE,
            740, 33.0, 40, 6, 2, 30.0, 14, 16, 4, 250, 80, [-0.25, -0.05, 0.6],
            color="0x00ff66", crosshair="@VehicleUsApc")
        weapons["PassengerMachineGun"] = mg762(
            "dragonrise_reforge:aa52", shoot_roof, "WeaponStationBarrel", rpm=800, mag=500, reload=140, heat=3.2, roof=True)
    elif vid == "leopard_1":
        weapons["Cannon"] = tank_cannon(
            "dragonrise_reforge:DM23", 49.0, 430, 90, 4,
            "dragonrise_reforge:DM21", 26.0, 230, 120, 10, shoot_main,
            shoot_shake=(8, 10, 60))
        weapons["MachineGun"] = mg762("dragonrise_reforge:MG3", shoot_coax, "Barrel", rpm=750, mag=600, reload=160)
        weapons["PassengerMachineGun"] = mg762(
            "dragonrise_reforge:MG3", shoot_roof, "WeaponStationBarrel", rpm=750, mag=400, reload=140, heat=3.2, roof=True)
    elif vid == "m48ga2_448_edge":
        weapons["Cannon"] = tank_cannon(
            "dragonrise_reforge:M392A2", 48.0, 430, 95, 3,
            "dragonrise_reforge:M393A2", 24.5, 230, 130, 9, shoot_main,
            shoot_shake=(8, 10, 60))
        weapons["MachineGun"] = mg762("dragonrise_reforge:MG3", shoot_coax, "Barrel", rpm=750, mag=600, reload=160)
        weapons["PassengerMachineGun"] = mg762(
            "dragonrise_reforge:MG3", shoot_roof, "WeaponStationBarrel", rpm=750, mag=400, reload=140, heat=3.2, roof=True)
    else:
        raise ValueError(vid)

    pws_pos = [
        r3((meta["yaw_pivot"][0] - meta["turret_pivot"][0]) / 16.0),
        r3((meta["yaw_pivot"][1] - meta["turret_pivot"][1]) / 16.0),
        r3(-(meta["yaw_pivot"][2] - meta["turret_pivot"][2]) / 16.0),
    ]
    pws_barrel = [
        r3((meta["pitch_pivot"][0] - meta["yaw_pivot"][0]) / 16.0),
        r3((meta["pitch_pivot"][1] - meta["yaw_pivot"][1]) / 16.0),
        r3(-(meta["pitch_pivot"][2] - meta["yaw_pivot"][2]) / 16.0),
    ]
    turret_pos = [
        r3(meta["turret_pivot"][0] / 16.0),
        r3(meta["turret_pivot"][1] / 16.0),
        r3(-meta["turret_pivot"][2] / 16.0),
    ]
    barrel_pos = [
        r3((meta["barrel_pivot"][0] - meta["turret_pivot"][0]) / 16.0),
        r3((meta["barrel_pivot"][1] - meta["turret_pivot"][1]) / 16.0),
        r3(-(meta["barrel_pivot"][2] - meta["turret_pivot"][2]) / 16.0),
    ]
    terrain = [[r3(c[0] / 16.0), r3(c[1] / 16.0), r3(-c[2] / 16.0)] for c in meta["terrain_px"]]

    data = {
        "ID": f"dragonrise_reforge:{vid}",
        "Type": cfg["type"],
        "HudType": "@Land",
        "EngineType": cfg["engine_type"],
        "MaxHealth": cfg["health"],
        "MaxEnergy": cfg["energy"],
        "Mass": cfg["mass"],
        "UpStep": cfg["up_step"],
        "RotateOffsetHeight": cfg["rotate_offset"],
        "InertiaRotateRate": cfg["inertia"],
        "ThirdPersonCameraPos": cfg["third_cam"],
        "EngineSound": cfg["engine_sound"],
        "HornSound": "superbwarfare:truck_horn",
        "ContainerIcon": f"dragonrise_reforge:textures/gui/vehicle/type/{cfg['container']}",
        "VehicleIcon": f"dragonrise_reforge:textures/vehicle_icon/{vid}_icon.png",
        "VehicleContainerType": "Huge",
        "EngineAudio": copy.deepcopy(cfg["engine_audio"]),
        "EngineInfo": copy.deepcopy(cfg["engine_info"]),
        "Seats": make_seats(meta, cfg),
        "Weapons": weapons,
        "DamageModifiers": copy.deepcopy(cfg["damage_modifiers"]),
        "DestroyInfo": copy.deepcopy(cfg["destroy_info"]),
        "OBB": obb_from_meta(meta),
        "TerrainCompat": terrain,
        "TurretControllerIndex": 0,
        "TurretPos": turret_pos,
        "BarrelPos": barrel_pos,
        "TurretTurnSpeed": cfg["turret_turn"],
        "TurretPitchRange": cfg["pitch_range"],
        "PassengerWeaponStationPos": pws_pos,
        "PassengerWeaponStationBarrelPos": pws_barrel,
        "PassengerWeaponStationTurnSpeed": [15.75, 8.47],
        "PassengerWeaponStationPitchRange": cfg["pws_pitch"],
        "HUDColor": cfg.get("hud_color", "0x00ff66"),
        "HasDecoy": cfg["has_decoy"],
        "CollisionLevel": copy.deepcopy(cfg["collision"]),
        "Model": entry,
        "Models": [entry],
    }
    return data


def vehicle_specs():
    specs = {}

    specs["luchs_a1"] = {
        "id": "luchs_a1", "tracked": False, "container": "gm_land.png",
        "pws": {"yaw": "mg3_mount", "pitch": "mg3", "orig_parents": {"mg3_mount": "turret", "mg3": "mg3_mount"}},
        "muzzle_bone": "barrel", "roof_muzzle_bone": "mg3",
        "turret_weapons": ["Cannon", "MachineGun"], "pws_pitch": [-10, 60], "thermal": False,
        "type": "APC", "engine_type": "Wheel", "health": 240, "energy": 9000000, "mass": 19.5,
        "up_step": 1.6, "rotate_offset": 2.0, "inertia": 1.2, "third_cam": [0, 4.5, 10.0],
        "engine_sound": "dragonrise_reforge:wheel_loop1",
        "engine_audio": {"idle_rpm": 700, "max_rpm": 2600, "forward_gears": 6, "reverse_gears": 2},
        "engine_info": {
            "Buoyancy": 0.05, "EnergyCostRate": 18, "WheelRotSpeed": 0.9, "WheelDifferential": -0.3,
            "MaxForwardSpeedRate": 2.2151, "MaxBackwardSpeedRate": 0.763,
            "Increment": 0.012, "Decrement": 0.022, "SteeringSpeed": 0.105, "EngineSoundVolume": 0.6,
        },
        "turret_turn": [20, 14], "pitch_range": [-10, 60], "has_decoy": True,
        "hud_color": "0xFFC700",
        "damage_modifiers": DMG_LIGHT,
        "destroy_info": {"ParticleType": "Huge", "ExplosionDamage": 140, "ExplosionRadius": 8},
        "collision": COLLISION_LIGHT,
    }
    specs["m109g"] = {
        "id": "m109g", "tracked": True, "container": "gm_land.png",
        "pws": {"yaw": "roofMG", "pitch": "roofMG", "orig_parents": {"roofMG": "cupola"}},
        "muzzle_bone": "barrel", "roof_muzzle_bone": "roofMG",
        "turret_weapons": ["Cannon"], "pws_pitch": [-8, 65], "thermal": False,
        "type": "Artillery", "engine_type": "Track", "health": 320, "energy": 10000000, "mass": 24.5,
        "up_step": 2.0, "rotate_offset": 1.8, "inertia": 0.9, "third_cam": [0, 4.8, 10.8],
        "engine_sound": "dragonrise_reforge:m2a3_engine_loop",
        "engine_audio": {"idle_rpm": 700, "max_rpm": 2400, "forward_gears": 5, "reverse_gears": 2},
        "engine_info": {
            "Buoyancy": 0.0, "EnergyCostRate": 90, "WheelRotSpeed": 1.15, "WheelDifferential": 0.55,
            "TrackRotSpeed": 1.55, "TrackDifferential": 0.6,
            "MaxForwardSpeedRate": 1.3783, "MaxBackwardSpeedRate": 0.48,
            "Increment": 0.006, "Decrement": 0.012, "SteeringSpeed": 0.085, "EngineSoundVolume": 0.68,
        },
        "turret_turn": [4.0, 3.0], "pitch_range": [-5, 70], "has_decoy": True,
        "damage_modifiers": DMG_ARTY,
        "destroy_info": {"ParticleType": "Huge", "ExplosionDamage": 220, "ExplosionRadius": 14,
                         "SympatheticDetonation": True, "SympatheticDetonationForce": 1.3,
                         "SympatheticDetonationChance": 0.3},
        "collision": COLLISION_LIGHT,
    }
    specs["challenger_1_mk3"] = {
        "id": "challenger_1_mk3", "tracked": True, "container": "uk_land.png",
        "pws": {"yaw": "roofMG", "pitch": "roofMG", "orig_parents": {"roofMG": "cupola"}},
        "muzzle_bone": "barrel", "roof_muzzle_bone": "roofMG",
        "turret_weapons": ["Cannon", "MachineGun"], "pws_pitch": [-8, 60], "thermal": True,
        "type": "Tank", "engine_type": "Track", "health": 560, "energy": 14000000, "mass": 62.0,
        "up_step": 2.2, "rotate_offset": 1.8, "inertia": 1.0, "third_cam": [0, 4.7, 10.8],
        "engine_sound": "dragonrise_reforge:m1a2_engine",
        "engine_audio": {"idle_rpm": 750, "max_rpm": 2600, "forward_gears": 6, "reverse_gears": 2},
        "engine_info": {
            "Buoyancy": 0.0, "EnergyCostRate": 128, "WheelRotSpeed": 1.25, "WheelDifferential": 0.75,
            "TrackRotSpeed": 1.9, "TrackDifferential": 0.6,
            "MaxForwardSpeedRate": 1.3783, "MaxBackwardSpeedRate": 0.7384,
            "Increment": 0.005, "Decrement": 0.010, "SteeringSpeed": 0.1, "EngineSoundVolume": 0.6,
        },
        "turret_turn": [3.765, 4.2], "pitch_range": [-10, 20], "has_decoy": True,
        "damage_modifiers": DMG_TANK,
        "destroy_info": {"ParticleType": "Giant", "ExplosionDamage": 200, "ExplosionRadius": 16},
        "collision": COLLISION_TANK,
    }
    specs["chieftain_mk10"] = {
        "id": "chieftain_mk10", "tracked": True, "container": "uk_land.png",
        "pws": {"yaw": "roofMG", "pitch": "roofMG", "orig_parents": {"roofMG": "cupola"}},
        "muzzle_bone": "barrel", "roof_muzzle_bone": "roofMG",
        "turret_weapons": ["Cannon", "MachineGun"], "pws_pitch": [-8, 60], "thermal": False,
        "type": "Tank", "engine_type": "Track", "health": 480, "energy": 12000000, "mass": 55.0,
        "up_step": 2.15, "rotate_offset": 1.7, "inertia": 0.95, "third_cam": [0, 4.7, 10.5],
        "engine_sound": "dragonrise_reforge:m2a3_engine_loop",
        "engine_audio": {"idle_rpm": 700, "max_rpm": 2400, "forward_gears": 5, "reverse_gears": 2},
        "engine_info": {
            "Buoyancy": 0.0, "EnergyCostRate": 120, "WheelRotSpeed": 1.15, "WheelDifferential": 0.65,
            "TrackRotSpeed": 1.75, "TrackDifferential": 0.6,
            "MaxForwardSpeedRate": 1.1814, "MaxBackwardSpeedRate": 0.4922,
            "Increment": 0.005, "Decrement": 0.012, "SteeringSpeed": 0.085, "EngineSoundVolume": 0.64,
        },
        "turret_turn": [3.0, 2.8], "pitch_range": [-10, 20], "has_decoy": True,
        "damage_modifiers": DMG_TANK,
        "destroy_info": {"ParticleType": "Giant", "ExplosionDamage": 200, "ExplosionRadius": 16},
        "collision": COLLISION_TANK,
    }
    specs["amx_30b"] = {
        "id": "amx_30b", "tracked": True, "container": "fr_land.png",
        "pws": {"yaw": "roofMG", "pitch": "roofMG", "orig_parents": {"roofMG": "cupola"}},
        "muzzle_bone": "barrel", "roof_muzzle_bone": "roofMG",
        "turret_weapons": ["Cannon", "MachineGun"], "pws_pitch": [-8, 60], "thermal": False,
        "type": "Tank", "engine_type": "Track", "health": 380, "energy": 10000000, "mass": 36.0,
        "up_step": 2.0, "rotate_offset": 1.55, "inertia": 1.05, "third_cam": [0, 4.5, 10.0],
        "engine_sound": "dragonrise_reforge:m2a3_engine_loop",
        "engine_audio": {"idle_rpm": 700, "max_rpm": 2600, "forward_gears": 6, "reverse_gears": 2},
        "engine_info": {
            "Buoyancy": 0.0, "EnergyCostRate": 105, "WheelRotSpeed": 1.2, "WheelDifferential": 0.65,
            "TrackRotSpeed": 1.8, "TrackDifferential": 0.65,
            "MaxForwardSpeedRate": 1.5998, "MaxBackwardSpeedRate": 0.6153,
            "Increment": 0.007, "Decrement": 0.012, "SteeringSpeed": 0.1, "EngineSoundVolume": 0.62,
        },
        "turret_turn": [3.2, 3.0], "pitch_range": [-8, 20], "has_decoy": True,
        "damage_modifiers": DMG_TANK,
        "destroy_info": {"ParticleType": "Giant", "ExplosionDamage": 180, "ExplosionRadius": 14},
        "collision": COLLISION_TANK,
    }
    specs["leopard_1"] = {
        "id": "leopard_1", "tracked": True, "container": "gm_land.png",
        "pws": {"yaw": "roofMG", "pitch": "roofMG", "orig_parents": {"roofMG": "turret"}},
        "muzzle_bone": "barrel", "roof_muzzle_bone": "roofMG",
        "turret_weapons": ["Cannon", "MachineGun"], "pws_pitch": [-8, 60], "thermal": False,
        "type": "Tank", "engine_type": "Track", "health": 400, "energy": 11000000, "mass": 40.0,
        "up_step": 2.0, "rotate_offset": 1.65, "inertia": 1.15, "third_cam": [0, 4.5, 10.0],
        "engine_sound": "dragonrise_reforge:m2a3_engine_loop",
        "engine_audio": {"idle_rpm": 700, "max_rpm": 2600, "forward_gears": 6, "reverse_gears": 2},
        "engine_info": {
            "Buoyancy": 0.0, "EnergyCostRate": 110, "WheelRotSpeed": 1.25, "WheelDifferential": 0.7,
            "TrackRotSpeed": 1.9, "TrackDifferential": 0.62,
            "MaxForwardSpeedRate": 1.5998, "MaxBackwardSpeedRate": 0.6153,
            "Increment": 0.009, "Decrement": 0.012, "SteeringSpeed": 0.11, "EngineSoundVolume": 0.62,
        },
        "turret_turn": [3.8, 3.4], "pitch_range": [-9, 20], "has_decoy": True,
        "damage_modifiers": DMG_TANK,
        "destroy_info": {"ParticleType": "Giant", "ExplosionDamage": 180, "ExplosionRadius": 14},
        "collision": COLLISION_TANK,
    }
    specs["m48ga2_448_edge"] = {
        "id": "m48ga2_448_edge", "tracked": True, "container": "gm_land.png",
        "pws": {"yaw": "mg", "pitch": "mg", "orig_parents": {"mg": "cupola"}},
        "muzzle_bone": "barrel", "roof_muzzle_bone": "mg",
        "turret_weapons": ["Cannon", "MachineGun"], "pws_pitch": [-8, 60], "thermal": False,
        "type": "Tank", "engine_type": "Track", "health": 400, "energy": 11000000, "mass": 47.5,
        "up_step": 2.0, "rotate_offset": 1.65, "inertia": 0.95, "third_cam": [0, 4.6, 10.5],
        "engine_sound": "dragonrise_reforge:m2a3_engine_loop",
        "engine_audio": {"idle_rpm": 700, "max_rpm": 2400, "forward_gears": 5, "reverse_gears": 2},
        "engine_info": {
            "Buoyancy": 0.0, "EnergyCostRate": 115, "WheelRotSpeed": 1.1, "WheelDifferential": 0.65,
            "TrackRotSpeed": 1.65, "TrackDifferential": 0.6,
            "MaxForwardSpeedRate": 1.1814, "MaxBackwardSpeedRate": 0.4922,
            "Increment": 0.006, "Decrement": 0.014, "SteeringSpeed": 0.085, "EngineSoundVolume": 0.64,
        },
        "turret_turn": [3.2, 2.8], "pitch_range": [-10, 20], "has_decoy": False,
        "damage_modifiers": DMG_TANK,
        "destroy_info": {"ParticleType": "Giant", "ExplosionDamage": 180, "ExplosionRadius": 14},
        "collision": COLLISION_TANK,
    }
    return specs


RECIPE_INPUTS = {
    "luchs_a1": ["7 #forge:storage_blocks/steel", "superbwarfare:medium_battery_pack",
                 "8 superbwarfare:wheel", "superbwarfare:large_motor",
                 "3 superbwarfare:armor_plate", "2 minecraft:chest"],
    "m109g": ["8 #forge:storage_blocks/steel", "superbwarfare:medium_armament_module",
              "2 superbwarfare:track", "superbwarfare:large_motor",
              "3 superbwarfare:armor_plate", "2 minecraft:chest"],
    "challenger_1_mk3": ["15 #forge:storage_blocks/steel", "superbwarfare:heavy_armament_module",
                         "superbwarfare:large_battery_pack", "2 superbwarfare:track",
                         "superbwarfare:large_motor", "6 superbwarfare:armor_plate",
                         "2 superbwarfare:cemented_carbide_block"],
    "chieftain_mk10": ["12 #forge:storage_blocks/steel", "superbwarfare:heavy_armament_module",
                       "2 superbwarfare:medium_battery_pack", "2 superbwarfare:track",
                       "superbwarfare:large_motor", "5 superbwarfare:armor_plate",
                       "2 superbwarfare:cemented_carbide_block"],
    "amx_30b": ["10 #forge:storage_blocks/steel", "superbwarfare:heavy_armament_module",
                "2 superbwarfare:medium_battery_pack", "2 superbwarfare:track",
                "superbwarfare:large_motor", "4 superbwarfare:armor_plate",
                "superbwarfare:cemented_carbide_block", "minecraft:observer"],
    "leopard_1": ["10 #forge:storage_blocks/steel", "superbwarfare:heavy_armament_module",
                  "2 superbwarfare:medium_battery_pack", "2 superbwarfare:track",
                  "superbwarfare:large_motor", "4 superbwarfare:armor_plate",
                  "superbwarfare:cemented_carbide_block"],
    "m48ga2_448_edge": ["10 #forge:storage_blocks/steel", "superbwarfare:heavy_armament_module",
                        "2 superbwarfare:medium_battery_pack", "2 superbwarfare:track",
                        "superbwarfare:large_motor", "4 superbwarfare:armor_plate",
                        "2 superbwarfare:cemented_carbide_block"],
}

SKINS = {
    "challenger_1_mk3": {
        "Skins": [{
            "Id": "granby",
            "Name": "格兰比沙色附加装甲",
            "Description": "海湾战争 Granby 构型：沙色涂装与 ROMOR-A 附加装甲",
            "Texture": "dragonrise_reforge:textures/entity/challenger_1_mk3_granby.png",
            "Priority": 0,
        }]
    },
    "chieftain_mk10": {
        "Skins": [{
            "Id": "berlin",
            "Name": "柏林三色迷彩",
            "Description": "英国驻柏林装甲部队的柏林三色迷彩",
            "Texture": "dragonrise_reforge:textures/entity/chieftain_mk10_berlin.png",
            "Priority": 0,
        }]
    },
}

LANG_ENTITY_ZH = {
    "luchs_a1": "山猫 A1 八轮装甲侦察车",
    "m109g": "M109G 155毫米自行榴弹炮",
    "challenger_1_mk3": "挑战者 1 Mk.3 主战坦克",
    "chieftain_mk10": "酋长 Mk.10 主战坦克",
    "amx_30b": "AMX-30B 主战坦克",
    "leopard_1": "豹 1 A1A1 主战坦克",
    "m48ga2_448_edge": "M48A2 GA2 主战坦克",
}
LANG_ENTITY_EN = {
    "luchs_a1": "Spähpanzer Luchs A1",
    "m109g": "M109G 155mm Self-Propelled Howitzer",
    "challenger_1_mk3": "Challenger 1 Mk.3 MBT",
    "chieftain_mk10": "Chieftain Mk.10 MBT",
    "amx_30b": "AMX-30B MBT",
    "leopard_1": "Leopard 1 A1A1 MBT",
    "m48ga2_448_edge": "M48A2 GA2 (448) MBT",
}
LANG_INFO_ZH = {
    "luchs_a1": "西德 8×8 水陆两用装甲侦察车，4 人车组。装备 20 毫米 Rh 202 机炮、7.62 毫米 MG3 同轴机枪与可旋转车顶 MG3，车重 19.5 吨，公路最高时速 90 公里，水上 10 公里。",
    "m109g": "西德 155 毫米自行榴弹炮，4 人车组。装备 155 毫米 M126 短管榴弹炮与 12.7 毫米 M2HB 车顶机枪，可发射高爆弹、集束弹与白磷弹；车重 24.5 吨，最高时速 56 公里。",
    "challenger_1_mk3": "英国主战坦克，4 人车组。装备 120 毫米 L11A5 线膛炮、7.62 毫米 L8A1 同轴机枪与 L37A1 车顶机枪，车重 62 吨，最高时速 56 公里。附带格兰比沙色附加装甲涂装。",
    "chieftain_mk10": "英国主战坦克，4 人车组。装备 120 毫米 L11A5 线膛炮、7.62 毫米 L8A1 同轴机枪与 L37A1 车顶机枪，车重 55 吨，最高时速 48 公里。附带柏林三色迷彩涂装。",
    "amx_30b": "法国主战坦克，4 人车组。装备 105 毫米 CN-105-F1 线膛炮、20 毫米 F2 同轴机炮与 7.62 毫米 AA-52 车顶机枪，车重 36 吨，最高时速 65 公里。",
    "leopard_1": "西德主战坦克，4 人车组。装备 105 毫米 L7A3 线膛炮、7.62 毫米 MG3 同轴机枪与车顶 MG3，车重 40 吨，最高时速 65 公里。",
    "m48ga2_448_edge": "西德改装的 M48A2 GA2 主战坦克，4 人车组。装备 105 毫米 M68 L/51 线膛炮、7.62 毫米 MG3 同轴机枪与车顶 MG3，车重 47.5 吨，最高时速 48 公里。",
}
LANG_INFO_EN = {
    "luchs_a1": "West German 8x8 amphibious armoured reconnaissance vehicle with a four-man crew. Armed with a 20mm Rh 202 autocannon, a coaxial 7.62mm MG3 and a roof-mounted MG3. Weighs 19.5 tonnes, 90 km/h on road and 10 km/h in water.",
    "m109g": "West German 155mm self-propelled howitzer with a four-man crew. Armed with a short-barrelled 155mm M126 howitzer and a roof-mounted 12.7mm M2HB; fires HE, cluster and white phosphorus shells. Weighs 24.5 tonnes and reaches 56 km/h.",
    "challenger_1_mk3": "British main battle tank with a four-man crew. Armed with a 120mm L11A5 rifled gun, a coaxial 7.62mm L8A1 and a roof-mounted L37A1. Weighs 62 tonnes and reaches 56 km/h. Includes the Granby sand add-on armour skin.",
    "chieftain_mk10": "British main battle tank with a four-man crew. Armed with a 120mm L11A5 rifled gun, a coaxial 7.62mm L8A1 and a roof-mounted L37A1. Weighs 55 tonnes and reaches 48 km/h. Includes the Berlin camouflage skin.",
    "amx_30b": "French main battle tank with a four-man crew. Armed with a 105mm CN-105-F1 rifled gun, a coaxial 20mm F2 autocannon and a roof-mounted 7.62mm AA-52. Weighs 36 tonnes and reaches 65 km/h.",
    "leopard_1": "West German main battle tank with a four-man crew. Armed with a 105mm L7A3 rifled gun and 7.62mm MG3 coaxial and roof machine guns. Weighs 40 tonnes and reaches 65 km/h.",
    "m48ga2_448_edge": "West German M48A2 GA2 upgrade with a four-man crew. Armed with a 105mm M68 L/51 rifled gun and 7.62mm MG3 coaxial and roof machine guns. Weighs 47.5 tonnes and reaches 48 km/h.",
}

WEAPON_LANG = {
    "dragonrise_reforge:20mm_rh202_apds": ("20mm Rh 202 脱壳穿甲弹", "20mm Rh 202 APDS"),
    "dragonrise_reforge:20mm_rh202_he": ("20mm Rh 202 高爆弹", "20mm Rh 202 HE Shell"),
    "dragonrise_reforge:20mm_f2_ap": ("20mm F2 机炮穿甲弹", "20mm F2 Autocannon AP Shell"),
    "dragonrise_reforge:20mm_f2_he": ("20mm F2 机炮高爆弹", "20mm F2 Autocannon HE Shell"),
    "dragonrise_reforge:155mm_m126_he": ("155mm M126 高爆弹", "155mm M126 HE Shell"),
    "dragonrise_reforge:155mm_m126_cm": ("155mm M126 集束弹", "155mm M126 Cluster Shell"),
    "dragonrise_reforge:155mm_m126_wp": ("155mm M126 白磷弹", "155mm M126 White Phosphorus Shell"),
    "dragonrise_reforge:L23A1": ("120mm L23A1 尾翼稳定脱壳穿甲弹", "120mm L23A1 APFSDS"),
    "dragonrise_reforge:L31A7": ("120mm L31A7 碎甲弹", "120mm L31A7 HESH"),
    "dragonrise_reforge:L8A1": ("7.62mm L8A1 同轴机枪", "7.62mm L8A1 Coaxial Machine Gun"),
    "dragonrise_reforge:L37A1": ("7.62mm L37A1 车顶机枪", "7.62mm L37A1 Roof Machine Gun"),
    "dragonrise_reforge:L15A4": ("120mm L15A4 脱壳穿甲弹", "120mm L15A4 APDS"),
    "dragonrise_reforge:OFL_105_F1": ("105mm OFL 105 F1 尾翼稳定脱壳穿甲弹", "105mm OFL 105 F1 APFSDS"),
    "dragonrise_reforge:OCC_105_F1": ("105mm OCC 105 F1 破甲弹", "105mm OCC 105 F1 HEAT"),
    "dragonrise_reforge:DM23": ("105mm DM23 尾翼稳定脱壳穿甲弹", "105mm DM23 APFSDS"),
    "dragonrise_reforge:DM21": ("105mm DM21 高爆弹", "105mm DM21 HE Shell"),
    "dragonrise_reforge:M392A2": ("105mm M392A2 脱壳穿甲弹", "105mm M392A2 APDS"),
    "dragonrise_reforge:M393A2": ("105mm M393A2 碎甲弹", "105mm M393A2 HESH Shell"),
    "dragonrise_reforge:MG3": ("7.62mm MG3 机枪", "7.62mm MG3 Machine Gun"),
    "dragonrise_reforge:M2HB": ("12.7mm M2HB 重机枪", "12.7mm M2HB Heavy Machine Gun"),
    "dragonrise_reforge:aa52": ("7.62mm AA-52 车顶机枪", "7.62mm AA-52 Roof Machine Gun"),
}


def prepare():
    META_PATH.parent.mkdir(parents=True, exist_ok=True)
    specs = vehicle_specs()
    meta = {"vehicles": {}, "variants": {}}
    for cfg in PACKS:
        info = prepare_model(cfg, is_variant=False)
        meta["vehicles"][cfg["id"]] = info
        print("model prepared:", cfg["id"])
    granby_info = prepare_model(GRANBY, is_variant=True)
    meta["variants"]["challenger_1_mk3_granby"] = granby_info
    write_json(META_PATH, meta, pretty=True)

    for cfg in PACKS:
        vid = cfg["id"]
        info = meta["vehicles"][vid]
        data = build_vehicle_data(specs[vid], info)
        write_json(DATA_VEH / f"{vid}.json", data, pretty=True)

        # 双命名空间资产回退配置
        entry = data["Models"][0]
        asset_cfg = {
            "ID": f"dragonrise_reforge:{vid}",
            "Model": copy.deepcopy(entry),
            "Models": [copy.deepcopy(entry)],
            "ContainerIcon": data["ContainerIcon"],
            "EngineType": data["EngineType"],
            "EngineAudio": copy.deepcopy(data["EngineAudio"]),
        }
        write_json(DRI / "sbw/vehicles" / f"{vid}.json", asset_cfg, pretty=True)
        write_json(SBW_ASSETS / "sbw/vehicles" / f"{vid}.json", asset_cfg, pretty=True)

        # 配方
        write_json(RECIPES / f"{vid}.json", {
            "type": "superbwarfare:vehicle_assembling",
            "category": "land",
            "inputs": RECIPE_INPUTS[vid],
            "result": {"entity": f"dragonrise_reforge:{vid}"},
        }, pretty=True)
        print("data/recipe/asset prepared:", vid)

    for vid, skin in SKINS.items():
        write_json(DATA_SKINS / f"{vid}.json", skin, pretty=True)
        write_json(DRI / "sbw/vehicle_skins" / f"{vid}.json", skin, pretty=True)
        print("skin prepared:", vid)

    print("prepare done")


def insert_lang(lang_path, additions):
    data = read_json(lang_path)
    data.update(additions)
    write_json(lang_path, data, pretty=True)
    print("lang updated:", lang_path.name, "+", len(additions))


def finalize():
    zh, en = {}, {}
    for vid in LANG_ENTITY_ZH:
        zh[f"entity.dragonrise_reforge.{vid}"] = LANG_ENTITY_ZH[vid]
        zh[f"info.dragonrise_reforge.{vid}"] = LANG_INFO_ZH[vid]
        en[f"entity.dragonrise_reforge.{vid}"] = LANG_ENTITY_EN[vid]
        en[f"info.dragonrise_reforge.{vid}"] = LANG_INFO_EN[vid]
    for key, (z, e) in WEAPON_LANG.items():
        zh[key] = z
        en[key] = e
    insert_lang(LANG_DIR / "zh_cn.json", zh)
    insert_lang(LANG_DIR / "en_us.json", en)

    # 校验
    meta = read_json(META_PATH)
    for cfg in PACKS:
        vid = cfg["id"]
        data = read_json(DATA_VEH / f"{vid}.json")
        assert data["ID"] == f"dragonrise_reforge:{vid}"
        model_path = DATA_VEH / f"{vid}.json"
        entry = data["Models"][0]["Model"].split("dragonrise_reforge:", 1)[1]
        assert (DRI / entry).is_file(), entry
        assert (ROOT / "src/main/resources/assets" / "superbwarfare" / "sbw/vehicles" / f"{vid}.json").is_file()
        assert (ROOT / "src/main/resources/assets" / "dragonrise_reforge" / "sbw/vehicles" / f"{vid}.json").is_file()
        assert (RECIPES / f"{vid}.json").is_file()
        if (DRI / "textures/vehicle_icon" / f"{vid}_icon.png").is_file():
            pass
        for key in [f"entity.dragonrise_reforge.{vid}", f"info.dragonrise_reforge.{vid}"]:
            assert read_json(LANG_DIR / "zh_cn.json").get(key)
            assert read_json(LANG_DIR / "en_us.json").get(key)
        for seat in data["Seats"]:
            assert seat["Position"]
    print("finalize done")


if __name__ == "__main__":
    mode = sys.argv[1] if len(sys.argv) > 1 else "prepare"
    if mode == "prepare":
        prepare()
    elif mode == "finalize":
        finalize()
    else:
        raise SystemExit("usage: prepare|finalize")
