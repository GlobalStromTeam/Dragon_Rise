#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""leopard2a7 载具数据生成器：把 2A7 的实车参数"盖"到 datagen 产出的骨架上。

设计前提（重要）：
  * **模型锚点归 datagen 管**：OBB / TurretPos / BarrelPos / TerrainCompat / Seats 的坐标
    全部由 `runData` 的 `GeoOBBDataProvider` 从模型骨骼算出来。模型改尺寸后，只要重跑
    `runData` 它们就自动更新，本脚本不再硬编码这些值（早期版本硬编码过，模型一改尺寸就全错）。
  * **本脚本只管"人的判断"**：身份/外观路径、生存性与机动数值、武器弹道与伤害、
    二号位改成隐藏乘客位。
  * 缺失的通用键（DamageModifiers / CollisionLevel / EngineSound / DestroyInfo …）从
    leopard2a4 补齐，保证从零重建（删掉 json → runData → 本脚本）也是完整数据。

炮口出膛点从模型实时算（`barrel` 子树里 z 最小的那个 cube 的端面中心），所以炮管长度变了
也只需要重跑，不用手改数字。

实车依据（KMW Leopard 2A7）：
  主炮 Rh-120 L/55 120mm（A4 为 L/44）→ 初速更高、精度更好
  弹药 DM63 / DM11 可编程高爆（A4 的 DM33 / DM12）
  战斗全重 67.5 t → 血量/质量上调
  1500 PS MTU MB 873 → 公路 72 km/h、倒车 31 km/h
  炮塔电驱回转更快，俯仰 -9°/+20°
  同轴 MG3 7.62mm；烟幕 2×8 管
  车顶 FLW 200 遥控机枪座已取消：二号位改成隐藏乘客位，无武器

正确执行顺序：gen_leopard2a7.py → gradlew runData → 本脚本 → compileJava

