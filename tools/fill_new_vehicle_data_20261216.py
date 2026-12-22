#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""2026-12-16 新增 14 辆载具的「载具数据 + 武器数据 + 名字翻译」补全脚本。

覆盖车辆：
  二战飞机  a6m2 / bf109g2 / bf109g6 / p51d / spitfire_mk9 / yak3 / il2m3 / ju87b2
  现代飞机  emb314 / f35b
  地面载具  amx_10p / mcv_80_warrior / tpz1_fuchs / vab

数据依据（现实资料，均取公开型号参数）：
  A6M2：2×20mm 九九式一号（翼内，约 520rpm）+ 2×7.7mm 九七式（机头上方），
        中岛荣 12 型 950hp，最大速度 533km/h，全重约 2.4t，无装甲/自封油箱。
  Bf 109 G-2/Trop：1×20mm MG 151/20（桨毂炮，700rpm）+ 2×7.92mm MG 17，
        DB 605A 1475PS，最大速度约 635km/h，全重约 3.0t。
  Bf 109 G-6：1×20mm MG 151/20 + 2×13mm MG 131（机头上方），全重约 3.1t。
  P-51D：6×12.7mm M2 勃朗宁（翼内，每门约 750-850rpm），帕卡德 V-1650-7，
        最大速度 703km/h，全重约 4.2t。
  Spitfire Mk IX：C 翼 2×20mm 西斯帕诺 Mk II + 4×7.7mm .303 勃朗宁，
        梅林 61/66，最大速度约 660km/h，全重约 3.4t。
  Yak-3：1×20mm 施瓦克（桨毂）+ 2×12.7mm UBS（机头上方），VK-105PF2 1290hp，
        最大速度约 646km/h，全重约 2.7t。
  Il-2M3：2×23mm VYa-23（翼内）+ 后舱 DP-28 自卫机枪；翼下可挂 2×FAB-250；
        全重约 6.2t，最大速度约 414km/h，装甲座舱/厚装甲。
  Ju 87 B-2：2×7.92mm MG 17（翼内）+ 后舱 1×MG 15；翼下 2×SC 50；
        固定起落架（无收放），最大速度约 390km/h，全重约 4.4t。
  EMB-314：2×12.7mm M3P（翼内）+ 2×70mm 火箭巢 + 2×AGM-65，
        PT6A-68C 1600shp，最大速度 590km/h，全重约 3.2t。
  F-35B：内埋舱 2×AIM-120 + 2×GBU-12（现实中 B 型内埋典型混合挂载），
        速度约 1.9 马赫 → 相对速度系数略高于四代机；F-35B 无内置机炮。
  AMX-10P：20mm M693 F1 机炮（740rpm 双路供弹）+ 7.62mm AA-52 同轴机枪。
  MCV-80 Warrior：30mm L21A1 RARDEN 机炮（3 发弹夹，约 90-120rpm）+ 7.62mm L43A1 同轴机枪。
  TPz 1 Fuchs 和 VAB 均为无武装运输车，座位与相机位置由 runData 从模型骨骼换算。

用法：python tools/fill_new_vehicle_data_20261216.py [--dry]

