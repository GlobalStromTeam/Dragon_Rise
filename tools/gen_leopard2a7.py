#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""leopard2a7 可跑履带生成器（模型改了尺寸，重跑这一个脚本即可）。

做什么（全部幂等，可反复跑）：
  1. 轮骨骼命名修正 `wheelL19` → `wheelL1`（authoring 笔误）。
  2. 删掉旧的静态履带大板 `cat`。
  3. **先清掉已有的履带骨骼**（`trackProfile_*` / `trackMov*` / `trackRot*`），
     再按当前模型的负重轮重新生成 —— 这就是"改了尺寸只要重跑"的关键。
  4. 路径 = 所有负重轮圆的凸包外扩 δ；皮带节宽度/中心取模型 `Wheel{L,R}Obb` 的包围盒；
     节距、厚度、δ、采样间距都按轮子半径等比缩放（参考半径 REF_RADIUS）。
  5. 补 `Build` 标记骨骼（挂在 `Obb` 下，datagen 闸门要求）。
  6. 输出 `tracks/leopard2a7.json`（约定与 leopard2a4 完全一致）。

坐标约定（与 A4 一致）：模型 1 格 = 16 px；路径点 `[y, z, rotX]`，`rotX = -degrees(atan2(dy, dz))`；
两侧共用同一条路径，方向由 `side` 选择；皮带宽度方向沿模型 X 轴（L 侧 = +X）。

用法：
  python tools/gen_leopard2a7.py                 # 就地重算仓库里的模型
  python tools/gen_leopard2a7.py --src <geo>     # 从别的模型出发
  python tools/gen_leopard2a7.py --dry           # 只打印参数，不写文件
