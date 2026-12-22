#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""按 SuperbWarfare 的运行时骨骼白名单检查 geo 模型：哪些骨骼会被 SBM 保留、哪些会被折叠。
用法:
    py tools/sbw_bone_audit.py <geo.json> [<geo.json> ...]
"""
import json
import re
import sys

# 与 SBW VehicleModelReloadListener.PATTERNS 保持一致
PATTERNS = [
    r"^w_.*", r"^root$", r"^move_.*", r"^flare.*", r"^laser.*", r"^wheel[LR].*",
    r"^track.*", r"^shell.*", r"^.*_dogTag_(?<w>\d+)x(?<h>\d+)$".replace("(?<w>", "(").replace("(?<h>", "("),
    r"^dummy_.*", r"^waterMask$", r"^passengerWeaponStation$", r"^base$", r"^turret$",
    r"^barrel$", r"^passengerWeaponStationYaw$", r"^passengerWeaponStationPitch$",
]
RX = [re.compile(p) for p in PATTERNS]


def kept(name):
    return any(p.match(name) for p in RX)


def dump(path):
    data = json.load(open(path, encoding="utf-8"))
    print("#" * 20, path, "#" * 20)
    for geo in data["minecraft:geometry"]:
        desc = geo.get("description", {})
        bones = geo.get("bones", [])
        cubes = sum(len(b.get("cubes", []) or []) for b in bones)
        print("identifier=%s  texture=%sx%s  visible_bounds=%sx%s  bones=%d cubes=%d"
              % (desc.get("identifier"), desc.get("texture_width"), desc.get("texture_height"),
                 desc.get("visible_bounds_width"), desc.get("visible_bounds_height"), len(bones), cubes))
        print("-- runtime bones %d / %d --" % (sum(1 for b in bones if kept(b["name"])), len(bones)))
        for b in bones:
            mark = "(KEEP)" if kept(b["name"]) else "(FOLD)"
            pivot = ",".join("%.1f" % v for v in (b.get("pivot") or [0, 0, 0]))
            rot = ",".join("%.1f" % v for v in b["rotation"]) if b.get("rotation") else "-"
            print("  %-24s parent=%-22s pivot=(%-22s) rot=(%-14s) cubes=%-4d %s"
                  % (b["name"], b.get("parent", "-"), pivot, rot, len(b.get("cubes", []) or []), mark))


if __name__ == "__main__":
    for p in sys.argv[1:]:
        dump(p)
        print()