注意：本脚本按 2026-12-16 的骨架数据编写，可对已补完的数据重复执行（幂等）。
以后重跑 `gradlew runData` 时，GeoOBBDataProvider 会按 Seats.Weapons 的序号把 dummy 骨
位置重新写进 ShootPos.Positions；bf109g2 / bf109g6 / yak3 / p51d 的座次武器表顺序与
模型 dummy 骨不再一一对应（手调过的炮口位会被覆盖），重跑前先备份或调整模型 dummy 骨。
"""
from __future__ import annotations

import copy
import json
import os
import sys

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DATA = os.path.join(REPO, "src", "main", "resources", "data", "dragonrise_reforge", "sbw", "vehicles")
LANG = os.path.join(REPO, "src", "main", "resources", "assets", "dragonrise_reforge", "lang")

SBW_ICON = "superbwarfare:textures/overlay/vehicle/weapon/icons/"
DRI_ICON = "dragonrise_reforge:textures/overlay/vehicle/weapon/icons/"

GROUND_IDS = {"amx_10p", "mcv_80_warrior", "tpz1_fuchs", "vab"}
AIRCRAFT_IDS = {
    "a6m2", "bf109g2", "bf109g6", "p51d", "spitfire_mk9", "yak3", "il2m3", "ju87b2",
    "emb314", "f35b",
}
ALL_IDS = sorted(GROUND_IDS | AIRCRAFT_IDS)

# ---------------------------------------------------------------------------
# 音效块
# ---------------------------------------------------------------------------
SND_MG17 = {
    "Fire1P": "superbwarfare:mg_17_fire_1p_inside",
    "Fire3P": "superbwarfare:mg_17_fire_3p",
    "Fire3PFar": "superbwarfare:mg_17_far",
    "Fire3PVeryFar": "superbwarfare:mg_17_veryfar",
    "Change": "superbwarfare:into_cannon",
}
SND_25MM = {
    "Fire1P": "dragonrise_reforge:cannon_25mm_fire_1p",
    "Fire3P": "dragonrise_reforge:cannon_25mm_fire_3p",
    "Fire3PFar": "dragonrise_reforge:cannon_25mm_fire_3p_far",
    "Fire3PVeryFar": "dragonrise_reforge:cannon_25mm_fire_3p_very_far",
    "Change": "dragonrise_reforge:change_weapon",
}
SND_30MM = {
    "Fire1P": "dragonrise_reforge:zbd04a_30mm_fire_1p",
    "Fire3P": "dragonrise_reforge:zbd04a_30mm_fire_3p",
    "Fire3PFar": "dragonrise_reforge:zbd04a_30mm_fire_3p_far",
    "Fire3PVeryFar": "superbwarfare:mi_28_cannon_veryfar",
    "Change": "dragonrise_reforge:change_weapon",
}
SND_M2_AIR = {
    "Fire1P": "dragonrise_reforge:m2_fire_1p",
    "Fire3P": "dragonrise_reforge:m2_fire_3p",
    "Fire3PFar": "dragonrise_reforge:m2_fire_3p_far",
    "Fire3PVeryFar": "dragonrise_reforge:m2_fire_3p_very_far",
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
SND_MISSILE = {
    "Fire1P": "superbwarfare:bomb_release",
    "Fire3P": "superbwarfare:bomb_release",
    "VehicleReload3p": "minecraft:intentionally_empty",
    "VehicleReloadSoundTime": 0,
    "Change": "dragonrise_reforge:change_weapon",
    "Locking": "superbwarfare:missile_locking",
    "Locked": "superbwarfare:missile_locked",
    "VehicleReload": "minecraft:intentionally_empty",
}
SND_BOMB = {
    "Fire1P": "superbwarfare:bomb_release",
    "Fire3P": "superbwarfare:bomb_release",
    "VehicleReload3p": "superbwarfare:bomb_reload",
    "VehicleReloadSoundTime": 11,
    "Change": "dragonrise_reforge:change_weapon",
}
SND_ROCKET = {
    "Fire1P": "superbwarfare:small_rocket_fire_1p",
    "Fire3P": "superbwarfare:small_rocket_fire_3p",
    "VehicleReload3p": "superbwarfare:missile_reload",
    "VehicleReloadSoundTime": 7,
    "Change": "dragonrise_reforge:change_weapon",
}

# ---------------------------------------------------------------------------
# 武器构造函数
# ---------------------------------------------------------------------------


def _shoot_pos(hud, positions, directions=None, transform="Vehicle"):
    sp = {
        "Transform": transform,
        "ShootPositionForHud": hud,
        "ShootDirectionForHud": [0, 0, 1],
    }
    if directions is not None:
        sp["Directions"] = directions
    sp["Positions"] = positions
    return sp


def warbird_gun(name, icon, rpm, velocity, damage, bypass, heat, natural, recoil_time,
                recoil_force, sound, positions, directions, hud, ammo="@RifleAmmo",
                zoom=2, spread=0.5):
    return {
        "Icon": icon,
        "DefaultFireMode": "Auto",
        "AvailableFireModes": "Auto",
        "AmmoType": ammo,
        "Projectile": "superbwarfare:projectile",
        "DefaultZoom": zoom,
        "RPM": rpm,
        "Velocity": velocity,
        "Damage": damage,
        "BypassesArmor": bypass,
        "HeatPerShoot": heat,
        "NaturalCooldown": natural,
        "Spread": spread,
        "RecoilTime": recoil_time,
        "RecoilForce": recoil_force,
        "Name": name,
        "SoundInfo": copy.deepcopy(sound),
        "SoundRadius": 24,
        "ShootPos": _shoot_pos(hud, positions, directions),
    }


def warbird_cannon(name, icon, rpm, velocity, damage, edmg, erad, heat, natural,
                   recoil_time, recoil_force, sound, positions, directions, hud,
                   zoom=2, spread=0.5):
    return {
        "Icon": icon,
        "DefaultFireMode": "Auto",
        "AvailableFireModes": "Auto",
        "AmmoType": "superbwarfare:small_shell_ap",
        "Projectile": "superbwarfare:small_cannon_shell",
        "DefaultZoom": zoom,
        "RPM": rpm,
        "Velocity": velocity,
        "Gravity": 0.05,
        "Damage": damage,
        "ExplosionDamage": edmg,
        "ExplosionRadius": erad,
        "HeatPerShoot": heat,
        "NaturalCooldown": natural,
        "Spread": spread,
        "RecoilTime": recoil_time,
        "RecoilForce": recoil_force,
        "ShootAnimationTime": 3,
        "Name": name,
        "SoundInfo": copy.deepcopy(sound),
        "SoundRadius": 24,
        "ShootPos": _shoot_pos(hud, positions, directions),
    }


def ground_cannon(name, icon, rpm, velocity, damage, edmg, erad, heat, natural,
                  recoil_time, recoil_force, mag, reload, ammo_types, icon_he=None,
                  he_vel=None, he_dmg=15, he_edmg=18, he_erad=5, he_name=None,
                  sound=SND_30MM, crosshair="@VehicleUsApc", color="0xFFC700",
                  spread=0.5, life=40):
    block = {
        "DefaultFireMode": "Auto",
        "AvailableFireModes": "Auto",
        "DefaultZoom": 3,
        "RPM": rpm,
        "Velocity": velocity,
        "Gravity": 0.05,
        "Damage": damage,
        "ExplosionDamage": edmg,
        "ExplosionRadius": erad,
        "HeatPerShoot": heat,
        "NaturalCooldown": natural,
        "RecoilTime": recoil_time,
        "RecoilForce": recoil_force,
        "ShootAnimationTime": 3,
        "Spread": spread,
        "ProjectileLife": life,
        "Crosshair": crosshair,
        "CrosshairColor": color,
        "Name": name,
        "Projectile": "superbwarfare:small_cannon_shell",
        "SoundInfo": copy.deepcopy(sound),
        "SoundRadius": 24,
        "Icon": icon,
    }
    if ammo_types is not None:
        block["AmmoType"] = ammo_types
    if icon_he is not None:
        block["Icon"] = icon
        # 主弹药图标由调用方传入 icon（穿甲弹），HE 覆盖在 AmmoType 内
    if mag is not None:
        block["Magazine"] = mag
    if reload is not None:
        block["EmptyReloadTime"] = reload
    return block


def ground_mg(name, icon, rpm, damage, bypass, velocity, heat, natural, recoil_time,
              recoil_force, spread, mag, reload, sound, ammo, radius=12,
              color="0xFFC700", cancel=None):
    block = {
        "DefaultFireMode": "Auto",
        "AvailableFireModes": "Auto",
        "DefaultZoom": 3,
        "HeatPerShoot": heat,
        "NaturalCooldown": natural,
        "CrosshairColor": color,
        "AmmoType": ammo,
        "Projectile": "superbwarfare:projectile",
        "RPM": rpm,
        "Damage": damage,
        "BypassesArmor": bypass,
        "Velocity": velocity,
        "Gravity": 0.05,
        "ShootAnimationTime": 1,
        "RecoilTime": recoil_time,
        "RecoilForce": recoil_force,
        "Spread": spread,
        "Magazine": mag,
        "EmptyReloadTime": reload,
        "Crosshair": "@VehicleCommonGun",
        "Name": name,
        "SoundInfo": copy.deepcopy(sound),
        "SoundRadius": radius,
        "Icon": icon,
    }
    if cancel:
        block["SoundInfo"]["CancellableSounds"] = [cancel]
    return block


# ---------------------------------------------------------------------------
# JSON 读写
# ---------------------------------------------------------------------------


def load_json(path):
    with open(path, encoding="utf-8") as fp:
        return json.load(fp)


def _is_num(x):
    return isinstance(x, (int, float)) and not isinstance(x, bool)


def _num_str(x):
    return str(x) if isinstance(x, int) else repr(x)


_INLINE_NUM_KEYS = {
    "ThirdPersonCameraPos", "TurretPos", "BarrelPos", "Position", "Size", "ZoomPosition",
}


def emit_ground(v, lvl=0, key=None):
    """四辆地面车原有 JSON 的排版：坐标向量写在一行，其余数组逐行展开。"""
    pad = "  " * lvl
    if isinstance(v, dict):
        if not v:
            return "{}"
        items = [
            "  " * (lvl + 1) + json.dumps(k, ensure_ascii=False) + ": " + emit_ground(val, lvl + 1, k)
            for k, val in v.items()
        ]
        return "{\n" + ",\n".join(items) + "\n" + pad + "}"
    if isinstance(v, list):
        if not v:
            return "[]"
        if all(_is_num(x) for x in v):
            if key in _INLINE_NUM_KEYS:
                return "[" + ",".join(_num_str(x) for x in v) + "]"
            return "[\n" + ",\n".join("  " * (lvl + 1) + _num_str(x) for x in v) + "\n" + pad + "]"
        if all(isinstance(x, list) and all(_is_num(y) for y in x) for x in v):
            return "[\n" + ",\n".join(
                "  " * (lvl + 1) + "[" + ",".join(_num_str(y) for y in x) + "]" for x in v
            ) + "\n" + pad + "]"
        return "[\n" + ",\n".join("  " * (lvl + 1) + emit_ground(x, lvl + 1) for x in v) + "\n" + pad + "]"
    return json.dumps(v, ensure_ascii=False)


def dump_aircraft(d):
    return json.dumps(d, ensure_ascii=False, indent=2) + "\n"


def dump_ground(d):
    return emit_ground(d) + "\n"


def insert_after(d, anchor, additions):
    """返回一个新 dict：在 anchor 键之后插入 additions（保持其余顺序）。"""
    out = {}
    for k, v in d.items():
        out[k] = v
        if k == anchor:
            for nk, nv in additions.items():
                out[nk] = nv
    for nk, nv in additions.items():
        if nk not in out:
            out[nk] = nv
    return out


def insert_before(d, anchor, additions):
    out = {}
    for k, v in d.items():
        if k == anchor:
            for nk, nv in additions.items():
                if nk not in out:
                    out[nk] = nv
        out[k] = v
    return out


# ---------------------------------------------------------------------------
# 载具数据修改
# ---------------------------------------------------------------------------


def load_templates():
    f4u = load_json(os.path.join(DATA, "f4u.json"))
    f16c = load_json(os.path.join(DATA, "f16c.json"))
    bmp3 = load_json(os.path.join(DATA, "bmp3.json"))
    kamaz = load_json(os.path.join(DATA, "kamaz_typhoon.json"))
    return {
        "warbird": f4u,
        "jet": f16c,
        "tracked": bmp3,
        "wheeled": kamaz,
    }


def apply_aircraft_defense(d, template, include_decoy=True):
    """照同型车补齐 HasDecoy / SmokeDecoy / SendHitParticles / DamageModifiers / DestroyInfo。"""
    if include_decoy:
        d = insert_after(d, "AllowFreeCam", {
            "HasDecoy": template.get("HasDecoy", True),
            "SmokeDecoy": template.get("SmokeDecoy", False),
            "SendHitParticles": template.get("SendHitParticles", False),
        })
    d = insert_before(d, "RotateOffsetHeight", {
        "DamageModifiers": copy.deepcopy(template["DamageModifiers"]),
    })
    d = insert_after(d, "RotateOffsetHeight", {
        "DestroyInfo": copy.deepcopy(template["DestroyInfo"]),
    })
    return d


def apply_ground_defense(d, template):
    d = insert_before(d, "Models", {
        "DamageModifiers": copy.deepcopy(template["DamageModifiers"]),
        "DestroyInfo": copy.deepcopy(template["DestroyInfo"]),
    })
    return d


# ---------------------------------------------------------------------------
# 逐车处理
# ---------------------------------------------------------------------------


def patch_a6m2(d, tpl):
    d["MaxHealth"] = 150
    d["Mass"] = 2.4
    d["EngineInfo"] = {
        "HasGear": True,
        "EnergyCostRate": 320,
        "Increment": 1.25,
        "Decrement": 1.0,
        "PitchSpeed": 1.45,
        "YawSpeed": 1.35,
        "RollSpeed": 1.35,
        "LiftSpeed": 1.6,
        "SpeedRate": 0.86,
        "Resistance": 1.05,
        "GearRotateAngle": 85,
        "EngineStartSound": "dragonrise_reforge:plane_start1",
        "EngineSoundVolume": 0.8,
    }
    d = apply_aircraft_defense(d, tpl["warbird"])
    hud = [0, 3.22275, 1.43925]
    d["Seats"][0]["Weapons"] = ["Cannon", "MachineGun"]
    d["Weapons"] = {
        "Cannon": warbird_cannon(
            "dragonrise_reforge:type99_mk1", SBW_ICON + "cannon_20mm.png",
            rpm=520, velocity=22, damage=45, edmg=12, erad=1,
            heat=6, natural=2, recoil_time=29, recoil_force=0.08, sound=SND_25MM,
            positions=[[3.844, 1.906, 3.219], [-3.844, 1.906, 3.219]],
            directions=[[-0.006, 0.004, 1], [0.006, 0.004, 1]], hud=hud),
        "MachineGun": warbird_gun(
            "dragonrise_reforge:type97_air_mg", SBW_ICON + "gun_7_92mm.png",
            rpm=900, velocity=25, damage=12, bypass=0.7, heat=1.2, natural=0.5,
            recoil_time=20, recoil_force=0.08, sound=SND_MG17,
            positions=[[0.28, 2.86, 3.85], [-0.28, 2.86, 3.85]],
            directions=[[-0.004, 0.008, 1], [0.004, 0.008, 1]], hud=hud),
    }
    return d


def patch_bf109g2(d, tpl):
    d["MaxHealth"] = 180
    d["Mass"] = 3.0
    d["EngineInfo"] = {
        "HasGear": True,
        "EnergyCostRate": 460,
        "Increment": 1.1,
        "Decrement": 0.95,
        "PitchSpeed": 1.3,
        "YawSpeed": 1.2,
        "RollSpeed": 1.3,
        "LiftSpeed": 1.45,
        "SpeedRate": 0.95,
        "Resistance": 1.1,
        "GearRotateAngle": 85,
        "EngineStartSound": "dragonrise_reforge:plane_start1",
        "EngineSoundVolume": 0.8,
    }
    d = apply_aircraft_defense(d, tpl["warbird"])
    hud = [0, 2.98563, 0.15625]
    d["Seats"][0]["Weapons"] = ["Cannon", "MachineGun"]
    d["Weapons"] = {
        "Cannon": warbird_cannon(
            "dragonrise_reforge:mg151_20", SBW_ICON + "cannon_20mm.png",
            rpm=700, velocity=26, damage=45, edmg=12, erad=1,
            heat=6, natural=2, recoil_time=29, recoil_force=0.1, sound=SND_25MM,
            positions=[[0.0, 2.05, 4.55]],
            directions=[[0.0, 0.004, 1]], hud=hud),
        "MachineGun": warbird_gun(
            "dragonrise_reforge:mg17", SBW_ICON + "gun_7_92mm.png",
            rpm=1200, velocity=25, damage=15, bypass=0.8, heat=1.2, natural=0.5,
            recoil_time=20, recoil_force=0.08, sound=SND_MG17,
            positions=[[0.3, 2.52, 3.9], [-0.3, 2.52, 3.9]],
            directions=[[-0.004, 0.006, 1], [0.004, 0.006, 1]], hud=hud),
    }
    return d


def patch_bf109g6(d, tpl):
    d["MaxHealth"] = 190
    d["Mass"] = 3.1
    d["EngineInfo"] = {
        "HasGear": True,
        "EnergyCostRate": 470,
        "Increment": 1.05,
        "Decrement": 0.95,
        "PitchSpeed": 1.25,
        "YawSpeed": 1.2,
        "RollSpeed": 1.25,
        "LiftSpeed": 1.4,
        "SpeedRate": 0.97,
        "Resistance": 1.12,
        "GearRotateAngle": 85,
        "EngineStartSound": "dragonrise_reforge:plane_start1",
        "EngineSoundVolume": 0.8,
    }
    d = apply_aircraft_defense(d, tpl["warbird"])
    hud = [0, 2.98575, 0.174]
    d["Seats"][0]["Weapons"] = ["Cannon", "MachineGun"]
    d["Weapons"] = {
        "Cannon": warbird_cannon(
            "dragonrise_reforge:mg151_20", SBW_ICON + "cannon_20mm.png",
            rpm=700, velocity=26, damage=45, edmg=12, erad=1,
            heat=6, natural=2, recoil_time=29, recoil_force=0.1, sound=SND_25MM,
            positions=[[0.0, 2.05, 4.58]],
            directions=[[0.0, 0.004, 1]], hud=hud),
        "MachineGun": warbird_gun(
            "dragonrise_reforge:mg131", SBW_ICON + "gun_12_7mm.png",
            rpm=900, velocity=26, damage=20, bypass=0.6, heat=1.5, natural=0.5,
            recoil_time=20, recoil_force=0.1, sound=SND_MG17, ammo="@HeavyAmmo",
            positions=[[0.4, 2.42, 3.75], [-0.4, 2.42, 3.75]],
            directions=[[-0.004, 0.006, 1], [0.004, 0.006, 1]], hud=hud),
    }
    return d


def patch_p51d(d, tpl):
    d["MaxHealth"] = 210
    d["Mass"] = 4.2
    d["EngineInfo"] = {
        "HasGear": True,
        "EnergyCostRate": 490,
        "Increment": 0.9,
        "Decrement": 0.85,
        "PitchSpeed": 1.15,
        "YawSpeed": 1.15,
        "RollSpeed": 1.2,
        "LiftSpeed": 1.3,
        "SpeedRate": 1.05,
        "Resistance": 1.12,
        "GearRotateAngle": 85,
        "EngineStartSound": "dragonrise_reforge:plane_start1",
        "EngineSoundVolume": 0.8,
    }
    d = apply_aircraft_defense(d, tpl["warbird"])
    hud = [0, 3.16125, 0.48]
    d["Seats"][0]["Weapons"] = ["MachineGun"]
    d["Weapons"] = {
        "MachineGun": warbird_gun(
            "dragonrise_reforge:m2_browning", SBW_ICON + "gun_12_7mm.png",
            rpm=800, velocity=28.4333, damage=35, bypass=0.8, heat=1.0, natural=0.5,
            recoil_time=18, recoil_force=0.1, sound=SND_M2_AIR, ammo="@HeavyAmmo",
            positions=[[2.95, 1.95, 2.45], [3.35, 1.95, 2.42], [3.75, 1.95, 2.39],
                       [-2.95, 1.95, 2.45], [-3.35, 1.95, 2.42], [-3.75, 1.95, 2.39]],
            directions=[[-0.004, 0.006, 1], [-0.002, 0.006, 1], [0.0, 0.006, 1],
                        [0.004, 0.006, 1], [0.002, 0.006, 1], [0.0, 0.006, 1]],
            hud=hud),
    }
    return d


def patch_spitfire(d, tpl):
    d["MaxHealth"] = 200
    d["Mass"] = 3.4
    d["EngineInfo"] = {
        "HasGear": True,
        "EnergyCostRate": 500,
        "Increment": 1.1,
        "Decrement": 0.95,
        "PitchSpeed": 1.4,
        "YawSpeed": 1.25,
        "RollSpeed": 1.35,
        "LiftSpeed": 1.55,
        "SpeedRate": 1.0,
        "Resistance": 1.1,
        "GearRotateAngle": 85,
        "EngineStartSound": "dragonrise_reforge:plane_start1",
        "EngineSoundVolume": 0.8,
    }
    d = apply_aircraft_defense(d, tpl["warbird"])
    hud = [0, 3.09, 0.23625]
    d["Seats"][0]["Weapons"] = ["Cannon", "MachineGun"]
    d["Weapons"] = {
        "Cannon": warbird_cannon(
            "dragonrise_reforge:hispano_mk2", SBW_ICON + "cannon_20mm.png",
            rpm=650, velocity=26.8333, damage=45, edmg=12, erad=1,
            heat=6, natural=2, recoil_time=29, recoil_force=0.1, sound=SND_25MM,
            positions=[[3.594, 1.969, 3.063], [-3.594, 1.969, 3.063]],
            directions=[[-0.006, 0.004, 1], [0.006, 0.004, 1]], hud=hud),
        "MachineGun": warbird_gun(
            "dragonrise_reforge:browning_303", SBW_ICON + "gun_7_92mm.png",
            rpm=1150, velocity=23, damage=12, bypass=0.6, heat=1.0, natural=0.5,
            recoil_time=18, recoil_force=0.06, sound=SND_MG17,
            positions=[[4.2, 1.95, 2.9], [4.75, 1.97, 2.84],
                       [-4.2, 1.95, 2.9], [-4.75, 1.97, 2.84]],
            directions=[[-0.003, 0.006, 1], [-0.002, 0.006, 1],
                        [0.003, 0.006, 1], [0.002, 0.006, 1]],
            hud=hud),
    }
    return d


def patch_yak3(d, tpl):
    d["MaxHealth"] = 170
    d["Mass"] = 2.7
    d["EngineInfo"] = {
        "HasGear": True,
        "EnergyCostRate": 420,
        "Increment": 1.25,
        "Decrement": 1.0,
        "PitchSpeed": 1.4,
        "YawSpeed": 1.3,
        "RollSpeed": 1.35,
        "LiftSpeed": 1.5,
        "SpeedRate": 0.94,
        "Resistance": 1.05,
        "GearRotateAngle": 85,
        "EngineStartSound": "dragonrise_reforge:plane_start1",
        "EngineSoundVolume": 0.8,
    }
    d = apply_aircraft_defense(d, tpl["warbird"])
    hud = [0, 2.7975, 0.75375]
    d["Seats"][0]["Weapons"] = ["Cannon", "MachineGun"]
    d["Weapons"] = {
        "Cannon": warbird_cannon(
            "dragonrise_reforge:shvak", SBW_ICON + "cannon_20mm.png",
            rpm=800, velocity=25, damage=45, edmg=12, erad=1,
            heat=6, natural=2, recoil_time=29, recoil_force=0.1, sound=SND_25MM,
            positions=[[0.0, 1.95, 4.42]],
            directions=[[0.0, 0.004, 1]], hud=hud),
        "MachineGun": warbird_gun(
            "dragonrise_reforge:ubs_12_7", SBW_ICON + "gun_12_7mm.png",
            rpm=1000, velocity=28.4333, damage=35, bypass=0.8, heat=1.5, natural=0.5,
            recoil_time=18, recoil_force=0.1, sound=SND_M2_AIR, ammo="@HeavyAmmo",
            positions=[[0.33, 2.42, 3.85], [-0.33, 2.42, 3.85]],
            directions=[[-0.004, 0.006, 1], [0.004, 0.006, 1]], hud=hud),
    }
    return d


def patch_il2m3(d, tpl):
    d["MaxHealth"] = 280
    d["Mass"] = 6.2
    d["EngineInfo"] = {
        "HasGear": True,
        "EnergyCostRate": 512,
        "Increment": 0.8,
        "Decrement": 0.85,
        "PitchSpeed": 1.05,
        "YawSpeed": 1.0,
        "RollSpeed": 1.05,
        "LiftSpeed": 1.3,
        "SpeedRate": 0.68,
        "Resistance": 1.25,
        "GearRotateAngle": 85,
        "EngineStartSound": "dragonrise_reforge:plane_start1",
        "EngineSoundVolume": 0.8,
    }
    d = apply_aircraft_defense(d, tpl["warbird"])
    hud = [0, 3.36625, 1.5075]

    old = d["Weapons"]
    # 翼内两门 23mm VYa-23（沿用原 dummy 挂点）
    vya = warbird_cannon(
        "dragonrise_reforge:vya23", DRI_ICON + "cannon_23mm.png",
        rpm=550, velocity=30, damage=55, edmg=16, erad=2,
        heat=4, natural=1, recoil_time=25, recoil_force=0.15, sound=SND_25MM,
        positions=[[4.656, 1.938, 3.531], [-4.656, 1.938, 3.531]],
        directions=[[-0.007, 0.005, 1], [0.007, 0.005, 1]], hud=hud)

    # 翼下 2× FAB-250（沿用原挂架 ShootPos / ProjectileDummyInfo）
    fab = copy.deepcopy(old["BombSmall"])
    fab["Projectile"] = "superbwarfare:sc_250"
    fab["AmmoType"] = "superbwarfare:medium_aerial_bomb"
    fab["Icon"] = SBW_ICON + "sc_250.png"
    fab["Magazine"] = 2
    fab["ExplosionDamage"] = 700
    fab["ExplosionRadius"] = 24
    fab["Velocity"] = 0.98
    fab["Gravity"] = 0.06
    fab["Name"] = "dragonrise_reforge:fab250"

    dp = copy.deepcopy(old["DP28"])
    dp["Name"] = "dragonrise_reforge:dp28"

    d["Weapons"] = {"Cannon": vya, "BombSmall": fab, "DP28": dp}
    d["Seats"][0]["Weapons"] = ["Cannon", "BombSmall"]
    d["Seats"][1]["Weapons"] = ["DP28"]
    return d


def patch_ju87b2(d, tpl):
    d["MaxHealth"] = 230
    d["Mass"] = 4.4
    d["EngineInfo"] = {
        "HasGear": False,
        "EnergyCostRate": 300,
        "Increment": 1.2,
        "Decrement": 0.8,
        "PitchSpeed": 1.05,
        "YawSpeed": 1.1,
        "RollSpeed": 1.0,
        "LiftSpeed": 1.25,
        "SpeedRate": 0.62,
        "Resistance": 1.25,
        "GearRotateAngle": 85,
        "HasStukaSound": True,
        "EngineStartSound": "dragonrise_reforge:plane_start1",
        "EngineSoundVolume": 0.8,
    }
    d = apply_aircraft_defense(d, tpl["warbird"])
    old = d["Weapons"]

    mg17 = copy.deepcopy(old["MachineGun"])
    mg17["Name"] = "dragonrise_reforge:mg17"
    mg17["RPM"] = 1200
    mg17["Velocity"] = 25
    mg17["Damage"] = 15
    mg17["BypassesArmor"] = 0.8
    mg17["HeatPerShoot"] = 1.2
    mg17["NaturalCooldown"] = 0.5
    mg17["Spread"] = 0.5
    mg17["RecoilTime"] = 20
    mg17["RecoilForce"] = 0.1
    mg17["Icon"] = SBW_ICON + "gun_7_92mm.png"

    sc50 = copy.deepcopy(old["BombSmall"])
    sc50["Name"] = "dragonrise_reforge:sc50"
    sc50["Projectile"] = "superbwarfare:sc_50"
    sc50["AmmoType"] = "superbwarfare:small_aerial_bomb"
    sc50["Icon"] = SBW_ICON + "sc_50.png"
    sc50["Magazine"] = 2
    sc50["ExplosionDamage"] = 160
    sc50["ExplosionRadius"] = 10
    sc50["Velocity"] = 0.98
    sc50["Gravity"] = 0.06

    # 后舱自卫机枪：模型为 MG 15（鞍形弹鼓），非 MG 42
    rear = copy.deepcopy(old.get("MG42", old["MG15"]))
    rear["Name"] = "dragonrise_reforge:mg15"
    rear["Icon"] = SBW_ICON + "gun_7_92mm.png"
    rear["RPM"] = 1000
    rear["Damage"] = 12
    rear["Velocity"] = 25
    rear["Spread"] = 0.5
    rear["NaturalCooldown"] = 1
    rear["HeatPerShoot"] = 4
    rear["RecoilTime"] = 20
    rear["RecoilForce"] = 0.08
    rear["DefaultFireMode"] = "Auto"
    rear["AvailableFireModes"] = "Auto"
    rear["DefaultZoom"] = 2
    rear["AmmoType"] = "@RifleAmmo"
    rear["Projectile"] = "superbwarfare:projectile"
    rear["Crosshair"] = "@VehicleCommonGun"
    rear["CrosshairColor"] = "0xFFC700"
    rear["BypassesArmor"] = 0.3

    d["Weapons"] = {"MachineGun": mg17, "BombSmall": sc50, "MG15": rear}
    d["Seats"][0]["Weapons"] = ["MachineGun", "BombSmall"]
    d["Seats"][1]["Weapons"] = ["MG15"]
    return d


def patch_emb314(d, tpl):
    d["MaxHealth"] = 230
    d["Mass"] = 3.2
    d["HudType"] = "@Aircraft"
    # 巴西没有专属国旗图标，原骨架误用了二战德国 dr_aircraft；改用蓝方通用飞机图标
    d["ContainerIcon"] = "dragonrise_reforge:textures/gui/vehicle/type/blue_aircraft.png"
    d["EngineInfo"] = {
        "HasGear": True,
        "EnergyCostRate": 380,
        "Increment": 1.15,
        "Decrement": 0.95,
        "PitchSpeed": 1.2,
        "YawSpeed": 1.15,
        "RollSpeed": 1.2,
        "LiftSpeed": 1.35,
        "SpeedRate": 0.88,
        "Resistance": 1.1,
        "GearRotateAngle": 85,
        "EngineStartSound": "dragonrise_reforge:plane_start1",
        "EngineSoundVolume": 0.8,
    }
    d = apply_aircraft_defense(d, tpl["jet"])
    hud = [0, 2.24, 0.72188]

    d["Weapons"] = {
        "MachineGun": warbird_gun(
            "dragonrise_reforge:m3p_12_7", SBW_ICON + "gun_12_7mm.png",
            rpm=1100, velocity=30, damage=30, bypass=0.6, heat=1.5, natural=0.5,
            recoil_time=18, recoil_force=0.08, sound=SND_M2_AIR, ammo="@HeavyAmmo",
            positions=[[0.95, 1.18, 1.02], [-0.95, 1.18, 1.02]],
            directions=[[-0.004, 0.005, 1], [0.004, 0.005, 1]], hud=hud),
        "Rocket": {
            "Icon": SBW_ICON + "small_rocket.png",
            "DefaultFireMode": "Auto",
            "AvailableFireModes": "Semi",
            "AmmoType": "superbwarfare:small_rocket",
            "Projectile": "superbwarfare:small_rocket",
            "DefaultZoom": 2,
            "RPM": 450,
            "Spread": 0.4,
            "Damage": 80,
            "ExplosionDamage": 40,
            "ExplosionRadius": 5,
            "Gravity": 0.001,
            "ProjectileLife": 60,
            "Velocity": 11,
            "Magazine": 14,
            "EmptyReloadTime": 160,
            "Name": "dragonrise_reforge:skyfire_rocket",
            "SoundInfo": copy.deepcopy(SND_ROCKET),
            "SoundRadius": 12,
            "ShootPos": {
                "Transform": "Vehicle",
                "ShootPositionForHud": hud,
                "ShootDirectionForHud": [0, 0, 1],
                "Directions": [[-0.02, 0.0, 1], [0.02, 0.0, 1]],
                "Positions": [[3.875, 0.84375, 0.4375], [-3.875, 0.84375, 0.4375]],
                "BoundUpWithAmmoAmount": True,
            },
        },
        "Missile": {
            "Icon": SBW_ICON + "agm_65.png",
            "DefaultZoom": 2,
            "DefaultFireMode": "Semi",
            "AvailableFireModes": "Semi",
            "Magazine": 2,
            "EmptyReloadTime": 200,
            "Projectile": "dragonrise_reforge:agm65",
            "Name": "dragonrise_reforge:agm65",
            "Damage": 1100,
            "ExplosionDamage": 180,
            "ExplosionRadius": 12,
            "AddShooterDeltaMovement": True,
            "Velocity": 3.75,
            "Gravity": 0.05,
            "ProjectileLife": 3600,
            "SeekWeaponInfo": {
                "SeekDirection": "ClientCamera",
                "MaxGuidedRange": 48000,
                "SeekRange": 2048,
                "SeekAngle": 20,
                "SeekTime": 10,
                "MaxTargetHeight": 32,
                "MinTargetSize": 0.9,
                "OnlyLockEntity": True,
                "OnlyLockBlock": True,
            },
            "AmmoType": [{"Ammo": "superbwarfare:large_anti_ground_missile", "ShouldUnload": False}],
            "ShootPos": {
                "Transform": "Vehicle",
                "ShootPositionForHud": hud,
                "ShootDirectionForHud": [0, -0.02, 1],
                "Directions": [[-0.004, 0.0, 1], [0.004, 0.0, 1]],
                "Positions": [[2.4375, 0.6919, 0.5625], [-2.4375, 0.6919, 0.5625]],
                "BoundUpWithAmmoAmount": True,
            },
            "SoundInfo": copy.deepcopy(SND_MISSILE),
            "Crosshair": "@AirCraftMissile",
            "CrosshairColor": "0x66FF00",
            "SoundRadius": 8,
        },
    }
    d["Seats"][0]["Weapons"] = ["MachineGun", "Rocket", "Missile"]
    return d


def patch_f35b(d, tpl):
    # MaxHealth 350 / Mass 20 保持与现役喷气机相同；速度系数按 F-35B 约 1.6 马赫修正
    d["EngineInfo"]["SpeedRate"] = 1.15
    d = apply_aircraft_defense(d, tpl["jet"])
    old = d["Weapons"]
    safe = copy.deepcopy(old["Safe"])

    d["Weapons"] = {
        "Safe": safe,
        "Missile": {
            "Icon": DRI_ICON + "missile_aim120.png",
            "DefaultZoom": 2,
            "DefaultFireMode": "Semi",
            "AvailableFireModes": "Semi",
            "Magazine": 2,
            "EmptyReloadTime": 200,
            "Projectile": "dragonrise_reforge:aim120",
            "Name": "dragonrise_reforge:aim120",
            "Damage": 1100,
            "ExplosionDamage": 180,
            "ExplosionRadius": 12,
            "AddShooterDeltaMovement": True,
            "Velocity": 3.75,
            "Gravity": 0.05,
            "ProjectileLife": 3600,
            "SeekWeaponInfo": {
                "SeekDirection": "ClientCamera",
                "MaxGuidedRange": 48000,
                "MaxTargetHeight": 32,
                "SeekRange": 1536,
                "SeekAngle": 20,
                "SeekTime": 10,
                "MinTargetSize": 0.9,
                "OnlyLockEntity": True,
            },
            "AmmoType": [{"Ammo": "superbwarfare:medium_anti_air_missile", "ShouldUnload": False}],
            "ShootPos": {
                "Transform": "Vehicle",
                "ShootPositionForHud": [0, 1.625, 0],
                "ShootDirectionForHud": [0, 0, 1],
                "Positions": [[0.40125, 1.159375, -0.388437], [-0.40125, 1.159375, -0.388437]],
                "BoundUpWithAmmoAmount": True,
            },
            "SoundInfo": copy.deepcopy(SND_MISSILE),
            "Crosshair": "@AirCraftMissile",
            "CrosshairZooming": "@AirCraftCommon",
            "CrosshairColor": "0x66FF00",
            "SoundRadius": 8,
        },
        "Bomb": {
            "Icon": SBW_ICON + "mk_82.png",
            "DefaultZoom": 2,
            "DefaultFireMode": "Semi",
            "AvailableFireModes": "Semi",
            "Magazine": 2,
            "EmptyReloadTime": 200,
            "Projectile": "dragonrise_reforge:gbu_12",
            "Name": "dragonrise_reforge:gbu12",
            "Damage": 275,
            "ExplosionDamage": 400,
            "ExplosionRadius": 10,
            "AddShooterDeltaMovement": True,
            "Velocity": 0.6333,
            "Gravity": 0.06,
            "ProjectileLife": 3600,
            "SeekWeaponInfo": {
                "SeekDirection": "ClientCamera",
                "SeekRange": 2048,
                "SeekAngle": 20,
                "SeekTime": 2,
                "MinTargetSize": 0.1,
                "OnlyLockBlock": True,
            },
            "AmmoType": "superbwarfare:medium_aerial_bomb",
            "ShootPos": {
                "Transform": "Vehicle",
                "ShootPositionForHud": [0, 1.625, 0],
                "ShootDirectionForHud": "Bomb",
                "BoundUpWithAmmoAmount": True,
                "Directions": ["DeltaMovement"],
                "ViewPosition": [0, 1.625, 0],
                "ViewDirection": "Bomb",
                "Positions": [[0.770625, 1.159375, -0.763437], [-0.770625, 1.159375, -0.763437]],
            },
            "SoundInfo": copy.deepcopy(SND_BOMB),
            "Crosshair": "@AirBomb",
            "CrosshairColor": "0x66FF00",
            "SoundRadius": 8,
        },
    }
    d["Seats"][0]["Weapons"] = ["Safe", "Missile", "Bomb"]
    return d


def patch_amx_10p(d, tpl):
    d = apply_ground_defense(d, tpl["tracked"])
    old = d["Weapons"]
    cannon = ground_cannon(
        name="dragonrise_reforge:20mm_m693_ap",
        icon=SBW_ICON + "cannon_20mm_ap.png",
        rpm=740, velocity=30, damage=45, edmg=6, erad=2,
        heat=3.5, natural=1, recoil_time=20, recoil_force=0.2,
        mag=760, reload=80,
        ammo_types=[
            "superbwarfare:small_shell_ap",
            {
                "Ammo": "superbwarfare:small_shell_he",
                "Override": {
                    "Icon": SBW_ICON + "cannon_20mm_he.png",
                    "Velocity": 26,
                    "Gravity": 0.05,
                    "Damage": 14,
                    "ExplosionDamage": 16,
                    "ExplosionRadius": 4,
                    "Name": "dragonrise_reforge:20mm_m693_he",
                },
            },
        ],
        sound=SND_25MM)
    cannon["ShootPos"] = copy.deepcopy(old["Cannon"]["ShootPos"])
    mg = ground_mg(
        "dragonrise_reforge:aa52", SBW_ICON + "gun_7_62mm.png",
        rpm=800, damage=10, bypass=0.2, velocity=28.4333, heat=3.75, natural=1,
        recoil_time=16, recoil_force=0.05, spread=0.25, mag=2000, reload=120,
        sound=SND_M240, ammo="@RifleAmmo", radius=12, color="0xFFC700",
        cancel="dragonrise_reforge:coax_reload_8s")
    mg["ShootPos"] = copy.deepcopy(old["MachineGun"]["ShootPos"])
    d["Weapons"] = {"Cannon": cannon, "MachineGun": mg}
    return d


def patch_mcv_80_warrior(d, tpl):
    d = apply_ground_defense(d, tpl["tracked"])
    old = d["Weapons"]
    cannon = ground_cannon(
        name="dragonrise_reforge:30mm_l21_apds",
        icon=SBW_ICON + "cannon_30mm_ap.png",
        rpm=90, velocity=31, damage=65, edmg=8, erad=2,
        heat=4, natural=1, recoil_time=24, recoil_force=0.3,
        mag=250, reload=60,
        ammo_types=[
            "superbwarfare:small_shell_ap",
            {
                "Ammo": "superbwarfare:small_shell_he",
                "Override": {
                    "Icon": SBW_ICON + "cannon_30mm_he.png",
                    "Velocity": 27,
                    "Gravity": 0.05,
                    "Damage": 15,
                    "ExplosionDamage": 18,
                    "ExplosionRadius": 5,
                    "Name": "dragonrise_reforge:30mm_l21_he",
                },
            },
        ],
        sound=SND_30MM, spread=0.4)
    cannon["ShootPos"] = copy.deepcopy(old["Cannon"]["ShootPos"])
    mg = ground_mg(
        "dragonrise_reforge:l43a1", SBW_ICON + "gun_7_62mm.png",
        rpm=750, damage=10, bypass=0.2, velocity=28.4333, heat=3.75, natural=1,
        recoil_time=16, recoil_force=0.05, spread=0.25, mag=600, reload=100,
        sound=SND_M240, ammo="@RifleAmmo", radius=12, color="0xFFC700",
        cancel="dragonrise_reforge:coax_reload_8s")
    mg["ShootPos"] = copy.deepcopy(old["MachineGun"]["ShootPos"])
    d["Weapons"] = {"Cannon": cannon, "MachineGun": mg}
    return d


def patch_unarmed_transport(d, tpl):
    d = apply_ground_defense(d, tpl["wheeled"])
    # The land combat HUD assumes an equipped weapon. Use SBW's default HUD.
    for key in ("Weapons", "TurretPos", "BarrelPos", "TurretControllerIndex",
                "TurretTurnSpeed", "TurretPitchRange", "HudType"):
        d.pop(key, None)
    for seat in d["Seats"]:
        seat.pop("Weapons", None)
        seat.get("CameraPos", {}).pop("ZoomDirection", None)
    return d


PATCHERS = {
    "a6m2": patch_a6m2,
    "bf109g2": patch_bf109g2,
    "bf109g6": patch_bf109g6,
    "p51d": patch_p51d,
    "spitfire_mk9": patch_spitfire,
    "yak3": patch_yak3,
    "il2m3": patch_il2m3,
    "ju87b2": patch_ju87b2,
    "emb314": patch_emb314,
    "f35b": patch_f35b,
    "amx_10p": patch_amx_10p,
    "mcv_80_warrior": patch_mcv_80_warrior,
    "tpz1_fuchs": patch_unarmed_transport,
    "vab": patch_unarmed_transport,
}

# ---------------------------------------------------------------------------
# 语言文件
# ---------------------------------------------------------------------------

ZH_NEW = {
    "dragonrise_reforge:type99_mk1": "20mm 九九式一号机炮",
    "dragonrise_reforge:type97_air_mg": "7.7mm 九七式航空机枪",
    "dragonrise_reforge:mg151_20": "20mm MG 151/20 机炮",
    "dragonrise_reforge:mg17": "7.92mm MG 17 机枪",
    "dragonrise_reforge:mg131": "13mm MG 131 机枪",
    "dragonrise_reforge:m2_browning": "12.7mm M2 勃朗宁机枪",
    "dragonrise_reforge:hispano_mk2": "20mm 西斯帕诺 Mk II 机炮",
    "dragonrise_reforge:browning_303": "7.7mm .303 勃朗宁机枪",
    "dragonrise_reforge:shvak": "20mm 施瓦克机炮",
    "dragonrise_reforge:ubs_12_7": "12.7mm UBS 机枪",
    "dragonrise_reforge:vya23": "23mm VYa-23 机炮",
    "dragonrise_reforge:dp28": "7.62mm DP-28 机枪",
    "dragonrise_reforge:mg15": "7.92mm MG 15 机枪",
    "dragonrise_reforge:fab250": "FAB-250 航空炸弹",
    "dragonrise_reforge:sc50": "SC 50 航空炸弹",
    "dragonrise_reforge:m3p_12_7": "12.7mm M3P 机枪",
    "dragonrise_reforge:skyfire_rocket": "70mm “天火”航空火箭弹",
    "dragonrise_reforge:20mm_m693_ap": "20mm M693 F1 穿甲弹",
    "dragonrise_reforge:20mm_m693_he": "20mm M693 F1 高爆弹",
    "dragonrise_reforge:aa52": "7.62mm AA-52 同轴机枪",
    "dragonrise_reforge:30mm_l21_apds": "30mm L21A1 RARDEN 脱壳穿甲弹",
    "dragonrise_reforge:30mm_l21_he": "30mm L21A1 RARDEN 高爆弹",
    "dragonrise_reforge:l43a1": "7.62mm L43A1 同轴机枪",
}

EN_NEW = {
    "dragonrise_reforge:type99_mk1": "20mm Type 99-1 Cannon",
    "dragonrise_reforge:type97_air_mg": "7.7mm Type 97 Aircraft Machine Gun",
    "dragonrise_reforge:mg151_20": "20mm MG 151/20 Cannon",
    "dragonrise_reforge:mg17": "7.92mm MG 17 Machine Gun",
    "dragonrise_reforge:mg131": "13mm MG 131 Machine Gun",
    "dragonrise_reforge:m2_browning": "12.7mm M2 Browning Machine Gun",
    "dragonrise_reforge:hispano_mk2": "20mm Hispano Mk II Cannon",
    "dragonrise_reforge:browning_303": "7.7mm Browning .303 Machine Gun",
    "dragonrise_reforge:shvak": "20mm ShVAK Cannon",
    "dragonrise_reforge:ubs_12_7": "12.7mm UBS Machine Gun",
    "dragonrise_reforge:vya23": "23mm VYa-23 Cannon",
    "dragonrise_reforge:dp28": "7.62mm DP-28 Machine Gun",
    "dragonrise_reforge:mg15": "7.92mm MG 15 Machine Gun",
    "dragonrise_reforge:fab250": "FAB-250 Aerial Bomb",
    "dragonrise_reforge:sc50": "SC 50 Aerial Bomb",
    "dragonrise_reforge:m3p_12_7": "12.7mm M3P Machine Gun",
    "dragonrise_reforge:skyfire_rocket": "70mm Skyfire Rocket",
    "dragonrise_reforge:20mm_m693_ap": "20mm M693 F1 AP Shell",
    "dragonrise_reforge:20mm_m693_he": "20mm M693 F1 HE Shell",
    "dragonrise_reforge:aa52": "7.62mm AA-52 Coaxial Machine Gun",
    "dragonrise_reforge:30mm_l21_apds": "30mm L21A1 RARDEN APDS",
    "dragonrise_reforge:30mm_l21_he": "30mm L21A1 RARDEN HE Shell",
    "dragonrise_reforge:l43a1": "7.62mm L43A1 Coaxial Machine Gun",
}

ZH_INFO = {
    "a6m2": "零式舰上战斗机二一型，三菱重工研制的单座舰载战斗机。翼内装两门 20mm 九九式一号机炮，机头上方两挺 7.7mm 九七式机枪。它重量轻、回转灵活、航程远，但几乎没有装甲和自封油箱。",
    "bf109g2": "Bf 109 G-2 热带型，梅塞施密特研制的单座战斗机。机头装一门 20mm MG 151/20 机炮，上方两挺 7.92mm MG 17 机枪。热带型加装了防尘滤清器和沙漠冷却设备，用于北非与地中海战场。",
    "bf109g6": "Bf 109 G-6，二战德国产量最大的主力战斗机之一。机头一门 20mm MG 151/20 机炮，发动机上方换装两挺 13mm MG 131 机枪，火力较 G-2 明显增强。",
    "p51d": "P-51D 野马，北美航空研制的单座远程战斗机。翼内六挺 12.7mm M2 勃朗宁机枪，配合大航程与水滴形舱盖，是欧洲战场远程护航的主力机型。",
    "spitfire_mk9": "喷火 Mk IX，超级马林为应对 Fw 190 而研制的单座战斗机。C 型翼装两门 20mm 西斯帕诺 Mk II 机炮和四挺 7.7mm .303 勃朗宁机枪。",
    "yak3": "雅克-3，雅克夫列夫研制的轻型单座战斗机。机头装一门 20mm 施瓦克机炮和两挺 12.7mm UBS 机枪，机身小巧，爬升与低空机动性能出色。",
    "il2m3": "伊尔-2M3 双座强击机，苏联著名的“飞行坦克”。翼内装两门 23mm VYa-23 机炮，后座配备 DP-28 机枪自卫，翼下可挂两枚 FAB-250 航空炸弹。",
    "ju87b2": "Ju 87 B-2 斯图卡，容克斯研制的双座俯冲轰炸机。翼内两挺 7.92mm MG 17 机枪，后座一挺 MG 15 机枪；固定式起落架，翼下可挂两枚 SC 50 航空炸弹。",
    "amx_10p": "法国两栖履带式步兵战车，设 7 座。1 号位兼任驾驶员和炮手，后舱可搭载 6 名乘客。车重 14.2 吨，发动机 280 马力，公路最高时速 65 公里。",
    "mcv_80_warrior": "英国履带式步兵战车，设 7 座。1 号位兼任驾驶员和炮手，后舱可搭载 6 名乘客。车重 25.4 吨，发动机 550 马力，公路最高时速 75 公里。",
    "tpz1_fuchs": "联邦德国陆军的六轮装甲人员运输车，前排 2 座，后舱 8 座。车重 16.2 吨，发动机 320 马力，公路最高时速 105 公里，可浮渡。",
    "vab": "法国四轮装甲人员运输车，前排 2 座，后舱 10 座。车重 13 吨，发动机 220 马力，公路最高时速 92 公里，可浮渡。",
    "emb314": "EMB-314 超级巨嘴鸟，巴西航空工业的双座涡桨轻型攻击机。翼内两挺 12.7mm M3P 机枪，翼下挂架可发射 70mm“天火”火箭弹和 AGM-65 空对地导弹。",
    "f35b": "F-35B 闪电 II，美国洛克希德·马丁研制的单座短距起飞/垂直降落第五代战斗机。内埋弹舱可挂 AIM-120 空空导弹或 GBU-12 激光制导炸弹，待机时弹舱关闭。",
}

EN_INFO = {
    "a6m2": "Mitsubishi A6M2 Zero Model 21, a single-seat carrier-based fighter. Two 20mm Type 99-1 cannon in the wings and two 7.7mm Type 97 machine guns above the nose. Light, agile and long-ranged, but with almost no armor or self-sealing tanks.",
    "bf109g2": "Bf 109 G-2/Trop, a single-seat Messerschmitt fighter. One 20mm MG 151/20 cannon fires through the spinner with two 7.92mm MG 17 machine guns above the engine. Tropical equipment included dust filters and desert cooling for North Africa and the Mediterranean.",
    "bf109g6": "Bf 109 G-6, one of the most produced German fighters of the war. It kept the 20mm MG 151/20 motor cannon and replaced the cowl guns with two 13mm MG 131 machine guns.",
    "p51d": "P-51D Mustang, a single-seat long-range fighter by North American Aviation. Six 12.7mm M2 Browning machine guns in the wings, long range and a bubble canopy made it the premier escort fighter over Europe.",
    "spitfire_mk9": "Spitfire Mk IX, a single-seat Supermarine fighter built as the answer to the Fw 190. Its C wing carries two 20mm Hispano Mk II cannon and four 7.7mm .303 Browning machine guns.",
    "yak3": "Yak-3, a light single-seat Yakovlev fighter. A 20mm ShVAK motor cannon and two 12.7mm UBS machine guns in the nose; compact, fast-climbing and exceptionally agile at low altitude.",
    "il2m3": "Il-2M3 two-seat ground-attack aircraft, the famous Soviet 'flying tank'. Two 23mm VYa-23 cannon in the wings, a DP-28 defensive gun in the rear cockpit and two FAB-250 bombs on the wing racks.",
    "ju87b2": "Ju 87 B-2 Stuka, a two-seat Junkers dive bomber. Two 7.92mm MG 17 machine guns in the wings, an MG 15 defensive gun in the rear cockpit, fixed landing gear and two SC 50 bombs on the wing racks.",
    "amx_10p": "French amphibious tracked IFV with seven seats. Seat 1 combines the driver and gunner roles, with room for six passengers in the rear. The 14.2-tonne vehicle has a 280 hp engine and a top road speed of 65 km/h.",
    "mcv_80_warrior": "British tracked IFV with seven seats. Seat 1 combines the driver and gunner roles, with room for six passengers in the rear. The 25.4-tonne vehicle has a 550 hp engine and a top road speed of 75 km/h.",
    "tpz1_fuchs": "West German amphibious 6×6 APC with two front seats and eight rear seats. The 16.2-tonne Fuchs has a 320 hp engine and a top road speed of 105 km/h.",
    "vab": "French amphibious 4×4 APC with two front seats and ten rear seats. The 13-tonne VAB has a 220 hp engine and a top road speed of 92 km/h.",
    "emb314": "EMB-314 Super Tucano, a two-seat turboprop light attack aircraft by Embraer. Two 12.7mm M3P machine guns in the wings; underwing pylons fire 70mm Skyfire rockets and AGM-65 air-to-ground missiles.",
    "f35b": "F-35B Lightning II, a single-seat STOVL fifth-generation fighter by Lockheed Martin. Its internal bays carry AIM-120 air-to-air missiles or GBU-12 laser-guided bombs; the doors stay closed on standby.",
}

ZH_ENTITY_OVERRIDES = {
    "f35b": "F-35B 闪电 II",
}
EN_ENTITY_OVERRIDES = {}

DROP_LANG_KEYS = [
    "weapon.dragonrise_reforge.warbird.primary",
    "weapon.dragonrise_reforge.warbird.secondary",
    "weapon.dragonrise_reforge.warbird.mg42",
    "weapon.dragonrise_reforge.warbird.dp28",
]


def insert_lang_key(d, key, value):
    if key in d:
        d[key] = value
        return
    keys = list(d.keys())
    pos = len(keys)
    for i, k in enumerate(keys):
        if k > key:
            pos = i
            break
    items = list(d.items())
    items.insert(pos, (key, value))
    d.clear()
    d.update(items)


def update_lang(lang, new_keys, info, entity_overrides):
    path = os.path.join(LANG, lang + ".json")
    d = load_json(path)
    for k in DROP_LANG_KEYS:
        d.pop(k, None)
    for k, v in new_keys.items():
        insert_lang_key(d, k, v)
    for vid, text in info.items():
        key = "info.dragonrise_reforge." + vid
        if key in d:
            d[key] = text
        else:
            insert_lang_key(d, key, text)
    for vid, text in entity_overrides.items():
        key = "entity.dragonrise_reforge." + vid
        if key in d:
            d[key] = text
        else:
            insert_lang_key(d, key, text)
    text = json.dumps(d, ensure_ascii=False, indent=2) + "\n"
    return path, text


def main():
    dry = "--dry" in sys.argv
    tpl = load_templates()
    changed = []
    for vid in ALL_IDS:
        path = os.path.join(DATA, vid + ".json")
        d = load_json(path)
        d = PATCHERS[vid](d, tpl)
        text = dump_ground(d) if vid in GROUND_IDS else dump_aircraft(d)
        changed.append((path, text))

    lang_changes = []
    lang_changes.append(update_lang("zh_cn", ZH_NEW, ZH_INFO, ZH_ENTITY_OVERRIDES))
    lang_changes.append(update_lang("en_us", EN_NEW, EN_INFO, EN_ENTITY_OVERRIDES))

    if dry:
        print("DRY RUN: %d vehicle files, %d lang files" % (len(changed), len(lang_changes)))
        for p, _ in changed + lang_changes:
            print("  would write", os.path.relpath(p, REPO))
        return

    for p, text in changed + lang_changes:
        with open(p, "w", encoding="utf-8", newline="\n") as fp:
            fp.write(text)
        print("wrote", os.path.relpath(p, REPO))


if __name__ == "__main__":
    main()
