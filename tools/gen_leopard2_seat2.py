#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""把载具的「二号位」从遥控机枪座改成纯乘客位（隐藏乘客），并移除该机枪。

具体动作：
  1. Seats[1]（下标 1 = 二号位）→ `{BanHand, HidePassenger: true, Transform: "Vehicle", Position, MinYaw, MaxYaw}`
     位置若原本是 WeaponStation 相对坐标，会被换算成车辆绝对坐标（PWS + 相对量），
     这样即使武器站数据被删掉，座位也不会漂。
  2. Weapons 里删掉 `PassengerMachineGun`（该位唯一的武器）。
  3. 删掉 `PassengerWeaponStation*` 系列字段（没有武器了，留着是死数据）。

用法：
  python tools/gen_leopard2_seat2.py leopard2a4 leopard2a7     # 按 id 处理 data/…/sbw/vehicles/<id>.json
  python tools/gen_leopard2_seat2.py --file <json 路径> …
"""
import json
import os
import sys

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DATA = os.path.join(REPO, "src", "main", "resources", "data", "dragonrise_reforge", "sbw", "vehicles")

PWS_FIELDS = (
    "PassengerWeaponStationPos",
    "PassengerWeaponStationBarrelPos",
    "PassengerWeaponStationTurnSpeed",
    "PassengerWeaponStationPitchRange",
    "PassengerWeaponStationYawRange",
    "PassengerWeaponStationControllerIndex",
)


def convert_second_seat(d):
    """就地改造载具数据 dict，返回做了哪些动作（幂等）。"""
    actions = []
    seats = d.get("Seats") or []
    if len(seats) >= 2:
        seat = seats[1]
        pws = d.get("PassengerWeaponStationPos") or [0, 0, 0]
        rel = seat.get("Position") or [0, 0, 0]
        transform = seat.get("Transform") or "Vehicle"
        if str(transform).startswith("WeaponStation"):
            pos = [round(pws[i] + rel[i], 4) for i in range(3)]
            actions.append("二号位坐标由武器站相对换算为车辆绝对 %s" % pos)
        else:
            pos = [round(float(v), 4) for v in rel]
        new_seat = {
            "BanHand": True,
            "HidePassenger": True,
            "Transform": "Vehicle",
            "Position": pos,
            "MinYaw": -95,
            "MaxYaw": 95,
        }
        if seat != new_seat:
            seats[1] = new_seat
            actions.append("二号位改为隐藏乘客位（无武器）")
        d["Seats"] = seats

    weapons = d.get("Weapons") or {}
    if "PassengerMachineGun" in weapons:
        weapons.pop("PassengerMachineGun")
        actions.append("删除 PassengerMachineGun")
    if weapons:
        d["Weapons"] = weapons
    else:
        d.pop("Weapons", None)

    for key in PWS_FIELDS:
        if key in d:
            d.pop(key)
            actions.append("删除 " + key)
    return actions


def patch_file(path):
    with open(path, encoding="utf-8-sig") as fp:
        d = json.load(fp)
    actions = convert_second_seat(d)
    if not actions:
        print("  %-14s 已是目标状态，跳过" % os.path.basename(path))
        return False
    with open(path, "w", encoding="utf-8") as fp:
        json.dump(d, fp, ensure_ascii=False, indent=2)
        fp.write("\n")
    print("  %-14s %s" % (os.path.basename(path), " / ".join(actions)))
    return True


def main(argv):
    if not argv:
        print(__doc__)
        return 2
    targets = []
    i = 0
    while i < len(argv):
        if argv[i] == "--file":
            targets.append(argv[i + 1])
            i += 2
            continue
        targets.append(os.path.join(DATA, argv[i] + ".json"))
        i += 1
    for path in targets:
        if not os.path.exists(path):
            print("!! 找不到", path)
            continue
        patch_file(path)
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv[1:]))
