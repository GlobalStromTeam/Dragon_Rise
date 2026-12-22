#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""以色列/出口装甲包接入脚本（2026-12-19）。

载具：spyder_aio, vn20, eitan, merkava_mk1, merkava_mk2, merkava_mk3, namer_30

用法：
  python tools/integrate_israel_pack_20261219.py prepare
  gradlew runData --offline
  python tools/integrate_israel_pack_20261219.py rig      # Namer 30 履带
  python tools/integrate_israel_pack_20261219.py finalize
"""
from __future__ import annotations

import copy
import importlib.util
import json
import math
import shutil
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "tools"))

ASSETS = ROOT / "src/main/resources/assets"
DRI = ASSETS / "dragonrise_reforge"
SBW_ASSETS = ASSETS / "superbwarfare"
VEH_DIR = DRI / "models/bedrock/vehicle"
RUNTIME_DIR = VEH_DIR / "runtime"
TEX_DIR = DRI / "textures/entity"
DATA_VEH = ROOT / "src/main/resources/data/dragonrise_reforge/sbw/vehicles"
DATA_SKINS = ROOT / "src/main/resources/data/dragonrise_reforge/sbw/vehicle_skins"
RECIPES = ROOT / "src/main/resources/data/dragonrise_reforge/recipes"
SKIN_ASSETS = DRI / "sbw/vehicle_skins"
LANG_DIR = DRI / "lang"
ART = ROOT / "art"
META_DIR = ROOT / "build/_israel_pack_20261219"
META_PATH = META_DIR / "meta.json"


def _load_prev():
    spec = importlib.util.spec_from_file_location("prev_armor", ROOT / "tools/integrate_armor_pack_20261218.py")
    m = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(m)
    return m


prev = _load_prev()
read_json = prev.read_json
write_json = prev.write_json
r3, r4 = prev.r3, prev.r4
make_obb_bone = prev.make_obb_bone
top_front_point = prev.top_front_point
bone_map = prev.bone_map
bone_vertices = prev.bone_vertices
subtree_names = prev.subtree_names
bounds_of = prev.bounds_of
shoot_pos = prev.shoot_pos
muzzle_offset = prev.muzzle_offset

ICON_AP = "superbwarfare:textures/overlay/vehicle/weapon/icons/ap_shell.png"
ICON_HE = "superbwarfare:textures/overlay/vehicle/weapon/icons/he_shell.png"
ICON_MG = "superbwarfare:textures/overlay/vehicle/weapon/icons/gun_7_62mm.png"
ICON_HMG = "superbwarfare:textures/overlay/vehicle/weapon/icons/gun_12_7mm.png"
ICON_30_AP = "superbwarfare:textures/overlay/vehicle/weapon/icons/cannon_30mm_ap.png"
ICON_30_HE = "superbwarfare:textures/overlay/vehicle/weapon/icons/cannon_30mm_he.png"
ICON_AAM = "dragonrise_reforge:textures/overlay/vehicle/weapon/icons/aam.png"
ICON_FB10 = "dragonrise_reforge:textures/overlay/vehicle/weapon/icons/missile_fb10.png"
ICON_ATGM = "dragonrise_reforge:textures/overlay/vehicle/weapon/icons/atgm.png"
ICON_SPIKE = "dragonrise_reforge:textures/overlay/vehicle/weapon/icons/missile_spike-lr.png"

SND_25MM = copy.deepcopy(prev.SND_25MM)
SND_M240 = copy.deepcopy(prev.SND_M240)
SND_M256 = copy.deepcopy(prev.SND_M256)
SND_M2HB = copy.deepcopy(prev.SND_M2HB)

SND_ZPT99 = {
    "Fire1P": "dragonrise_reforge:zpt99_fire_1p",
    "Fire3P": "dragonrise_reforge:zpt99_fire_3p",
    "Fire3PFar": "dragonrise_reforge:zpt99_fire_3p_far",
    "Fire3PVeryFar": "dragonrise_reforge:zpt99_fire_3p_very_far",
    "Change": "dragonrise_reforge:change_weapon",
    "VehicleReload": "minecraft:intentionally_empty",
    "VehicleReload3p": "minecraft:intentionally_empty",
}

SND_SEEK = {
    "Fire1P": "superbwarfare:bomb_release",
    "Fire3P": "superbwarfare:bomb_release",
    "VehicleReload3p": "minecraft:intentionally_empty",
    "VehicleReloadSoundTime": 0,
    "Change": "dragonrise_reforge:change_weapon",
    "Locking": "superbwarfare:javelin_locking",
    "Locked": "superbwarfare:javelin_locking",
    "VehicleReload": "minecraft:intentionally_empty",
}

# ---------------------------------------------------------------------------
# 精确 OBB 方案（模型像素坐标：x 右，y 上，z 前为负；均按实际网格量取并裁掉天线/桅杆）
# ---------------------------------------------------------------------------
OBB = {
    "spyder_aio": [
        ("CollisionObb", (-23.7, 0.5, -99.1), (23.7, 50.1, 124.6)),
        ("Obb1", (-23.4, 9.5, -99.1), (23.4, 50.0, -45.9)),          # 驾驶室
        ("Obb2", (-28.6, 20.5, -92.7), (28.6, 45.9, -74.0)),        # 车门/侧装甲
        ("Obb3", (-22.0, 22.6, -59.1), (21.7, 46.7, -37.1)),        # 设备舱
        ("Obb4", (-23.7, 13.3, -38.0), (23.7, 32.9, 36.0)),         # 底盘前段
        ("Obb5", (-23.7, 13.3, 36.0), (23.7, 32.9, 124.6)),         # 底盘后段
        ("Obb6", (-21.4, 31.1, -0.9), (20.4, 61.4, 29.8)),          # 发电/设备箱
        ("Obb7", (-17.2, 31.1, -34.4), (17.2, 55.8, -3.8)),         # 雷达底座（不含桅杆）
        ("MainEngineObb1", (-21.1, 8.9, -92.1), (21.1, 30.1, -51.9)),
        ("WheelLeftObb1", (14.8, -0.1, -81.8), (23.6, 23.1, 80.9)),
        ("WheelRightObb1", (-23.6, -0.1, -81.8), (-14.8, 23.1, 80.9)),
        ("TurretObb1", (-21.3, 31.2, 67.6), (21.3, 40.0, 116.6)),    # 发射架回转座
        ("TurretObb2", (-21.6, 34.9, 97.1), (21.6, 102.9, 148.4)),   # 八联装发射筒
    ],
    "vn20": [
        ("CollisionObb", (-35.3, 0.5, -83.1), (35.3, 38.4, 83.7)),
        ("Obb1", (-35.3, 7.7, -83.1), (35.3, 38.4, -18.0)),         # 前车体/楔形装甲/前 ERA/侧裙
        ("Obb2", (-35.3, 5.2, -18.0), (35.3, 38.4, 36.0)),         # 中段车体 + 侧 ERA
        ("Obb3", (-35.3, 5.2, 36.0), (35.3, 38.4, 73.1)),          # 后段车体 + 侧 ERA/护栏
        ("Obb4", (-31.9, 21.7, 69.8), (31.9, 28.1, 83.7)),          # 尾部储物/动力舱上缘
        ("MainEngineObb1", (-24.1, 21.9, 36.0), (24.1, 37.1, 69.1)),
        ("WheelLeftObb1", (19.7, -0.2, -75.7), (31.5, 25.7, 63.5)),
        ("WheelRightObb1", (-31.5, -0.2, -75.7), (-19.7, 25.7, 63.5)),
        ("TurretObb1", (-28.0, 36.9, -9.9), (28.0, 52.7, 36.4)),     # 炮塔（已截掉天线）
    ],
    "eitan": [
        ("CollisionObb", (-28.8, 0.5, -74.1), (28.8, 42.3, 72.4)),
        ("Obb1", (-28.8, 8.7, -74.1), (28.8, 42.3, -12.0)),          # 前车体
        ("Obb2", (-28.8, 8.7, -12.0), (28.8, 42.3, 54.8)),          # 中后车体 + 附加装甲
        ("Obb3", (-25.7, 12.5, 54.7), (25.7, 43.3, 72.4)),          # 尾门/后车体（截掉天线）
        ("Obb4", (-35.3, 29.2, -72.9), (35.3, 47.4, 8.4)),           # 上部车体/两侧顶甲
        ("MainEngineObb1", (-23.6, 9.9, -72.1), (10.1, 40.6, -45.9)),
        ("WheelLeftObb1", (19.0, -0.1, -58.6), (27.3, 23.1, 58.2)),
        ("WheelRightObb1", (-27.3, -0.1, -58.6), (-19.0, 23.1, 58.2)),
        ("TurretObb1", (-25.3, 42.1, -2.6), (25.3, 59.9, 53.2)),
    ],
    "merkava_mk1": [
        ("CollisionObb", (-32.1, 0.5, -63.3), (32.1, 31.4, 67.2)),
        ("Obb1", (-32.1, 6.0, -63.3), (32.1, 31.4, -24.0)),
        ("Obb2", (-32.1, 6.0, -24.0), (32.1, 31.4, 26.0)),
        ("Obb3", (-32.1, 6.0, 26.0), (32.1, 31.4, 67.2)),
        ("MainEngineObb1", (-30.6, 13.9, -62.6), (30.6, 31.1, -27.9)),
        ("WheelLeftObb1", (20.4, -0.1, -58.7), (31.2, 22.3, 64.0)),
        ("WheelRightObb1", (-31.2, -0.1, -58.7), (-20.4, 22.3, 64.0)),
        ("TurretObb1", (-23.6, 29.4, -27.1), (23.6, 51.1, 51.3)),
        ("TurretObb2", (-18.6, 34.7, 35.5), (18.6, 42.4, 64.5)),
    ],
    "merkava_mk2": [
        ("CollisionObb", (-32.1, 0.5, -63.3), (32.1, 31.4, 67.4)),
        ("Obb1", (-32.1, 6.0, -63.3), (32.1, 31.4, -24.0)),
        ("Obb2", (-32.1, 6.0, -24.0), (32.1, 31.4, 26.0)),
        ("Obb3", (-32.1, 6.0, 26.0), (32.1, 31.4, 67.4)),
        ("MainEngineObb1", (-30.6, 13.9, -63.1), (30.6, 31.4, -27.9)),
        ("WheelLeftObb1", (20.4, -0.1, -58.7), (31.2, 22.3, 64.0)),
        ("WheelRightObb1", (-31.2, -0.1, -58.7), (-20.4, 22.3, 64.0)),
        ("TurretObb1", (-23.6, 29.4, -27.1), (23.6, 54.3, 51.3)),
        ("TurretObb2", (-19.5, 30.6, 35.5), (19.5, 43.5, 67.4)),
    ],
    "merkava_mk3": [
        ("CollisionObb", (-31.9, 0.5, -62.7), (31.9, 31.7, 70.0)),
        ("Obb1", (-31.9, 6.0, -62.7), (31.9, 31.7, -24.0)),
        ("Obb2", (-31.9, 6.0, -24.0), (31.9, 31.7, 26.0)),
        ("Obb3", (-31.9, 6.0, 26.0), (31.9, 31.7, 70.0)),
        ("MainEngineObb1", (-31.1, 15.1, -62.7), (31.1, 31.7, -27.9)),
        ("WheelLeftObb1", (20.3, -0.1, -58.5), (31.0, 22.1, 64.0)),
        ("WheelRightObb1", (-31.0, -0.1, -58.5), (-20.3, 22.1, 64.0)),
        ("TurretObb1", (-25.5, 29.4, -25.1), (25.5, 52.1, 52.6)),
        ("TurretObb2", (-20.2, 30.4, 41.7), (20.2, 44.2, 70.5)),
    ],
    "namer_30": [
        ("CollisionObb", (-34.2, 0.5, -74.9), (34.2, 42.8, 71.0)),
        ("Obb1", (-33.8, 13.8, -74.9), (33.8, 42.8, -22.2)),         # 楔形首上装甲
        ("Obb2", (-20.5, 7.7, -22.3), (20.5, 39.0, 43.8)),          # 中央车体
        ("Obb3", (-34.2, 15.3, -22.3), (34.2, 39.0, 43.8)),         # 侧裙/附加装甲
        ("Obb4", (-26.1, 10.0, 43.7), (26.1, 40.0, 69.6)),          # 后车体
        ("Obb5", (30.6, 12.7, -58.8), (34.2, 26.3, 55.5)),          # 左侧裙装甲
        ("Obb6", (-34.2, 12.7, -58.8), (-30.6, 26.3, 55.5)),        # 右侧裙装甲
        ("MainEngineObb1", (-28.1, 12.9, -68.1), (28.1, 38.1, -33.9)),
        ("WheelLeftObb1", (19.7, -0.1, -67.5), (30.7, 24.8, 63.5)),
        ("WheelRightObb1", (-30.7, -0.1, -67.5), (-19.7, 24.8, 63.5)),
        ("TurretObb1", (-26.1, 38.5, -10.3), (26.1, 54.9, 43.4)),
        ("TurretObb2", (-13.3, 47.9, -0.1), (13.3, 56.8, 12.1)),       # 炮塔观瞄组
    ],
}

# 裁剪后的炮塔包围（用于相机锚点）
TURRET_VIEW = {
    "spyder_aio": None,
    "vn20": (-27.9, 27.9, 37.0, 52.6, -9.8, 36.3),
    "eitan": (-25.2, 25.2, 42.2, 59.8, -2.5, 53.1),
    "merkava_mk1": (-23.5, 23.5, 29.5, 51.0, -27.0, 51.2),
    "merkava_mk2": (-23.5, 23.5, 29.5, 54.2, -27.0, 51.2),
    "merkava_mk3": (-25.4, 25.4, 29.5, 52.0, -25.0, 52.5),
    "namer_30": (-26.0, 26.0, 38.6, 54.8, -10.2, 43.3),
}

CFG = {
    "spyder_aio": {
        "id": "spyder_aio", "tracked": False, "base": "spyder", "type": "APC",
        "hp": 260, "mass": 30.0, "energy": 10_000_000,
        "hud_color": "0xFFC700", "container": "il_land",
        "turret_weapons": ["Derby", "Python5"], "pitch_range": [-5, 75],
        "pws": None, "seat_kind": "spyder",
        "passengers": [(0.55, 1.0, 4.9), (-0.55, 1.0, 4.9), (0.0, 0.95, 3.5)],
        "seat1_rel": [-0.15, -0.92, 0.0], "seat1_cam_abs": (0.0, 63.46, 53.7),
        "turret_speed": [4.0, 4.0], "pws_speed": None,
        "engine_sound": "dragonrise_reforge:wheel_loop1",
        "engine_audio": {"idle_rpm": 700, "max_rpm": 2400, "forward_gears": 6, "reverse_gears": 2},
        "engine_info": {"Buoyancy": 0.0, "EnergyCostRate": 32, "WheelRotSpeed": 0.9, "WheelDifferential": -0.3,
                        "MaxForwardSpeedRate": 2.2151, "MaxBackwardSpeedRate": 0.64, "Increment": 0.011,
                        "Decrement": 0.022, "SteeringSpeed": 0.105, "EngineSoundVolume": 0.62},
        "up_step": 1.7, "rotate_offset": 1.6, "inertia": 1.1, "third_cam": [0, 5.4, 13.0],
        "has_decoy": False, "container_type": "Huge",
        "entity_size": (3.2, 4.2), "model": "dragonrise_reforge:models/bedrock/vehicle/spyder_aio.geo.json",
        "terrain": (-23.6, 23.6, -84.0, 84.0),
    },
    "vn20": {
        "id": "vn20", "tracked": True, "runtime": False, "base": "vn20", "type": "APC",
        "hp": 480, "mass": 42.0, "energy": 13_000_000,
        "hud_color": "0xFFC700", "container": "cn_land",
        "turret_weapons": ["Cannon", "MachineGun", "Missile"], "pitch_range": [-8, 60],
        "pws": None, "seat_kind": "vn20",
        "passengers": [(-0.85, 0.9, -1.5), (0.85, 0.9, -1.5), (-0.85, 0.9, -2.3), (0.85, 0.9, -2.3),
                       (-0.85, 0.9, -3.1), (0.85, 0.9, -3.1), (0.0, 0.9, -3.9)],
        "seat1_rel": [-0.15, -0.92, 0.30], "seat1_cam_abs": None,
        "turret_speed": [6.0, 4.0], "pws_speed": None,
        "engine_sound": "dragonrise_reforge:m2a3_engine_loop",
        "engine_audio": {"idle_rpm": 700, "max_rpm": 2600, "forward_gears": 5, "reverse_gears": 2},
        "engine_info": {"Buoyancy": 0.0, "EnergyCostRate": 128, "WheelRotSpeed": 1.25, "WheelDifferential": 0.75,
                        "TrackRotSpeed": 1.85, "TrackDifferential": 0.62, "MaxForwardSpeedRate": 1.55,
                        "MaxBackwardSpeedRate": 0.45, "Increment": 0.006, "Decrement": 0.012,
                        "SteeringSpeed": 0.095, "EngineSoundVolume": 0.64},
        "up_step": 2.1, "rotate_offset": 1.8, "inertia": 1.0, "third_cam": [0, 4.8, 10.8],
        "has_decoy": True, "container_type": "Huge",
        "entity_size": (4.15, 3.3), "model": "dragonrise_reforge:models/bedrock/vehicle/vn20.geo.json",
        "muzzle_override": (-1.6, 41.25, -52.2),
        "terrain": (-31.4, 31.4, -75.6, 63.3),
    },
    "eitan": {
        "id": "eitan", "tracked": False, "base": "eitan", "type": "APC",
        "hp": 360, "mass": 35.0, "energy": 12_000_000,
        "hud_color": "0x00ff66", "container": "il_land",
        "turret_weapons": ["Cannon", "MachineGun", "Missile"], "pitch_range": [-10, 60],
        "pws": None, "seat_kind": "eitan",
        "passengers": [(-0.85, 0.9, -0.5), (0.85, 0.9, -0.5), (-0.85, 0.9, -1.35), (0.85, 0.9, -1.35),
                       (-0.85, 0.9, -2.2), (0.85, 0.9, -2.2), (-0.85, 0.9, -3.05), (0.85, 0.9, -3.05)],
        "seat1_rel": [-0.15, -0.92, 0.30], "seat1_cam_abs": None,
        "turret_speed": [8.0, 5.0], "pws_speed": None,
        "engine_sound": "dragonrise_reforge:wheel_loop1",
        "engine_audio": {"idle_rpm": 700, "max_rpm": 2600, "forward_gears": 6, "reverse_gears": 2},
        "engine_info": {"Buoyancy": 0.0, "EnergyCostRate": 25, "WheelRotSpeed": 0.88, "WheelDifferential": -0.3,
                        "MaxForwardSpeedRate": 2.2151, "MaxBackwardSpeedRate": 0.7384, "Increment": 0.011,
                        "Decrement": 0.021, "SteeringSpeed": 0.095, "EngineSoundVolume": 0.6},
        "up_step": 1.8, "rotate_offset": 1.9, "inertia": 1.15, "third_cam": [0, 4.8, 10.4],
        "has_decoy": True, "container_type": "Huge",
        "entity_size": (3.7, 3.9), "model": "dragonrise_reforge:models/bedrock/vehicle/eitan.geo.json",
        "terrain": (-27.2, 27.2, -58.5, 58.1),
    },
    "merkava_mk1": {
        "id": "merkava_mk1", "tracked": True, "runtime": False, "base": "merkava", "type": "Tank",
        "hp": 480, "mass": 60.0, "energy": 12_000_000,
        "hud_color": "0x00ff66", "container": "il_land",
        "turret_weapons": ["Cannon", "MachineGun"], "pitch_range": [-10, 20],
        "pws": {"yaw": "commander_mg", "pitch": "commander_mg", "orig_parents": {"commander_mg": "turret"}},
        "seat_kind": "tank", "passengers": [(-0.55, 0.86, 2.55), (0.55, 0.86, 2.15)],
        "seat1_rel": [-0.15, -0.92, 0.30], "seat1_cam_abs": None,
        "turret_speed": [3.6, 3.0], "pws_speed": [15.75, 8.47],
        "engine_sound": "dragonrise_reforge:m2a3_engine_loop",
        "engine_audio": {"idle_rpm": 650, "max_rpm": 2400, "forward_gears": 5, "reverse_gears": 2},
        "engine_info": {"Buoyancy": 0.0, "EnergyCostRate": 112, "WheelRotSpeed": 1.25, "WheelDifferential": 0.55,
                        "TrackRotSpeed": 1.65, "TrackDifferential": 0.62, "MaxForwardSpeedRate": 1.18,
                        "MaxBackwardSpeedRate": 0.45, "Increment": 0.006, "Decrement": 0.012,
                        "SteeringSpeed": 0.085, "EngineSoundVolume": 0.66},
        "up_step": 2.25, "rotate_offset": 1.25, "inertia": 0.95, "third_cam": [0, 4.6, 10.4],
        "has_decoy": True, "container_type": "Huge",
        "entity_size": (4.0, 3.3), "model": "dragonrise_reforge:models/bedrock/vehicle/merkava_mk1.geo.json",
        "terrain": (-31.1, 31.1, -58.6, 63.9),
    },
    "merkava_mk2": {
        "id": "merkava_mk2", "tracked": True, "runtime": False, "base": "merkava", "type": "Tank",
        "hp": 520, "mass": 61.0, "energy": 12_000_000,
        "hud_color": "0x00ff66", "container": "il_land",
        "turret_weapons": ["Cannon", "MachineGun"], "pitch_range": [-10, 20],
        "pws": {"yaw": "commander_mg", "pitch": "commander_mg", "orig_parents": {"commander_mg": "turret"}},
        "seat_kind": "tank", "passengers": [(-0.55, 0.86, 2.55), (0.55, 0.86, 2.15)],
        "seat1_rel": [-0.15, -0.92, 0.30], "seat1_cam_abs": None,
        "turret_speed": [3.6, 3.0], "pws_speed": [15.75, 8.47],
        "engine_sound": "dragonrise_reforge:m2a3_engine_loop",
        "engine_audio": {"idle_rpm": 650, "max_rpm": 2400, "forward_gears": 5, "reverse_gears": 2},
        "engine_info": {"Buoyancy": 0.0, "EnergyCostRate": 112, "WheelRotSpeed": 1.25, "WheelDifferential": 0.55,
                        "TrackRotSpeed": 1.65, "TrackDifferential": 0.62, "MaxForwardSpeedRate": 1.30,
                        "MaxBackwardSpeedRate": 0.48, "Increment": 0.006, "Decrement": 0.012,
                        "SteeringSpeed": 0.09, "EngineSoundVolume": 0.66},
        "up_step": 2.25, "rotate_offset": 1.25, "inertia": 0.95, "third_cam": [0, 4.6, 10.4],
        "has_decoy": True, "container_type": "Huge",
        "entity_size": (4.0, 3.3), "model": "dragonrise_reforge:models/bedrock/vehicle/merkava_mk2.geo.json",
        "terrain": (-31.1, 31.1, -58.6, 63.9),
    },
    "merkava_mk3": {
        "id": "merkava_mk3", "tracked": True, "runtime": False, "base": "merkava", "type": "Tank",
        "hp": 580, "mass": 65.0, "energy": 14_000_000,
        "hud_color": "0x00ff66", "container": "il_land",
        "turret_weapons": ["Cannon", "MachineGun"], "pitch_range": [-10, 20],
        "pws": {"yaw": "m2hb", "pitch": "m2hb", "orig_parents": {"m2hb": "barrel"}},
        "seat_kind": "tank", "passengers": [(-0.55, 0.86, 2.55), (0.55, 0.86, 2.15)],
        "seat1_rel": [-0.15, -0.92, 0.30], "seat1_cam_abs": None,
        "turret_speed": [3.8, 3.2], "pws_speed": [15.75, 8.47],
        "engine_sound": "dragonrise_reforge:m2a3_engine_loop",
        "engine_audio": {"idle_rpm": 700, "max_rpm": 2800, "forward_gears": 6, "reverse_gears": 2},
        "engine_info": {"Buoyancy": 0.0, "EnergyCostRate": 125, "WheelRotSpeed": 1.3, "WheelDifferential": 0.55,
                        "TrackRotSpeed": 1.75, "TrackDifferential": 0.64, "MaxForwardSpeedRate": 1.50,
                        "MaxBackwardSpeedRate": 0.55, "Increment": 0.006, "Decrement": 0.012,
                        "SteeringSpeed": 0.09, "EngineSoundVolume": 0.68},
        "up_step": 2.25, "rotate_offset": 1.25, "inertia": 0.95, "third_cam": [0, 4.8, 10.8],
        "has_decoy": True, "container_type": "Huge",
        "entity_size": (4.1, 3.3), "model": "dragonrise_reforge:models/bedrock/vehicle/merkava_mk3.geo.json",
        "terrain": (-30.9, 30.9, -58.4, 63.9),
    },
    "namer_30": {
        "id": "namer_30", "tracked": True, "runtime": True, "base": "namer", "type": "APC",
        "hp": 600, "mass": 65.0, "energy": 14_000_000,
        "hud_color": "0x00ff66", "container": "il_land",
        "turret_weapons": ["Cannon", "MachineGun"], "pitch_range": [-10, 60],
        "pws": None, "seat_kind": "namer",
        "passengers": [(-0.85, 0.85, -1.3), (0.85, 0.85, -1.3), (-0.85, 0.85, -1.9), (0.85, 0.85, -1.9),
                       (-0.85, 0.85, -2.5), (0.85, 0.85, -2.5), (-0.85, 0.85, -3.1), (0.85, 0.85, -3.1)],
        "seat1_rel": [-0.15, -0.92, 0.30], "seat1_cam_abs": None,
        "turret_speed": [8.0, 5.0], "pws_speed": None,
        "engine_sound": "dragonrise_reforge:m2a3_engine_loop",
        "engine_audio": {"idle_rpm": 700, "max_rpm": 2800, "forward_gears": 6, "reverse_gears": 2},
        "engine_info": {"Buoyancy": 0.0, "EnergyCostRate": 130, "WheelRotSpeed": 1.3, "WheelDifferential": 0.55,
                        "TrackRotSpeed": 1.7, "TrackDifferential": 0.64, "MaxForwardSpeedRate": 1.45,
                        "MaxBackwardSpeedRate": 0.55, "Increment": 0.006, "Decrement": 0.012,
                        "SteeringSpeed": 0.09, "EngineSoundVolume": 0.68},
        "up_step": 2.2, "rotate_offset": 1.3, "inertia": 0.95, "third_cam": [0, 4.9, 11.0],
        "has_decoy": True, "container_type": "Huge",
        "entity_size": (4.3, 3.6),
        "model": "dragonrise_reforge:models/bedrock/vehicle/runtime/namer_30.geo.json",
        "terrain": (-30.6, 30.6, -67.4, 63.4),
    },
}

# 模型内已有的轮组/炮塔等名称调整
WHEEL_RENAMES = {
    "vn20": {
        "wheelL9": "wheelL7", "wheelL10": "wheelL1", "wheelL11": "wheelL2", "wheelL12": "wheelL3",
        "wheelL13": "wheelL4", "wheelL14": "wheelL5", "wheelL15": "wheelL6", "wheelL16": "wheelL8",
        "wheelL1": "wheelR1", "wheelL2": "wheelR2", "wheelL3": "wheelR3", "wheelL4": "wheelR4",
        "wheelL5": "wheelR5", "wheelL6": "wheelR6", "wheelL7": "wheelR7", "wheelL8": "wheelR8",
    },
    "namer_30": {
        "endWheelL1": "wheelLEnd1", "endWheelL2": "wheelLEnd2",
        "endWheelR1": "wheelREnd1", "endWheelR2": "wheelREnd2",
    },
}


def reset_sources():
    """把 SPYDER / VN20 从美术原件重置为干净源模型，并确保 7 车贴图就位。"""
    spyder_geo = ART / "spyder_aio/spyder_aio.geo.json"
    spyder_tex = ART / "spyder_aio/spyder_aio.png"
    assert spyder_geo.is_file() and spyder_tex.is_file(), "缺少 SPYDER 美术原件"
    shutil.copyfile(spyder_geo, VEH_DIR / "spyder_aio.geo.json")
    shutil.copyfile(spyder_tex, TEX_DIR / "spyder_aio.png")

    # VN20：从 bbmodel 重新转换
    import bbmodel_cubes_to_geo as conv
    conv.convert(ART / "vn20/vn20_desert.bbmodel", VEH_DIR / "vn20.geo.json", "geometry.vn20")
    shutil.copyfile(ART / "vn20/vn20_desert.png", TEX_DIR / "vn20.png")
    shutil.copyfile(ART / "vn20/vn20_jungle.png", TEX_DIR / "vn20_jungle.png")

    for vid in ("eitan", "merkava_mk1", "merkava_mk2", "merkava_mk3", "namer_30"):
        assert (VEH_DIR / f"{vid}.geo.json").is_file(), f"缺少源模型 {vid}"
        assert (TEX_DIR / f"{vid}.png").is_file(), f"缺少贴图 {vid}"


def normalize_model(cfg, doc):
    geom = doc["minecraft:geometry"][0]
    prev.restore_and_strip_helpers(geom, cfg)
    vid = cfg["id"]
    by = bone_map(geom)
    if vid == "spyder_aio":
        # 将后部发射架包装成 turret/barrel 骨骼链：turret 负责回转，barrel 负责俯仰
        assert "cradle" in by and "launcher" in by, "SPYDER 缺少 cradle/launcher"
        cradle_p = list(by["cradle"]["pivot"])
        launcher_p = list(by["launcher"]["pivot"])
        geom["bones"].append({"name": "turret", "parent": "base", "pivot": cradle_p})
        geom["bones"].append({"name": "barrel", "parent": "turret", "pivot": launcher_p})
        by["cradle"]["parent"] = "turret"
        by["launcher"]["parent"] = "barrel"
    elif vid == "vn20":
        # 转换后的 bbmodel：vn20 根组 -> base；炮塔挂到 body 下；barrier -> barrel
        by["vn20"]["name"] = "base"
        for b in geom["bones"]:
            if b.get("parent") == "vn20":
                b["parent"] = "base"
        by = bone_map(geom)
        if by["turret"].get("parent") != "body":
            by["turret"]["parent"] = "body"
        if "barrier" in by:
            by["barrier"]["name"] = "barrel"
            by = bone_map(geom)
        by["barrel"]["parent"] = "turret"
        by["barrel"]["pivot"] = [0.0, 41.0, -2.0]  # 主炮耳轴
        # 侧面履带名与左右统一：trackL3 在 +X，trackL2 在 -X
        if "trackL3" in by and "trackL" not in by:
            by["trackL3"]["name"] = "trackL"
            by = bone_map(geom)
        if "trackL2" in by and "trackR" not in by:
            by["trackL2"]["name"] = "trackR"
            by = bone_map(geom)
        if "trackL" in by:
            by["trackL"]["parent"] = "base"
        if "trackR" in by:
            by["trackR"]["parent"] = "base"
        if "wheel" in by:
            by["wheel"]["parent"] = "base"
        if "track" in by:
            by["track"]["parent"] = "base"
    # 轮组改名（VN20 在新转换模型上执行；Namer 仅首次执行）
    mapping = WHEEL_RENAMES.get(vid)
    if mapping:
        # VN20 仅当仍存在 vn20 迁移标记（旧名集合）时执行；Namer 仅当 endWheel 存在
        if vid == "vn20":
            do = any(n in {b["name"] for b in geom["bones"]} for n in ("wheelL9", "wheelL10"))
        else:
            do = any(n in {b["name"] for b in geom["bones"]} for n in mapping)
        if do:
            prev.rename_wheels(geom, mapping)
    pws_info = prev.apply_pws(geom, cfg) if cfg.get("pws") else None
    return pws_info


def add_anchors_and_obb(cfg, geom, pws_info):
    vid = cfg["id"]
    by = bone_map(geom)
    turret_p = [float(v) for v in by["turret"]["pivot"]]
    barrel_p = [float(v) for v in by["barrel"]["pivot"]]

    # OBB 骨骼
    obb_bones = [{"name": "Obb", "parent": "root", "pivot": [0, 0, 0]}]
    for name, mn, mx in OBB[vid]:
        obb_bones.append(make_obb_bone(name, mn, mx))
    obb_bones.append({"name": "Build", "parent": "Obb", "pivot": [0, 0, 0]})

    # 炮塔观察相机锚点
    if cfg.get("seat1_cam_abs") is not None:
        cam_abs = list(cfg["seat1_cam_abs"])
    else:
        x0, x1, y0, y1, z0, z1 = TURRET_VIEW[vid]
        cam_abs = [(x0 + x1) * 0.5, y1 + 2.0, (z0 + z1) * 0.5]
    cam_rel = [
        (cam_abs[0] - turret_p[0]) / 16.0,
        (cam_abs[1] - turret_p[1]) / 16.0,
        -(cam_abs[2] - turret_p[2]) / 16.0,
    ]

    def px_from_mc(mc, eye=True):
        return [mc[0] * 16.0, (mc[1] + (1.61 if eye else 0.0)) * 16.0, -mc[2] * 16.0]

    seat1_rel = cfg["seat1_rel"]
    seat1_anchor = [
        turret_p[0] + seat1_rel[0] * 16.0,
        turret_p[1] + (seat1_rel[1] + 1.61) * 16.0,
        turret_p[2] - seat1_rel[2] * 16.0,
    ]
    seats = [{"transform": "turret", "rel": seat1_rel, "anchor": seat1_anchor}]
    if pws_info:
        yaw_p = pws_info["yaw_pivot"]
        seats.append({
            "transform": "weapon",
            "rel": [0.0, -0.94, 0.0],
            "anchor": [yaw_p[0], yaw_p[1] + (1.61 - 0.94) * 16.0, yaw_p[2]],
        })
    for pos in cfg["passengers"]:
        seats.append({"transform": "vehicle", "rel": list(pos), "anchor": px_from_mc(pos)})

    seat_bones = []
    for idx, s in enumerate(seats, 1):
        seat_bones.append({"name": f"SeatsPos{idx}", "parent": "Obb", "pivot": [r4(v) for v in s["anchor"]]})
    cam_bone = {"name": "SeatsCameraPos1", "parent": "turret", "pivot": [r4(v) for v in cam_abs]}

    # 地形四角
    t_mn_x, t_mx_x, t_mn_z, t_mx_z = cfg["terrain"]
    pad = 2.0
    corners = [
        (t_mx_x + pad, 0.0, t_mn_z + pad),
        (t_mn_x - pad, 0.0, t_mn_z + pad),
        (t_mx_x + pad, 0.0, t_mx_z - pad),
        (t_mn_x - pad, 0.0, t_mx_z - pad),
    ]
    terrain_bones = [
        {"name": f"TerrainCompatPos{i}", "parent": "Obb", "pivot": [r4(v) for v in c]}
        for i, c in enumerate(corners, 1)
    ]
    geom["bones"].extend(obb_bones + seat_bones + [cam_bone] + terrain_bones)
    names = [b["name"] for b in geom["bones"]]
    assert len(names) == len(set(names)), f"{vid} duplicate bones"

    # 主炮口 / 顶置武器站炮口
    muzzle_bone = cfg.get("muzzle_bone", "barrel")
    if vid != "spyder_aio":
        if cfg.get("muzzle_override"):
            main_muzzle = list(cfg["muzzle_override"])
        else:
            main_muzzle = top_front_point(geom, muzzle_bone)
        main_shoot = muzzle_offset(main_muzzle, barrel_p)
    else:
        main_muzzle, main_shoot = None, None
    roof_muzzle = roof_shoot = None
    if pws_info:
        roof_muzzle = top_front_point(geom, "passengerWeaponStationPitch")
        roof_shoot = muzzle_offset(roof_muzzle, pws_info["pitch_pivot"])

    # 导弹发射点位（Barrel 局部坐标）
    special_shoot = None
    if vid == "eitan":
        pb = barrel_p
        special_shoot = [
            round((-0.20 - pb[0]) / 16.0, 4), round((52.6 - pb[1]) / 16.0, 4), round(-(30.7 - pb[2]) / 16.0, 4)
        ]
    elif vid == "vn20":
        pb = barrel_p
        special_shoot = [
            round((24.2 - pb[0]) / 16.0, 4), round((43.4 - pb[1]) / 16.0, 4), round(-(4.4 - pb[2]) / 16.0, 4)
        ]

    return {
        "id": vid,
        "turret_pivot": turret_p,
        "barrel_pivot": barrel_p,
        "pws": pws_info,
        "seat1_rel": [r3(v) for v in seat1_rel],
        "seat1_cam_rel": [r3(v) for v in cam_rel],
        "seats": seats,
        "main_muzzle": main_muzzle,
        "main_shoot": main_shoot,
        "roof_muzzle": roof_muzzle,
        "roof_shoot": roof_shoot,
        "special_shoot": special_shoot,
        "terrain_px": [list(c) for c in corners],
    }


# ---------------------------------------------------------------------------
# 武器
# ---------------------------------------------------------------------------

def missile_block(name, projectile, icon, mag, reload, damage, edmg, erad, velocity,
                  seek_range, seek_angle, seek_time, positions, color="0xFFC700", zoom=4):
    return {
        "AmmoType": "superbwarfare:medium_anti_air_missile" if projectile != "superbwarfare:javelin_missile"
        else "superbwarfare:medium_anti_ground_missile",
        "Icon": icon,
        "DefaultZoom": zoom,
        "DefaultFireMode": "Semi",
        "AvailableFireModes": "Semi",
        "Magazine": mag,
        "EmptyReloadTime": reload,
        "Projectile": projectile,
        "Name": name,
        "Damage": damage,
        "ExplosionDamage": edmg,
        "ExplosionRadius": erad,
        "Velocity": velocity,
        "Gravity": 0.05,
        "RecoilTime": 18,
        "RecoilForce": 0.45,
        "SeekWeaponInfo": {
            "SeekDirection": "Barrel",
            "SeekRange": seek_range,
            "SeekAngle": seek_angle,
            "SeekTime": seek_time,
            "MinTargetHeight": 2,
            "MinTargetSize": 0.1,
            "OnlyLockEntity": True,
        },
        "ShootPos": {
            "Transform": "Barrel",
            "Positions": positions,
            "Directions": ["Barrel"] * len(positions),
            "ViewDirection": "Barrel",
        },
        "SoundInfo": copy.deepcopy(SND_SEEK),
        "SoundRadius": 10,
        "CrosshairColor": color,
        "Crosshair": "@VehicleCommonSeekMissile",
    }


def build_weapons(cfg, meta):
    vid = cfg["id"]
    color = cfg["hud_color"]
    w = {}
    if vid in ("merkava_mk1", "merkava_mk2"):
        c = prev.tank_cannon("dragonrise_reforge:M111", 49.0, 420, 100, 4, "dragonrise_reforge:M152",
                             24.0, 260, 140, 9, meta["main_shoot"], ap_edmg=80, ap_erad=4)
        c["SoundInfo"] = copy.deepcopy(SND_M256)
        c["CrosshairColor"] = color
        c["Name"] = "dragonrise_reforge:M111"
        c["AmmoType"][1]["Override"]["Name"] = "dragonrise_reforge:M152"
        w["Cannon"] = c
        w["MachineGun"] = prev.mg762("dragonrise_reforge:FN_MAG", meta["main_shoot"], rpm=700, mag=600, reload=160)
        w["MachineGun"]["CrosshairColor"] = color
        w["MachineGun"]["SoundInfo"] = copy.deepcopy(SND_M240)
        roof = prev.mg762("dragonrise_reforge:FN_MAG", meta["roof_shoot"], transform="WeaponStationBarrel",
                          rpm=700, mag=200, reload=120, roof=True)
        roof["CrosshairColor"] = color
        roof["SoundInfo"] = copy.deepcopy(SND_M240)
        w["PassengerMachineGun"] = roof
        w["PassengerMachineGun"]["SoundInfo"]["VehicleReload"] = "dragonrise_reforge:coax_reload_8s"
    elif vid == "merkava_mk3":
        c = prev.tank_cannon("dragonrise_reforge:M321", 56.0, 500, 115, 4.5, "dragonrise_reforge:M339",
                             26.0, 300, 170, 11, meta["main_shoot"], ap_edmg=80, ap_erad=4)
        c["SoundInfo"] = copy.deepcopy(SND_M256)
        c["CrosshairColor"] = color
        c["Name"] = "dragonrise_reforge:M321"
        c["AmmoType"][1]["Override"]["Name"] = "dragonrise_reforge:M339"
        w["Cannon"] = c
        w["MachineGun"] = prev.mg762("dragonrise_reforge:FN_MAG", meta["main_shoot"], rpm=700, mag=600, reload=160)
        w["MachineGun"]["CrosshairColor"] = color
        w["MachineGun"]["SoundInfo"] = copy.deepcopy(SND_M240)
        roof = prev.hmg127_m2hb(meta["roof_shoot"])
        roof["Icon"] = ICON_HMG
        roof["Name"] = "dragonrise_reforge:M2HB"
        roof["CrosshairColor"] = color
        roof["SoundInfo"] = copy.deepcopy(SND_M2HB)
        w["PassengerMachineGun"] = roof
    elif vid in ("eitan", "namer_30"):
        ac = prev.autocannon_20(
            "dragonrise_reforge:30mm_mk258_apfsds", ICON_30_AP, "dragonrise_reforge:30mm_mk258_he", ICON_30_HE,
            200, 49.3333, 65, 8, 2, 36.0, 15, 18, 5, 200, 100, meta["main_shoot"],
            color=color, crosshair="@VehicleUsApc")
        ac["HeatPerShoot"] = 3.2
        ac["NaturalCooldown"] = 1
        ac["ProjectileLife"] = 40
        ac["Spread"] = 0.167
        ac["RecoilTime"] = 31
        ac["RecoilForce"] = 0.1
        ac["SoundInfo"] = copy.deepcopy(SND_25MM)
        ac["SoundRadius"] = 24
        w["Cannon"] = ac
        mg = prev.mg762("dragonrise_reforge:FN_MAG", meta["main_shoot"], rpm=700, mag=600, reload=160)
        mg["CrosshairColor"] = color
        mg["SoundInfo"] = copy.deepcopy(SND_M240)
        w["MachineGun"] = mg
        if vid == "eitan":
            ms = missile_block("dragonrise_reforge:Spike_LR2", "superbwarfare:javelin_missile", ICON_SPIKE,
                               2, 220, 450, 90, 4, 6.0, 320, 12, 15,
                               [[round(-0.20, 4), meta["special_shoot"][1], meta["special_shoot"][2]],
                                [round(0.20, 4), meta["special_shoot"][1], meta["special_shoot"][2]]],
                               color=color, zoom=4)
            ms["AmmoType"] = [
                {"Ammo": "superbwarfare:medium_anti_ground_missile", "ShouldUnload": False},
                {"Ammo": "superbwarfare:medium_anti_ground_missile", "ShouldUnload": False,
                 "Override": {"Name": "dragonrise_reforge:Spike_LR2",
                              "SeekWeaponInfo": {"SeekDirection": "Barrel", "SeekRange": 320, "SeekAngle": 20,
                                                 "SeekTime": 20, "MaxTargetHeight": 32, "MinTargetSize": 0.9,
                                                 "OnlyLockBlock": True}}},
            ]
            ms["HeatPerShoot"] = 0.5
            ms["Spread"] = 0.5
            ms["RPM"] = 10
            ms["Crosshair"] = "@VehicleCommonMissile"
            ms["SoundInfo"] = {"Fire1P": "superbwarfare:bmp_2_missile_fire_1p",
                               "Fire3P": "superbwarfare:bmp_2_missile_fire_3p",
                               "VehicleReload3p": "minecraft:intentionally_empty",
                               "VehicleReloadSoundTime": 0, "Change": "dragonrise_reforge:change_weapon",
                               "VehicleReload": "minecraft:intentionally_empty"}
            ms["SoundRadius"] = 12
            w["Missile"] = ms
    elif vid == "vn20":
        ac = prev.autocannon_20(
            "dragonrise_reforge:30mm_zpt99_apds", ICON_30_AP, "dragonrise_reforge:30mm_zpt99_he", ICON_30_HE,
            330, 37.3333, 65, 8, 2, 33.0, 16, 20, 5, 250, 80, meta["main_shoot"],
            color=color, crosshair="@VehicleUsApc")
        ac["HeatPerShoot"] = 3.2
        ac["NaturalCooldown"] = 1
        ac["ProjectileLife"] = 40
        ac["RecoilTime"] = 31
        ac["RecoilForce"] = 0.1
        ac["Spread"] = 0.25
        ac["SoundInfo"] = copy.deepcopy(SND_ZPT99)
        ac["SoundRadius"] = 24
        w["Cannon"] = ac
        mg = prev.mg762("dragonrise_reforge:Type86_762", meta["main_shoot"], rpm=750, mag=500, reload=160)
        mg["CrosshairColor"] = color
        mg["SoundInfo"] = copy.deepcopy(SND_M240)
        w["MachineGun"] = mg
        ms = missile_block("dragonrise_reforge:HJ12", "superbwarfare:javelin_missile", ICON_ATGM,
                           2, 180, 500, 80, 4, 6.0, 260, 15, 15, [meta["special_shoot"]], color=color, zoom=4)
        ms["AmmoType"] = "superbwarfare:medium_anti_ground_missile"
        ms["RPM"] = 20
        ms["HeatPerShoot"] = 0.5
        ms["Crosshair"] = "@VehicleCommonMissile"
        ms["SoundInfo"] = {"Fire1P": "superbwarfare:bmp_2_missile_fire_1p",
                           "Fire3P": "superbwarfare:bmp_2_missile_fire_3p",
                           "VehicleReload3p": "minecraft:intentionally_empty",
                           "VehicleReloadSoundTime": 0, "Change": "dragonrise_reforge:change_weapon",
                           "VehicleReload": "minecraft:intentionally_empty"}
        ms["SoundRadius"] = 12
        w["Missile"] = ms
    elif vid == "spyder_aio":
        derby_pos = [[round(x, 4), 0.15, 2.2] for x in (-0.75, -0.25, 0.25, 0.75)]
        python_pos = [[round(x, 4), 0.15, 2.2] for x in (-0.75, -0.25, 0.25, 0.75)]
        w["Derby"] = missile_block("dragonrise_reforge:Derby", "superbwarfare:ru_9m336_missile", ICON_FB10,
                                   4, 260, 110, 180, 5, 12.0, 384, 22, 20, derby_pos, color=color)
        w["Python5"] = missile_block("dragonrise_reforge:Python5", "superbwarfare:fim_92_missile", ICON_AAM,
                                     4, 220, 100, 170, 4, 11.0, 224, 48, 15, python_pos, color=color)
    return w


# ---------------------------------------------------------------------------
# 座位与数据
# ---------------------------------------------------------------------------

def make_seats(cfg, meta):
    vid = cfg["id"]
    color = cfg["hud_color"]
    thermal = True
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
        "Sensitivity": [0.54, 0.75, 0.9] if vid != "spyder_aio" else [0.45, 0.65, 0.85],
        "HasThermalImaging": thermal,
    }
    seats = [seat1]
    if meta["pws"]:
        seats.append({
            "HidePassenger": True,
            "Transform": "WeaponStation",
            "Position": [0.0, -0.94, 0.0],
            "Weapons": ["PassengerMachineGun"],
            "CameraPos": {"Transform": "WeaponStation", "Direction": "WeaponStationBarrel"},
            "OverlayTexture": "dragonrise_reforge:textures/overlay/vehicle/hud/testcroos2.png",
            "CanRotateHead": False,
            "MinPitch": -8,
            "MaxPitch": 60,
            "Sensitivity": [0.57, 0.75, 0.9],
            "HasThermalImaging": thermal,
        })
    turret_mc = [meta["turret_pivot"][0] / 16.0, meta["turret_pivot"][1] / 16.0, -meta["turret_pivot"][2] / 16.0]
    for pos in cfg["passengers"]:
        zoom = [r3(pos[0] - turret_mc[0]), r3(pos[1] + 1.61 - turret_mc[1]), r3(pos[2] - turret_mc[2])]
        seats.append({
            "Transform": "Vehicle",
            "IsEnclosed": True,
            "BanHand": True,
            "HidePassenger": True,
            "Position": [r3(v) for v in pos],
            "CameraPos": {
                "UseFixedCameraPos": False,
                "Transform": "Turret",
                "Direction": "Barrel",
                "ZoomPosition": zoom,
            },
        })
    return seats


def obb_list_from_cfg(vid):
    out = []
    for name, mn, mx in OBB[vid]:
        pos = [r3((mn[i] + mx[i]) * 0.5 / 16.0) for i in range(3)]
        pos[2] = -pos[2]
        size = [r3((mx[i] - mn[i]) / 32.0) for i in range(3)]
        e = {"Size": size, "Position": pos}
        if name.startswith("MainEngineObb"):
            e["Part"] = "MainEngine"
        elif name.startswith("WheelLeftObb"):
            e["Part"] = "WheelLeft"
        elif name.startswith("WheelRightObb"):
            e["Part"] = "WheelRight"
        elif name.startswith("TurretObb"):
            e["Part"] = "Turret"
            e["Transform"] = "Turret"
            e["Rotation"] = "Turret"
        elif "CollisionObb" in name:
            e["Part"] = "Collision"
        out.append(e)
    return out


def build_vehicle(cfg, meta):
    vid = cfg["id"]
    terrain = []
    for c in meta["terrain_px"]:
        terrain.append([r3(c[0] / 16.0), 0.0, r3(-c[2] / 16.0)])
    data = {
        "ID": f"dragonrise_reforge:{vid}",
        "Type": cfg["type"],
        "HudType": "@Land",
        "EngineType": "Track" if cfg["tracked"] else "Wheel",
        "MaxHealth": cfg["hp"],
        "MaxEnergy": cfg["energy"],
        "Mass": cfg["mass"],
        "UpStep": cfg["up_step"],
        "RotateOffsetHeight": cfg["rotate_offset"],
        "InertiaRotateRate": cfg["inertia"],
        "ThirdPersonCameraPos": cfg["third_cam"],
        "EngineSound": cfg["engine_sound"],
        "HornSound": "superbwarfare:truck_horn",
        "ContainerIcon": f"dragonrise_reforge:textures/gui/vehicle/type/{cfg['container']}.png",
        "VehicleIcon": f"dragonrise_reforge:textures/vehicle_icon/{vid}_icon.png",
        "VehicleContainerType": cfg["container_type"],
        "EngineAudio": cfg["engine_audio"],
        "EngineInfo": cfg["engine_info"],
        "Seats": make_seats(cfg, meta),
        "Weapons": build_weapons(cfg, meta),
        "DamageModifiers": copy.deepcopy(prev.DMG_TANK if cfg["hp"] >= 300 else prev.DMG_LIGHT),
        "DestroyInfo": {
            "ParticleType": "Huge", "ExplosionDamage": 220 if cfg["hp"] >= 300 else 140,
            "ExplosionRadius": 14 if cfg["hp"] >= 300 else 9, "SympatheticDetonation": True,
            "SympatheticDetonationForce": 1.3, "SympatheticDetonationChance": 0.3,
        },
        "OBB": obb_list_from_cfg(vid),
        "TerrainCompat": terrain,
        "TurretControllerIndex": 0,
        "TurretPos": [r3(v) for v in [meta["turret_pivot"][0] / 16.0, meta["turret_pivot"][1] / 16.0,
                                      -meta["turret_pivot"][2] / 16.0]],
        "BarrelPos": [
            r3((meta["barrel_pivot"][0] - meta["turret_pivot"][0]) / 16.0),
            r3((meta["barrel_pivot"][1] - meta["turret_pivot"][1]) / 16.0),
            r3(-(meta["barrel_pivot"][2] - meta["turret_pivot"][2]) / 16.0),
        ],
        "TurretTurnSpeed": cfg["turret_speed"],
        "TurretPitchRange": cfg["pitch_range"],
        "HUDColor": cfg["hud_color"],
        "HasDecoy": cfg["has_decoy"],
        "CollisionLevel": copy.deepcopy(prev.COLLISION_TANK if cfg["hp"] >= 300 else prev.COLLISION_LIGHT),
        "Model": {"Model": cfg["model"], "Texture": f"dragonrise_reforge:textures/entity/{vid}.png"},
        "Models": [{"Model": cfg["model"], "Texture": f"dragonrise_reforge:textures/entity/{vid}.png"}],
    }
    if meta["pws"]:
        yaw_p = meta["pws"]["yaw_pivot"]
        pitch_p = meta["pws"]["pitch_pivot"]
        data["PassengerWeaponStationPos"] = [
            r3((yaw_p[0] - meta["turret_pivot"][0]) / 16.0),
            r3((yaw_p[1] - meta["turret_pivot"][1]) / 16.0),
            r3(-(yaw_p[2] - meta["turret_pivot"][2]) / 16.0),
        ]
        data["PassengerWeaponStationBarrelPos"] = [
            r3((pitch_p[0] - yaw_p[0]) / 16.0), r3((pitch_p[1] - yaw_p[1]) / 16.0),
            r3(-(pitch_p[2] - yaw_p[2]) / 16.0),
        ]
        data["PassengerWeaponStationTurnSpeed"] = cfg["pws_speed"]
        data["PassengerWeaponStationPitchRange"] = [-8, 60]
    return data


# ---------------------------------------------------------------------------
# 资源写入：配方 / 皮肤 / 图标
# ---------------------------------------------------------------------------

RECIPE = {
    "spyder_aio": ["12 #forge:storage_blocks/steel", "2 superbwarfare:medium_armament_module",
                   "2 superbwarfare:medium_battery_pack", "8 superbwarfare:wheel", "superbwarfare:large_motor",
                   "3 superbwarfare:armor_plate", "2 minecraft:observer"],
    "vn20": ["10 #forge:storage_blocks/steel", "2 superbwarfare:medium_armament_module",
             "superbwarfare:medium_battery_pack", "2 superbwarfare:track", "superbwarfare:large_motor",
             "5 superbwarfare:armor_plate", "minecraft:observer"],
    "eitan": ["9 #forge:storage_blocks/steel", "2 superbwarfare:medium_armament_module",
              "superbwarfare:medium_battery_pack", "8 superbwarfare:wheel", "superbwarfare:large_motor",
              "4 superbwarfare:armor_plate", "2 minecraft:chest"],
    "merkava_mk1": ["10 #forge:storage_blocks/steel", "superbwarfare:heavy_armament_module",
                    "superbwarfare:large_battery_pack", "2 superbwarfare:track", "superbwarfare:large_motor",
                    "5 superbwarfare:armor_plate", "2 minecraft:chest"],
    "merkava_mk2": ["11 #forge:storage_blocks/steel", "superbwarfare:heavy_armament_module",
                    "superbwarfare:large_battery_pack", "2 superbwarfare:track", "superbwarfare:large_motor",
                    "6 superbwarfare:armor_plate", "2 minecraft:chest"],
    "merkava_mk3": ["13 #forge:storage_blocks/steel", "superbwarfare:heavy_armament_module",
                    "2 superbwarfare:large_battery_pack", "2 superbwarfare:track", "2 superbwarfare:large_motor",
                    "7 superbwarfare:armor_plate", "2 minecraft:chest", "minecraft:observer"],
    "namer_30": ["13 #forge:storage_blocks/steel", "2 superbwarfare:medium_armament_module",
                 "2 superbwarfare:large_battery_pack", "2 superbwarfare:track", "2 superbwarfare:large_motor",
                 "7 superbwarfare:armor_plate", "3 minecraft:chest", "minecraft:observer"],
}


def write_recipes():
    for vid, inputs in RECIPE.items():
        write_json(RECIPES / f"{vid}.json", {
            "type": "superbwarfare:vehicle_assembling", "category": "land", "inputs": inputs,
            "result": {"entity": f"dragonrise_reforge:{vid}"},
        })


def make_israel_type_icon():
    """32x32 以色列载具类型图标：国旗底 + 坦克剪影（复用 us_land 的坦克像素）。"""
    base = DRI / "textures/gui/vehicle/type"
    us = Image.open(base / "us_land.png").convert("RGBA")
    im = Image.new("RGBA", (32, 32), (255, 255, 255, 255))
    d = ImageDraw.Draw(im)
    # 白底、上下蓝条
    d.rectangle([0, 0, 31, 31], fill=(255, 255, 255, 255))
    d.rectangle([0, 4, 31, 8], fill=(0, 56, 184, 255))
    d.rectangle([0, 23, 31, 27], fill=(0, 56, 184, 255))
    # 大卫之星
    d.polygon([(16, 9), (20, 16), (11, 16)], fill=(0, 56, 184, 255))
    d.polygon([(16, 22), (11, 15), (20, 15)], fill=(0, 56, 184, 255))
    d.polygon([(16, 10), (19, 15), (13, 15)], fill=(255, 255, 255, 255))
    d.polygon([(16, 21), (13, 16), (19, 16)], fill=(255, 255, 255, 255))
    # 坦克剪影：从 us_land 提取深色/白色轮廓像素（仅使用中央区域）
    us_px = us.load()
    im_px = im.load()
    for y in range(12, 24):
        for x in range(6, 26):
            r, g, b, a = us_px[x, y]
            if a > 80 and (r > 225 and g > 225 and b > 225):
                im_px[x, y] = (25, 25, 25, 255)
            elif a > 80 and (r < 60 and g < 60 and b < 60):
                im_px[x, y] = (255, 255, 255, 255)
    # 重新画短蓝条确保坦克上下清晰
    im.save(base / "il_land.png")
    print("type icon -> il_land.png")


def write_skins():
    skins = {
        "vn20": {
            "Skins": [{
                "Id": "jungle", "Name": "丛林迷彩", "Description": "VN20 丛林数码迷彩涂装",
                "Texture": "dragonrise_reforge:textures/entity/vn20_jungle.png", "Priority": 0,
            }]
        }
    }
    for vid, data in skins.items():
        for p in (DATA_SKINS / f"{vid}.json", SKIN_ASSETS / f"{vid}.json"):
            write_json(p, data, pretty=True)


def prepare():
    META_DIR.mkdir(parents=True, exist_ok=True)
    (VEH_DIR / "runtime").mkdir(parents=True, exist_ok=True)
    DATA_VEH.mkdir(parents=True, exist_ok=True)
    RESET_MARKER = None
    reset_sources()
    write_recipes()
    write_skins()
    make_israel_type_icon()
    meta_all = {}
    for vid, cfg in CFG.items():
        geo_path = VEH_DIR / f"{vid}.geo.json"
        doc = read_json(geo_path)
        geom = doc["minecraft:geometry"][0]
        pws_info = normalize_model(cfg, doc)
        meta = add_anchors_and_obb(cfg, geom, pws_info)
        # 去掉残留 normals，避免 datagen 并发写锁
        for b in geom["bones"]:
            pm = b.get("poly_mesh")
            if pm and "normals" in pm:
                pm.pop("normals", None)
        write_json(geo_path, doc, pretty=False)
        data = build_vehicle(cfg, meta)
        write_json(DATA_VEH / f"{vid}.json", data, pretty=False)
        meta_all[vid] = meta
        print(f"prepare {vid}: seats={len(data['Seats'])} weapons={list(data['Weapons'])} "
              f"obb={len(data['OBB'])} shoot={meta['main_shoot']} roof={meta['roof_shoot']} special={meta['special_shoot']}")
    write_json(META_PATH, meta_all, pretty=True)
    print(f"prepare done -> {META_PATH}")


def rig():
    spec = importlib.util.spec_from_file_location("rig_tracks", ROOT / "tools/rig_armor_pack_tracks_20261218.py")
    m = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(m)
    m.rig_model("namer_30", "namer_30")


# ---------------------------------------------------------------------------
# 本地化 / 选项检查
# ---------------------------------------------------------------------------
ENTITY_LANG = {
    "spyder_aio": ("SPYDER AiO 防空系统", "SPYDER AiO Air Defense System"),
    "vn20": ("VN20 重型步兵战车", "VN20 Heavy IFV"),
    "eitan": ("Eitan 8×8 步兵战车", "Eitan 8×8 IFV"),
    "merkava_mk1": ("梅卡瓦 Mk.1 主战坦克", "Merkava Mk.1 MBT"),
    "merkava_mk2": ("梅卡瓦 Mk.2 主战坦克", "Merkava Mk.2 MBT"),
    "merkava_mk3": ("梅卡瓦 Mk.3 主战坦克", "Merkava Mk.3 MBT"),
    "namer_30": ("纳梅尔 30 重型步兵战车", "Namer 30 Heavy IFV"),
}
INFO_LANG = {
    "spyder_aio": ("泰特拉 8×8 底盘的全合一防空系统，集成相控阵雷达与八联装 Derby / Python-5 拦截弹。",
                   "Tatra 8x8 all-in-one air defense system with radar and eight Derby / Python-5 interceptors."),
    "vn20": ("基于主战坦克底盘的重型步兵战车，配备 30mm 机关炮、7.62mm 同轴机枪和 HJ-12 反坦克导弹。",
             "Heavy IFV on an MBT chassis with a 30mm autocannon, 7.62mm coax and HJ-12 ATGM."),
    "eitan": ("以色列 8×8 轮式步兵战车，装备 30mm 无人炮塔、7.62mm 同轴机枪与 Spike LR2 反坦克导弹。",
              "Israeli 8x8 wheeled IFV with a 30mm unmanned turret, 7.62mm coax and Spike LR2 ATGM."),
    "merkava_mk1": ("梅卡瓦系列初代主战坦克，前置动力舱、105mm M68 主炮与车顶 7.62mm 机枪。",
                    "First-generation Merkava MBT with a front-mounted engine, 105mm M68 gun and roof 7.62mm MG."),
    "merkava_mk2": ("梅卡瓦 Mk.2 主战坦克，强化附加装甲与车顶武器站，主炮为 105mm M68。",
                    "Merkava Mk.2 MBT with improved add-on armor, roof weapon station and 105mm M68 gun."),
    "merkava_mk3": ("梅卡瓦 Mk.3 主战坦克，换装 120mm MG251 滑膛炮与车顶 M2HB 重机枪。",
                    "Merkava Mk.3 MBT armed with a 120mm MG251 smoothbore gun and roof M2HB heavy MG."),
    "namer_30": ("基于梅卡瓦底盘的重型步兵战车，配备 30mm 无人炮塔与 7.62mm 同轴机枪。",
                 "Heavy IFV built on the Merkava chassis with a 30mm unmanned turret and 7.62mm coax."),
}
WEAPON_LANG = {
    "dragonrise_reforge:Derby": ("Derby 中程防空导弹", "Derby Medium-Range AA Missile"),
    "dragonrise_reforge:Python5": ("Python-5 近程防空导弹", "Python-5 Short-Range AA Missile"),
    "dragonrise_reforge:30mm_zpt99_apds": ("30mm ZPT-99 穿甲弹", "30mm ZPT-99 APDS"),
    "dragonrise_reforge:30mm_zpt99_he": ("30mm ZPT-99 高爆弹", "30mm ZPT-99 HE"),
    "dragonrise_reforge:Type86_762": ("7.62mm 86式同轴机枪", "7.62mm Type 86 Coax MG"),
    "dragonrise_reforge:HJ12": ("HJ-12 反坦克导弹", "HJ-12 Anti-Tank Missile"),
    "dragonrise_reforge:FN_MAG": ("7.62mm FN MAG 通用机枪", "7.62mm FN MAG Machine Gun"),
    "dragonrise_reforge:Spike_LR2": ("Spike LR2 反坦克导弹", "Spike LR2 Anti-Tank Missile"),
    "dragonrise_reforge:M111": ("105mm M111 尾翼稳定脱壳穿甲弹", "105mm M111 APFSDS"),
    "dragonrise_reforge:M152": ("105mm M152 破甲弹", "105mm M152 HEAT"),
    "dragonrise_reforge:M321": ("120mm M321 尾翼稳定脱壳穿甲弹", "120mm M321 APFSDS"),
    "dragonrise_reforge:M339": ("120mm M339 高爆弹", "120mm M339 HE"),
}


def fix_asset_configs():
    """补齐回退配置，并把 Namer 30 的模型路径指向 runtime 带履带模型。"""
    for vid, cfg in CFG.items():
        for ns in ("dragonrise_reforge", "superbwarfare"):
            p = ASSETS / ns / "sbw/vehicles" / f"{vid}.json"
            d = read_json(p) if p.is_file() else {"ID": f"dragonrise_reforge:{vid}"}
            model = cfg["model"]
            tex = f"dragonrise_reforge:textures/entity/{vid}.png"
            d["ID"] = f"dragonrise_reforge:{vid}"
            d["Model"] = {"Model": model, "Texture": tex}
            d["Models"] = [{"Model": model, "Texture": tex}]
            d["ContainerIcon"] = f"dragonrise_reforge:textures/gui/vehicle/type/{cfg['container']}.png"
            d["EngineType"] = "Track" if cfg["tracked"] else "Wheel"
            d["EngineAudio"] = copy.deepcopy(cfg["engine_audio"])
            write_json(p, d, pretty=True)
    print("asset configs fixed")


def finalize():
    fix_asset_configs()
    changes = 0
    for lang, idx in (("zh_cn", 0), ("en_us", 1)):
        path = LANG_DIR / f"{lang}.json"
        data = read_json(path)
        for vid, pair in ENTITY_LANG.items():
            for key in (f"entity.dragonrise_reforge.{vid}", f"info.dragonrise_reforge.{vid}"):
                val = pair[idx] if key.startswith("entity") else INFO_LANG[vid][idx]
                if key in data and str(data[key]).strip() and data[key] != val:
                    print(f"  keep existing {lang} {key} = {data[key]}")
                elif not str(data.get(key, "")).strip() or data[key] != val:
                    data[key] = val
                    changes += 1
        for key, pair in WEAPON_LANG.items():
            if not str(data.get(key, "")).strip():
                data[key] = pair[idx]
                changes += 1
        write_json(path, data, pretty=True)
    # 检查图标/数据/资源
    for vid in CFG:
        for p in (DRI / f"textures/vehicle_icon/{vid}_icon.png", DRI / f"textures/entity/{vid}.png",
                  SBW_ASSETS / f"textures/vehicle_icon/container/{vid}.png"):
            assert p.is_file(), f"缺少图标/贴图 {p}"
    print(f"finalize done, lang changes={changes}")


if __name__ == "__main__":
    mode = sys.argv[1] if len(sys.argv) > 1 else "prepare"
    if mode == "prepare":
        prepare()
    elif mode == "rig":
        rig()
    elif mode == "finalize":
        finalize()
    else:
        raise SystemExit("usage: prepare|rig|finalize")