"""
import json
import math
import os
import sys

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(REPO, "src", "main", "resources", "assets", "dragonrise_reforge")
OUT_MODEL = os.path.join(ASSETS, "models", "bedrock", "vehicle", "leopard2a7.geo.json")
OUT_TRACKS = os.path.join(ASSETS, "tracks", "leopard2a7.json")
# assets/dragonrise_reforge/geo/ 是 GeckoLib 的自动加载目录，只放 GeckoLib 模型；
# 车辆/SBM 模型必须放 models/bedrock/vehicle/，否则客户端启动时 GeckoLib 会去解析它并崩在
# "Array must have size 1, but has size 3"。这里顺手清理误放的副本。
FORBIDDEN_GEO = os.path.join(ASSETS, "geo", "leopard2a7.geo.json")

MODEL_ID = "dragonrise_reforge:models/bedrock/vehicle/leopard2a7.geo.json"
BONE_GROUP = "trackProfile_leopard2a7"
PARENT_BONE = "track"

# 参考尺寸：第一次生成时的 A7（用来把履带参数按轮子半径等比换算）
REF_RADIUS = 4.399
REF_PITCH = 3.91
REF_THICK = 1.20
REF_DELTA = 1.00
REF_WIDTH_RATIO = 0.887      # 皮带宽度 / WheelObb 宽度
POINT_STEP = 0.75            # tracks json 采样间距（px，按比例缩放）
HELPER_WHEEL_EXCLUDE = {"wheell", "wheelr", "wheelleftobb", "wheelrightobb"}


# ------------------------------------------------------------------ 几何工具

def convex_hull(points):
    """Andrew monotone chain，points = [(z, y)]。"""
    pts = sorted(set(points))
    if len(pts) <= 2:
        return pts

    def cross(o, a, b):
        return (a[0] - o[0]) * (b[1] - o[1]) - (a[1] - o[1]) * (b[0] - o[0])

    lower = []
    for p in pts:
        while len(lower) >= 2 and cross(lower[-2], lower[-1], p) <= 0:
            lower.pop()
        lower.append(p)
    upper = []
    for p in reversed(pts):
        while len(upper) >= 2 and cross(upper[-2], upper[-1], p) <= 0:
            upper.pop()
        upper.append(p)
    return lower[:-1] + upper[:-1]


def resample_closed(poly, step):
    n = len(poly)
    seg = [math.dist(poly[i], poly[(i + 1) % n]) for i in range(n)]
    total = sum(seg)
    if total <= 0:
        raise SystemExit("履带路径长度为 0，检查负重轮位置")
    count = max(8, int(round(total / step)))
    out, acc, i = [], 0.0, 0
    for k in range(count):
        target = total * k / count
        while i < n - 1 and acc + seg[i] < target:
            acc += seg[i]
            i += 1
        t = 0.0 if seg[i] == 0 else (target - acc) / seg[i]
        a, b = poly[i], poly[(i + 1) % n]
        out.append((a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t))
    return out, total


def tangent_deg(pts, i):
    a, b = pts[(i - 1) % len(pts)], pts[(i + 1) % len(pts)]
    return math.degrees(math.atan2(b[1] - a[1], b[0] - a[0]))


# ------------------------------------------------------------------ 模型分析

class Rig:
    def __init__(self, geo):
        self.geo = geo
        self.bones = geo["bones"]
        self.by_name = {b["name"]: b for b in self.bones}

    def wheel_circles(self):
        """[(y, z, r)]，左右在 YZ 上同构，按 (y, z) 去重。"""
        out = {}
        for b in self.bones:
            low = b["name"].lower()
            if not low.startswith(("wheell", "wheelr")) or low in HELPER_WHEEL_EXCLUDE:
                continue
            cubes = b.get("cubes") or []
            if not cubes:
                continue
            r = max(max(c["size"][1] for c in cubes), max(c["size"][2] for c in cubes)) / 2.0
            out[(round(b["pivot"][1], 3), round(b["pivot"][2], 3))] = r
        if not out:
            raise SystemExit("模型里找不到负重轮骨骼（wheelL*/wheelR*）")
        return [(y, z, r) for (y, z), r in out.items()]

    @staticmethod
    def wheel_radius(circles):
        """负重轮半径中位数（惰轮/主动轮偏小，不参与换算基准）。"""
        rs = sorted(r for _, _, r in circles)
        return rs[len(rs) // 2]

    def belt_section(self):
        """皮带宽度与中心 |x|：取 WheelLeftObb / WheelRightObb 的包围盒。"""
        widths, centers = [], []
        for name in ("WheelLeftObb", "WheelRightObb"):
            cubes = (self.by_name.get(name) or {}).get("cubes") or []
            if not cubes:
                continue
            lo, hi = 1e9, -1e9
            for c in cubes:
                x0 = c["origin"][0]
                x1 = x0 + c["size"][0]
                lo, hi = min(lo, x0, x1), max(hi, x0, x1)
            widths.append(abs(hi - lo))
            centers.append(abs(hi + lo) / 2.0)
        if widths:
            return max(widths) * REF_WIDTH_RATIO, max(centers)
        xs = [abs(b["pivot"][0]) for b in self.bones
              if b["name"].lower().startswith(("wheell", "wheelr")) and b.get("cubes")]
        return 0.887 * 11.0, (max(xs) if xs else 1.0)

    def muzzle_offset_blocks(self):
        """炮口相对 barrel 骨骼的进深（格），给载具数据的 Cannon ShootPos 用。"""
        barrel = self.by_name.get("barrel")
        if not barrel:
            return None
        zs = []
        names = ["barrel"] + [b["name"] for b in self.bones if b.get("parent") == "barrel"]
        for n in names:
            for c in (self.by_name.get(n, {}).get("cubes") or []):
                zs.extend([c["origin"][2], c["origin"][2] + c["size"][2]])
        if not zs:
            return None
        return (barrel["pivot"][2] - min(zs)) / 16.0


# ------------------------------------------------------------------ 履带构造

def build_path(circles, delta, step):
    pts = []
    for (y, z, r) in circles:
        rr = r + delta
        for k in range(180):
            a = 2 * math.pi * k / 180
            pts.append((z + rr * math.sin(a), y + rr * math.cos(a)))
    poly = convex_hull(pts)
    # 起点取「顶部靠后」，并让顶面朝 -Z（与 A4 数据同序）
    top_i = max(range(len(poly)), key=lambda i: (poly[i][1], poly[i][0]))
    poly = poly[top_i:] + poly[:top_i]
    if poly[1][0] > poly[0][0]:
        poly = [poly[0]] + list(reversed(poly[1:]))
    samples, total = resample_closed(poly, step)
    return [[round(y, 5), round(z, 5), round(-tangent_deg(samples, i), 5)]
            for i, (z, y) in enumerate(samples)], total


def link_bones(side, samples, total, pitch, thickness, width, x_center, uv_base):
    links = max(8, int(round(total / pitch)))
    pitch = total / links
    n = len(samples)
    bones = []
    for i in range(links):
        u = (pitch * i) / total * (n - 1)
        f = min(int(u), n - 2)
        frac = u - f
        a, b = samples[f], samples[f + 1]
        y = a[0] + (b[0] - a[0]) * frac
        z = a[1] + (b[1] - a[1]) * frac
        rot_x = a[2] + (b[2] - a[2]) * frac
        x = x_center if side == "L" else -x_center
        pivot = [round(x, 5), round(y, 5), round(z, 5)]
        u0, v0 = uv_base
        uv_side = {"uv": [u0, v0], "uv_size": [round(width, 3), round(thickness, 3)]}
        uv_face = {"uv": [u0, v0], "uv_size": [round(width, 3), round(pitch * 0.92, 3)]}
        mov = "trackMov%s%d" % (side, i)
        rot = "trackRot%s%d" % (side, i)
        bones.append({"name": mov, "parent": BONE_GROUP, "pivot": pivot})
        bones.append({
            "name": rot,
            "parent": mov,
            "pivot": pivot,
            "rotation": [round(-rot_x, 5), 0, 0],
            "cubes": [{
                "origin": [round(pivot[0] - width / 2, 5),
                           round(pivot[1] - pitch * 0.46, 5),
                           round(pivot[2] - thickness / 2, 5)],
                "size": [round(width, 5), round(pitch * 0.92, 5), round(thickness, 5)],
                "pivot": pivot,
                "rotation": [90, 0, 0],
                "uv": {"north": uv_side, "east": uv_side, "south": uv_side,
                       "west": uv_side, "up": uv_face, "down": uv_face},
            }],
        })
    return bones, links, pitch


def pick_uv_base(bones):
    """履带贴图取样点：有旧 cat 板就沿用它的 UV 区，否则退回贴图左下角。"""
    best, area = None, -1.0
    for b in bones:
        if b["name"] != "cat":
            continue
        for c in b.get("cubes") or []:
            for face in (c.get("uv") or {}).values():
                w, h = face.get("uv_size", [0, 0])
                if abs(w * h) > area:
                    best, area = face, abs(w * h)
    if best:
        return float(best["uv"][0]) + 0.5, float(best["uv"][1]) + 0.5
    return 0.5, 0.5


# ------------------------------------------------------------------ 主流程

def main():
    argv = sys.argv[1:]
    src = OUT_MODEL
    dry = "--dry" in argv
    if "--src" in argv:
        src = argv[argv.index("--src") + 1]

    with open(src, encoding="utf-8-sig") as fp:
        root = json.load(fp)
    geo = root["minecraft:geometry"][0]

    # 1) 轮骨骼改名
    renamed = []
    for b in geo["bones"]:
        if b["name"] == "wheelL19":
            b["name"] = "wheelL1"
            renamed.append("wheelL19 -> wheelL1")

    # 2) 记下旧 cat 的 UV 取样区，再删静态履带板
    uv_base = pick_uv_base(geo["bones"])
    before = len(geo["bones"])
    geo["bones"] = [b for b in geo["bones"] if b["name"] != "cat"]
    dropped_cat = before - len(geo["bones"])

    # 3) 清掉旧履带（幂等：改尺寸后重跑靠这一步）
    kept, stale = [], 0
    for b in geo["bones"]:
        n = b["name"]
        if n == BONE_GROUP or n.startswith("trackMov") or n.startswith("trackRot"):
            stale += 1
            continue
        kept.append(b)
    geo["bones"] = kept

    # 4) 按当前模型算参数
    rig = Rig(geo)
    circles = rig.wheel_circles()
    radius = rig.wheel_radius(circles)
    k = radius / REF_RADIUS
    pitch = REF_PITCH * k
    thickness = REF_THICK * k
    delta = REF_DELTA * k
    step = POINT_STEP * k
    width, x_center = rig.belt_section()

    samples, total = build_path(circles, delta, step)
    belt = [{"name": BONE_GROUP, "parent": PARENT_BONE, "pivot": [0, 0, 0]}]
    info = {}
    for side in ("L", "R"):
        lb, links, real_pitch = link_bones(side, samples, total, pitch, thickness,
                                           width, x_center, uv_base)
        belt.extend(lb)
        info[side] = (links, real_pitch)
    geo["bones"].extend(belt)

    # 5) Build 标记骨骼
    added_build = False
    if not any(b["name"] == "Build" for b in geo["bones"]):
        geo["bones"].append({"name": "Build", "parent": "Obb",
                             "pivot": [0.0, round(radius * 4.6, 3), 0.0]})
        added_build = True

    tracks = {
        "model": MODEL_ID,
        "loops": [
            {"links": info[s][0], "length": round(total, 4), "radius": round(radius, 4),
             "points": samples, "side": s, "first": 0}
            for s in ("L", "R")
        ],
    }

    muzzle = rig.muzzle_offset_blocks()

    print("源模型:", os.path.relpath(src, REPO) if src.startswith(REPO) else src)
    print("轮子改名:", renamed or "无")
    print("移除 cat:", dropped_cat, " 清掉旧履带骨骼:", stale)
    print("负重轮圆: %d 个, 基准半径 %.3f px (k=%.3f)" % (len(circles), radius, k))
    print("履带: 周长 %.3f px, 节距 %.3f, 厚度 %.3f, 外扩 %.3f, 宽 %.3f, 中心 |x| %.3f"
          % (total, pitch, thickness, delta, width, x_center))
    for s in ("L", "R"):
        print("  侧 %s: links=%d pitch=%.3f 骨骼=%d" % (s, info[s][0], info[s][1], info[s][0] * 2))
    print("Build 骨骼:", "新增" if added_build else "已存在")
    print("炮口进深(给 ShootPos 用): %s 格" % (round(muzzle, 4) if muzzle else "无 barrel 骨骼"))
    print("总骨骼: %d  总 cube: %d" % (len(geo["bones"]),
                                  sum(len(b.get("cubes") or []) for b in geo["bones"])))

    if dry:
        print("--dry：不写文件")
        return

    os.makedirs(os.path.dirname(OUT_MODEL), exist_ok=True)
    with open(OUT_MODEL, "w", encoding="utf-8") as fp:
        json.dump(root, fp, ensure_ascii=False, separators=(",", ":"))
    print("写出", os.path.relpath(OUT_MODEL, REPO))
    os.makedirs(os.path.dirname(OUT_TRACKS), exist_ok=True)
    with open(OUT_TRACKS, "w", encoding="utf-8") as fp:
        json.dump(tracks, fp, ensure_ascii=False, separators=(",", ":"))
    print("写出", os.path.relpath(OUT_TRACKS, REPO))
    if os.path.exists(FORBIDDEN_GEO):
        os.remove(FORBIDDEN_GEO)
        print("已删除 GeckoLib 目录里的副本:", os.path.relpath(FORBIDDEN_GEO, REPO))


if __name__ == "__main__":
    main()