用法：python tools/gen_leopard2a7_data.py [--dry]
"""
import copy
import json
import os
import sys

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DATA = os.path.join(REPO, "src", "main", "resources", "data", "dragonrise_reforge", "sbw", "vehicles")
ASSETS = os.path.join(REPO, "src", "main", "resources", "assets")

BASE = os.path.join(DATA, "leopard2a4.json")
OUT_FULL = os.path.join(DATA, "leopard2a7.json")
OUT_STUBS = [
    os.path.join(ASSETS, "superbwarfare", "sbw", "vehicles", "leopard2a7.json"),
    os.path.join(ASSETS, "dragonrise_reforge", "sbw", "vehicles", "leopard2a7.json"),
]

GEO = os.path.join(ASSETS, "dragonrise_reforge", "models", "bedrock", "vehicle", "leopard2a7.geo.json")
MODEL = "dragonrise_reforge:models/bedrock/vehicle/leopard2a7.geo.json"
TEXTURE = "dragonrise_reforge:textures/entity/leopard2a7.png"
ANIM = "dragonrise_reforge:animations/bedrock/vehicle/leopard2a7.animation.json"

# 这些键属于"模型/引擎侧"，由 datagen 或本脚本专门处理，不做 A4 补全
NO_INHERIT = {
    "ID", "OBB", "TurretPos", "BarrelPos", "TerrainCompat", "Seats", "Weapons",
    "Model", "Models", "Animation", "VehicleIcon", "ContainerIcon", "Type", "HudType", "EngineType",
}

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from gen_leopard2_seat2 import convert_second_seat  # noqa: E402


def muzzle_shoot_pos():
    """炮口出膛点（Barrel 空间，格）：barrel 子树里 z 最小的 cube 的端面中心。"""
    with open(GEO, encoding="utf-8-sig") as fp:
        geo = json.load(fp)["minecraft:geometry"][0]
    bones = {b["name"]: b for b in geo["bones"]}
    barrel = bones.get("barrel")
    if not barrel:
        raise SystemExit("模型里没有 barrel 骨骼，无法算炮口")
    px, py, pz = barrel["pivot"]
    names = ["barrel"] + [b["name"] for b in geo["bones"] if b.get("parent") == "barrel"]
    best = None
    for n in names:
        for c in (bones.get(n, {}).get("cubes") or []):
            ox, oy, oz = c["origin"]
            sx, sy, sz = c["size"]
            zmin = min(oz, oz + sz)
            if best is None or zmin < best[0]:
                best = (zmin, ox + sx / 2.0, oy + sy / 2.0)
    if best is None:
        raise SystemExit("barrel 子树里没有 cube")
    zmin, cx, cy = best
    return [round((cx - px) / 16.0, 4), round((cy - py) / 16.0, 4), round((pz - zmin) / 16.0, 4)]


def main():
    dry = "--dry" in sys.argv
    with open(BASE, encoding="utf-8-sig") as fp:
        base = json.load(fp)
    if not os.path.exists(OUT_FULL):
        raise SystemExit("缺少 %s，先跑一次 gradlew runData 让 datagen 生成骨架" % OUT_FULL)
    with open(OUT_FULL, encoding="utf-8-sig") as fp:
        d = json.load(fp)

    # ---------------- 通用键补全（从 A4 继承，保证从零重建也完整）
    inherited = []
    for key, value in base.items():
        if key in NO_INHERIT:
            continue
        if key not in d:
            d[key] = copy.deepcopy(value)
            inherited.append(key)
    if "Weapons" not in d and "Weapons" in base:
        d["Weapons"] = copy.deepcopy(base["Weapons"])
        inherited.append("Weapons")
    if "Seats" not in d and "Seats" in base:
        d["Seats"] = copy.deepcopy(base["Seats"])
        inherited.append("Seats")

    # ---------------- 身份 / 外观
    d["ID"] = "dragonrise_reforge:leopard2a7"
    d["Models"] = [{"Model": MODEL, "Texture": TEXTURE}]
    d["Model"] = {"Model": MODEL, "Texture": TEXTURE}
    d["Animation"] = ANIM
    d["VehicleIcon"] = "dragonrise_reforge:textures/vehicle_icon/leopard2a7_icon.png"
    d["ContainerIcon"] = "dragonrise_reforge:textures/gui/vehicle/type/gm_land.png"
    d["Type"] = "Tank"
    d["HudType"] = "@Land"
    d["EngineType"] = "Track"

    # ---------------- 生存性 / 机动（67.5 t、1500 PS）
    d["MaxHealth"] = 575
    d["Mass"] = 67.5
    d["UpStep"] = 2.25
    d["RotateOffsetHeight"] = 3.5
    d["InertiaRotateRate"] = 1.2
    d["HasDecoy"] = True
    d["EngineInfo"] = {
        "Buoyancy": 0,
        "EnergyCostRate": 130,
        "WheelRotSpeed": 1.25,
        "WheelDifferential": 0.75,
        "TrackRotSpeed": 1.9,
        "TrackDifferential": 0.6,
        # 72 km/h ÷ 80；31 km/h ÷ 64
        "MaxForwardSpeedRate": 0.90,
        "MaxBackwardSpeedRate": 0.48,
        "Increment": 0.022,
        "Decrement": 0.012,
        "SteeringSpeed": 0.1,
        "EngineSoundVolume": 0.6,
    }
    d["TurretTurnSpeed"] = [4.2, 4.6]
    d["TurretPitchRange"] = [-9, 20]

    # ---------------- 武器（炮口位置实时从模型算）
    muzzle = muzzle_shoot_pos()
    weapons = d.setdefault("Weapons", {})
    if "Cannon" not in weapons:
        weapons["Cannon"] = copy.deepcopy(base["Weapons"]["Cannon"])
    if "MachineGun" not in weapons:
        weapons["MachineGun"] = copy.deepcopy(base["Weapons"]["MachineGun"])

    cam = weapons["Cannon"]
    cam["Velocity"] = 58
    cam["Damage"] = 560
    cam["ExplosionDamage"] = 90
    cam["ExplosionRadius"] = 4
    cam["DefaultZoom"] = 4
    cam["EmptyReloadTime"] = 105
    cam["Spread"] = 0.02
    cam["Name"] = "dragonrise_reforge:DM63"
    cam["AmmoType"] = [
        "superbwarfare:large_shell_ap",
        {
            "Ammo": "superbwarfare:large_shell_he",
            "Override": {
                "Icon": "superbwarfare:textures/overlay/vehicle/weapon/icons/he_shell.png",
                "IsArmorPiercingProjectile": False,
                "IsHighExplosiveProjectile": True,
                "Velocity": 30,
                "Damage": 260,
                "ExplosionDamage": 135,
                "ExplosionRadius": 11,
                "Name": "dragonrise_reforge:DM11",
            },
        },
    ]
    cam["ShootPos"] = {"Transform": "Barrel", "Positions": [muzzle], "Directions": ["Barrel"]}

    coax = weapons["MachineGun"]
    coax["Name"] = "dragonrise_reforge:MG3"
    coax["ShootPos"] = {
        "Transform": "Barrel",
        # 同轴机枪贴着主炮左侧，出膛点比炮口略后
        "Positions": [[-0.16, -0.05, round(muzzle[2] - 0.16, 4)]],
        "Directions": ["Barrel"],
    }

    # ---------------- 二号位：隐藏乘客位（无武器）+ 清掉遥控武器站数据
    convert_second_seat(d)

    # ---------------- 写盘
    if dry:
        print("炮口 ShootPos:", muzzle)
        print("继承键:", inherited or "无")
        print("--dry：不写文件")
        return

    with open(OUT_FULL, "w", encoding="utf-8") as fp:
        json.dump(d, fp, ensure_ascii=False, indent=2)
        fp.write("\n")
    print("写出", os.path.relpath(OUT_FULL, REPO), "(键数 %d)" % len(d))
    print("  炮口 ShootPos:", muzzle)
    print("  继承 A4 的键:", inherited or "无")

    stub = {
        "Animation": ANIM,
        "ID": "dragonrise_reforge:leopard2a7",
        "Model": {"Animation": ANIM, "Model": MODEL, "Texture": TEXTURE},
        "Models": [{"Model": MODEL, "Texture": TEXTURE}],
    }
    for p in OUT_STUBS:
        os.makedirs(os.path.dirname(p), exist_ok=True)
        with open(p, "w", encoding="utf-8") as fp:
            json.dump(stub, fp, ensure_ascii=False, indent=2)
            fp.write("\n")
        print("写出", os.path.relpath(p, REPO))


if __name__ == "__main__":
    main()
