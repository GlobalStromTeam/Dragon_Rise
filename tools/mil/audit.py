"""Check the actual exported SBM geometry (including the default gun poses) and atlas."""

import json
import sys
from collections import Counter, defaultdict

import numpy as np
from mesh import ASSETS, N
from render import WORK, Model


def surface_pairs(m):
    # Bucket parallel triangles, test plane distance, then use separating axes
    # in each candidate triangle's plane. Shared edges do not count.
    groups = defaultdict(list)
    n = m.n * np.sign(m.n[np.arange(len(m.n)), abs(m.n).argmax(1)])[:, None]
    for i, key in enumerate(n.round(3)):
        groups[tuple(key)].append(i)
    for group in groups.values():
        if len(group) < 2:
            continue
        t = m.p[group]
        lo = t.min(1)
        hi = t.max(1)
        ii, jj = np.triu_indices(len(group), 1)
        good = np.flatnonzero(((hi[ii] + 2e-6 >= lo[jj]) & (hi[jj] + 2e-6 >= lo[ii])).all(1))
        ii, jj = ii[good], jj[good]
        if not len(ii):
            continue
        normals = n[group][ii]
        a, b = t[ii], t[jj]
        ok = np.max(abs(((b - a[:, 0, None, :]) * normals[:, None, :]).sum(-1)), axis=1) < 2e-6
        a, b, normals = a[ok], b[ok], normals[ok]
        if not len(a):
            continue
        edge = np.concatenate([np.roll(q, 1, axis=1) - q for q in (a, b)], axis=1)
        axes = np.cross(normals[:, None, :], edge)
        axes /= np.linalg.norm(axes, axis=-1, keepdims=True)
        u, v = a @ axes.transpose(0, 2, 1), b @ axes.transpose(0, 2, 1)
        overlap = np.minimum(u.max(1), v.max(1)) - np.maximum(u.min(1), v.min(1))
        for i, j in zip(ii[ok][overlap.min(1) > 2e-6], jj[ok][overlap.min(1) > 2e-6]):
            yield group[i], group[j]


def atlas(name, snapshot):
    path = WORK / f"{snapshot}.geo.json" if snapshot else ASSETS / f"models/bedrock/vehicle/{name}.geo.json"
    bones = json.loads(path.read_text())["minecraft:geometry"][0]["bones"]
    occupancy = np.zeros((N, N), bool)
    conflicts = 0
    folded = 0
    total = 0
    for b in bones:
        mesh = b.get("poly_mesh")
        if not mesh:
            continue
        table = np.array(mesh["uvs"]) * N
        for poly in mesh["polys"]:
            total += 1
            coords = table[[i[2] for i in poly]]
            x, y = np.floor(coords.min(0) + 1e-5).astype(int)
            r, t = np.ceil(coords.max(0) - 1e-5).astype(int)
            assert 0 <= x <= r <= N and 0 <= y <= t <= N
            region = occupancy[y:t, x:r]
            conflicts += int(region.any())
            region[:] = True
            a, b = coords[1:-1] - coords[0], coords[2:] - coords[0]
            d = a[:, 0] * b[:, 1] - a[:, 1] * b[:, 0]
            folded += int(np.min(abs(d)) < 1e-8 or min(d) * max(d) < 0)
    print(name, "faces", total, "UV rectangles overlapping", conflicts, "folded/degenerate UVs", folded)
    return conflicts + folded


if __name__ == "__main__":
    for name in ("mi4", "mi8"):
        snapshot = "v1_" + name if "--before" in sys.argv else None
        m = Model(name, snapshot)
        pairs = list(surface_pairs(m))
        print(name, "triangles", len(m.tris), "coplanar triangle pairs", len(pairs))
        print(Counter((m.parts[i], m.parts[j]) for i, j in pairs).most_common(14))
        if "--detail" in sys.argv:
            for i, j in pairs[:8]:
                print(m.parts[i], m.parts[j], m.p[i].round(5), m.p[j].round(5))
        issues = atlas(name, snapshot)
        if not snapshot:
            assert not pairs and not issues, name
