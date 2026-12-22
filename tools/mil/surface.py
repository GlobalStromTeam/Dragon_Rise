"""Resolve coplanar interfaces before export. SBW draws both sides of every opaque triangle."""

from collections import defaultdict

import numpy as np

EPS = 1.0e-7


def pieces(subject, mask, normal):
    # Convex polygon difference. Interpolate the original UV at each cut.
    live = subject
    outside = []
    for a, b in zip(mask, np.roll(mask, -1, axis=0)):
        inward = np.cross(normal, b - a)
        dist = (live[:, :3] - a) @ inward
        dist[np.abs(dist) < EPS * np.linalg.norm(inward)] = 0
        if max(dist) <= 0:
            return [subject]
        if min(dist) >= 0:
            continue
        keep = []
        other = []
        for i, q in enumerate(live):
            d, e = dist[i - 1], dist[i]
            if d * e < 0:
                point = live[i - 1] + (q - live[i - 1]) * (d / (d - e))
                keep.append(point)
                other.append(point)
            if e >= 0:
                keep.append(q)
            if e <= 0:
                other.append(q)
        outside.append(np.array(other))
        live = np.array(keep)
    return outside


def clear_contact_faces(parts):
    # Clip only within one bone. Independently moving parts may separate during animation.
    planes = defaultdict(list)
    for (bone, _), layer in parts.items():
        for i, (xyz, uv, key) in enumerate(layer):
            n = np.cross(xyz[1] - xyz[0], xyz[2] - xyz[0])
            n /= np.linalg.norm(n)
            if len(xyz) > 3 and abs((xyz[3] - xyz[0]) @ n) > EPS:
                continue
            plane = np.r_[n, n @ xyz[0]] * np.sign(n[abs(n).argmax()])
            area = abs(np.cross(xyz - xyz[0], np.roll(xyz, -1, axis=0) - xyz[0]).sum(axis=0) @ n)
            planes[(bone, *np.round(plane, 6))].append((area, xyz.min(0), xyz.max(0), xyz, n, i, layer))
    changes = 0
    for group in planes.values():
        if len(group) < 2:
            continue
        group.sort(key=lambda t: -t[0])
        lows = np.array([v[1] for v in group])
        highs = np.array([v[2] for v in group])
        for k, (_, lo, hi, xyz, n, i, layer) in enumerate(group):
            axes = np.arange(3) != abs(n).argmax()
            candidates = np.flatnonzero(((highs[:k] - lo > EPS) & (hi - lows[:k] > EPS))[:, axes].all(axis=1))
            if not len(candidates):
                continue
            _, uv, key = layer[i]
            original = np.c_[xyz, uv]
            fragments = [original]
            for j in candidates:
                mask = group[j]
                fragments = [q for f in fragments for q in pieces(f, mask[3], mask[4])]
                if not fragments:
                    break
            if len(fragments) == 1 and fragments[0] is original:
                continue
            changes += 1
            layer[i] = None
            for f in fragments:
                for j in range(1, len(f) - 1):
                    q = f[[0, j, j + 1]]
                    a, b, c = q[:, :3]
                    if np.linalg.norm(np.cross(b - a, c - a)) > 1e-7:
                        layer.append((q[:, :3], q[:, 3:], key))
    for layer in parts.values():
        layer[:] = [f for f in layer if f is not None]
    print("Resolved coplanar contacts", changes)
