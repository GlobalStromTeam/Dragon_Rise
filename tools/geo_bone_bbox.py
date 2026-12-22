#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""按骨骼层级 + 方块自身旋转，精确计算每个骨骼的世界空间包围盒（模型单位 / 方块）。"""
import os
import sys
import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import vehicle_icon_render as v  # noqa: E402


def bone_world_aabb(model, bone_name, cache):
    """返回该骨骼自身 cube 的世界 AABB（不含子骨骼），单位=模型像素。"""
    bone = model.bones[bone_name]
    m = model.bone_matrix(bone_name, cache)
    if not bone.cubes:
        return None
    lo = np.array([1e18] * 3)
    hi = np.array([-1e18] * 3)
    for cube in bone.cubes:
        origin = np.array(cube["origin"], dtype=float)
        size = np.array(cube["size"], dtype=float)
        corners = np.array([
            [0, 0, 0], [size[0], 0, 0], [size[0], size[1], 0], [0, size[1], 0],
            [0, 0, size[2]], [size[0], 0, size[2]], [size[0], size[1], size[2]], [0, size[1], size[2]],
        ]) + origin
        if "rotation" in cube:
            pivot = np.array(cube["pivot"], dtype=float)
            r = v.euler_matrix(*cube["rotation"])
            corners = (r @ (corners - pivot).T).T + pivot
        corners = (m @ np.hstack([corners, np.ones((8, 1))]).T).T[:, :3]
        lo = np.minimum(lo, corners.min(axis=0))
        hi = np.maximum(hi, corners.max(axis=0))
    return lo, hi


def subtree_aabb(model, bone_name, cache, acc):
    """含子骨骼的累积 AABB。"""
    r = bone_world_aabb(model, bone_name, cache)
    if r is not None:
        lo, hi = r
        if bone_name not in acc:
            acc[bone_name] = [lo.copy(), hi.copy()]
        else:
            acc[bone_name][0] = np.minimum(acc[bone_name][0], lo)
            acc[bone_name][1] = np.maximum(acc[bone_name][1], hi)
    children = [b.name for b in model.bone_list if b.parent == bone_name]
    for c in children:
        sub = subtree_aabb(model, c, cache, acc)
        if sub is not None:
            if bone_name not in acc:
                acc[bone_name] = [sub[0].copy(), sub[1].copy()]
            else:
                acc[bone_name][0] = np.minimum(acc[bone_name][0], sub[0])
                acc[bone_name][1] = np.maximum(acc[bone_name][1], sub[1])
    return acc.get(bone_name)


def main():
    path = sys.argv[1]
    model = v.Model(path)
    cache = {}
    acc = {}
    for b in model.bone_list:
        subtree_aabb(model, b.name, cache, acc)

    def fmt(lo, hi):
        return "X[%7.2f,%7.2f] Y[%7.2f,%7.2f] Z[%8.2f,%8.2f]  块: X[%6.2f,%6.2f] Y[%6.2f,%6.2f] Z[%7.2f,%7.2f]" % (
            lo[0], hi[0], lo[1], hi[1], lo[2], hi[2],
            lo[0] / 16, hi[0] / 16, lo[1] / 16, hi[1] / 16, lo[2] / 16, hi[2] / 16)

    print("=== 各骨骼(含子树)世界包围盒 ===")
    order = [b.name for b in model.bone_list]
    for name in order:
        if name in acc:
            lo, hi = acc[name]
            print("%-14s %s" % (name, fmt(lo, hi)))

    all_lo = np.array([1e18] * 3)
    all_hi = np.array([-1e18] * 3)
    for b in model.bone_list:
        for cube in b.cubes:
            origin = np.array(cube["origin"], dtype=float)
            size = np.array(cube["size"], dtype=float)
            corners = np.array([
                [0, 0, 0], [size[0], 0, 0], [size[0], size[1], 0], [0, size[1], 0],
                [0, 0, size[2]], [size[0], 0, size[2]], [size[0], size[1], size[2]], [0, size[1], size[2]],
            ]) + origin
            if "rotation" in cube:
                pivot = np.array(cube["pivot"], dtype=float)
                r = v.euler_matrix(*cube["rotation"])
                corners = (r @ (corners - pivot).T).T + pivot
            m = model.bone_matrix(b.name, cache)
            corners = (m @ np.hstack([corners, np.ones((8, 1))]).T).T[:, :3]
            all_lo = np.minimum(all_lo, corners.min(axis=0))
            all_hi = np.maximum(all_hi, corners.max(axis=0))
    print("\n=== 整模型 ===")
    print(fmt(all_lo, all_hi))
    print("中心 XZ(块) = (%.3f, %.3f)  尺寸(块) = X%.2f Y%.2f Z%.2f" % (
        (all_lo[0] + all_hi[0]) / 32, (all_lo[2] + all_hi[2]) / 32,
        (all_hi[0] - all_lo[0]) / 16, (all_hi[1] - all_lo[1]) / 16, (all_hi[2] - all_lo[2]) / 16))


if __name__ == "__main__":
    main()
