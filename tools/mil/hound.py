"""Mi-4AV body, in the original reference frame. No additional beam scaling."""

import json

import numpy as np
from mesh import ART, V, Y, Z, unit


def shell(m):
    data = json.loads((ART / "mi4_shell.json").read_text())
    points = V(data["vertices"])
    m.bone("move_windscreen")
    for label, indices in data["groups"].items():
        glass = label in ("Canopy", "Chin windows", "Portholes")
        m.part("Flight glazing" if label == "Canopy" else label, "move_windscreen" if glass else "body")
        for tri in points[indices]:
            a, b, c = tri
            n = unit(np.cross(c - a, b - a))
            x, y, z = tri.mean(axis=0)
            if glass:
                mat = "blue" if label == "Portholes" or y < 1.5 else "glass"
            elif label == "Light lenses":
                mat = "ivory"
            elif label == "Cowl screens":
                mat = "dark"
            elif label == "Cooling gills":
                mat = "deep" if n[2] > 0.2 else "paint"
            elif label in ("Engine ducts", "Tail bumper"):
                mat = "metal"
            elif label == "Stabilizers" and abs(x) > 0.845:
                mat = "red"
            elif y < 1.31 or n[1] < -0.51:
                mat = "shade"
            elif n[1] > 0.58:
                mat = "light"
            else:
                mat = "paint"
            style = (
                "skin"
                if label in ("Mi-4 monocoque", "Clamshells", "Sliding canopy", "Tail boom and fin")
                else "flat"
            )
            m.face(tri, mat, n, style)
    for s in [1, -1]:
        m.part("Nose cooling grille")
        # The source has two slots, with a vertical spine in between.
        m.face(
            [
                (s * 0.008, 2.144, -3.952),
                (s * 0.292, 2.144, -3.91),
                (s * 0.285, 2.614, -3.686),
                (s * 0.008, 2.64, -3.72),
            ],
            "void",
            Y - Z,
            "flat",
        )
        for x in [0.064, 0.138, 0.21]:
            a = V([s * x, 2.166, -4.015 + 0.46 * x * x])
            b = V([s * x, 2.37, -3.951 + 0.46 * x * x])
            c = V([s * x, 2.574 - 0.14 * x, -3.83 + 0.46 * x * x])
            m.beam(a, b, 0.031, "shade")
            m.beam(b, c, 0.03, "shade")
        m.part("Engine screens and trim")
        for i in range(6):
            z = -3.492 + 0.11 * i
            x = [0.755, 0.802, 0.841, 0.879, 0.906, 0.93][i]
            m.beam(
                (s * (x - 0.016), 1.754, z), (s * x, 2.179 - 0.076 * (z + 3.492), z + 0.013), 0.033, "deep"
            )
        # Cover the sockets for the original hardware with inset covers.
        m.pipe((s * 0.405, 3.609, 0.920), (s * 0.475, 3.676, 0.920), 0.079, "metal")
        m.box((s * 0.951, 1.68, -0.397), (0.042, 0.136, 0.219), "shade", "panel")
        m.box((s * 0.97, 2.056, 2.217), (0.076, 0.088, 0.168), "metal", "panel")
        m.box((s * 0.953, 1.107, 2.272), (0.069, 0.073, 0.158), "shade")
        m.box((s * 0.991, 2.395, 0.468), (0.082, 0.111, 0.115), "shade")
        m.box((s * 0.98, 2.419, 0.468), (0.105, 0.041, 0.132), "edge")
    m.part("Tail bumper link")
    m.beam((0, 1.446, 10.78), (0, 2.352, 11.185), 0.042, "metal")
    m.part("Ventral shell plugs")
    m.box((0, 0.744, -2.268), (0.421, 0.235, 0.382), "shade", "panel")
    m.box((0, 0.676, -2.041), (0.424, 0.289, 0.259), "deep", "panel")
    m.part("Cabin liners")
    m.box((-0.814, 1.419, 0.316), (0.04, 0.635, 3.514), "liner", "panel")
    m.box((0.815, 1.433, -0.244), (0.04, 0.587, 2.181), "liner", "panel")
    m.box((0.849, 1.004, 1.414), (0.293, 0.109, 0.96), "metal", "tread")
    m.box((0.81, 0.901, 1.414), (0.197, 0.178, 0.943), "shade")
    for s in [1, -1]:
        m.part("Engine screens and trim")
        # Forward facing scoop in front of the cockpit door.
        m.pipe((s * 1.037, 2.31, -2.105), (s * 1.037, 2.31, -2.083), 0.157, "void")
        for i in range(3):
            m.beam(
                (s * (0.965 + 0.068 * i), 2.2, -2.115),
                (s * (0.978 + 0.068 * i), 2.435, -2.115),
                0.016,
                "metal",
            )
        m.part("Windshield wipers")
        m.beam((s * 0.456, 3.25, -2.153), (s * 0.625, 3.552, -1.908), 0.019, "metal")
        m.beam((s * 0.6, 3.458, -1.977), (s * 0.631, 3.737, -1.742), 0.023, "dark")
        m.part("Undercarriage sockets")
        m.box((s * 0.921, 2.574, 0.574), (0.128, 0.146, 0.155), "shade", "panel")
        m.part("Canopy fittings")
        m.beam((s * 0.821, 3.274, -1.492), (s * 0.823, 3.28, -1.365), 0.032, "metal")
        m.box((s * 0.94, 2.489, -0.835), (0.105, 0.086, 0.136), "shade")
        m.box((s * 0.991, 2.498, -0.851), (0.053, 0.051, 0.076), "red" if s == 1 else "green")
        m.part("Cargo rails")
        m.beam((s * 0.88, 2.465, 0.958), (s * 0.883, 2.396, 1.969), 0.044, "edge")
    m.part("Boarding step")
    for z in [1.05, 1.813]:
        m.beam((0.752, 0.93, z), (1.121, 0.59, z), 0.047, "metal")
    m.box((1.134, 0.572, 1.433), (0.196, 0.049, 0.84), "alloy", "tread")
    m.part("Rear roof aerial")
    m.beam((0, 3.356, 3.14), (0, 3.815, 3.19), 0.054, "shade")
    m.beam((0, 4.039, 0.172), (0, 3.816, 3.192), 0.019, "dark")
    m.beam((0, 3.816, 3.192), (0, 2.985, 8.288), 0.019, "metal")
    m.box((0, 3.777, 12.68), (0.115, 0.092, 0.129), "red")
    # Close the non-operable chin mount without adding a second weapon.
    m.part("Ventral cabin")
    m.box((0, 0.899, -2.299), (0.54, 0.295, 0.225), "metal", "panel")
    m.part("Forward bulkhead")
    m.box((0, 1.827, -1.526), (1.605, 1.406, 0.094), "liner", "panel")
    m.box((0, 3.276, -0.368), (1.208, 1.055, 0.085), "liner", "panel")


def skin(tile, pts, uv):
    """Paint registration and seams in airframe space directly into disjoint UV islands."""
    from PIL import Image

    w, h = tile.size
    x0, _, z0 = pts.mean(axis=0)
    if w * h <= 6 and abs(x0) < 0.8:
        return tile
    v, u = np.mgrid[:h, :w]
    chart = np.c_[uv, np.ones(3)]
    xyz = np.stack([(u + 0.5) / w, (v + 0.5) / h, np.ones_like(u)], axis=-1) @ np.linalg.solve(chart, pts)
    x, y, z = np.moveaxis(xyz, -1, 0)
    a = np.array(tile, dtype=int)
    # Panel joints follow the incline of the belly and the conical tail.
    line = z + 0.064 * y
    cuts = np.array([-3.33, -2.06, -1.323, 0.734, 2.415, 4.58, 6.49, 8.373, 10.281, 11.666])
    dist = cuts[np.argmin(abs(line[:, :, None] - cuts), axis=2)] - line
    flank = (abs(x) > 0.64) & (y < 2.64) & (z < 2.4)
    joint = y + 0.073 * z - 1.327
    a[(abs(dist) < 0.018) | (flank & (abs(joint) < 0.016))] -= 16
    a[
        ((dist > 0.021) & (dist < 0.057) & ((y * 9).astype(int) % 4 < 2))
        | (flank & (joint > 0.016) & (joint < 0.061) & ((z * 8).astype(int) % 7 < 3))
    ] += 32
    # A small number of broken, pixel-width edge highlights.
    a[(abs(y + 0.078 * z - 2.606) < 0.024) & (abs(x) > 0.804) & ((z * 7).astype(int) % 6 < 3)] += 38
    a[(abs(y + 0.046 * z - 3.325) < 0.027) & (z > 4.4) & ((z * 8).astype(int) % 9 < 4)] += 28
    # Red star with a narrow cream border, plus tactical number on each side.
    if abs(x0) > 0.76 and z0 < 1.6:
        for cx, cy, radius in [(-0.195, 1.614, 0.302)]:
            dx, dy = z - cx, y - cy
            angle = (np.arctan2(dx, dy) + np.pi / 5) % (np.pi * 0.4) - np.pi / 5
            rad = np.sqrt(dx * dx + dy * dy)
            value = rad * (np.cos(angle) + 3.07768 * np.abs(np.sin(angle)))
            a[flank & (value < radius * 1.19)] = [215, 214, 193]
            a[flank & (value < radius)] = [182, 52, 40]
        for off, num in [(-0.135, "0"), (0.135, "4")]:
            dx, dy = (z + 1.045) * np.sign(x) - off, y - 1.65
            outer = (abs(dx) < 0.104) & (abs(dy) < 0.173)
            ink = (
                ((abs(dx) > 0.056) | (abs(dy) > 0.124))
                if num == "0"
                else ((abs(dy) < 0.028) | (dx > 0.055) | ((dx < -0.053) & (dy > 0)))
            )
            a[flank & outer & ink] = [218, 215, 192]
    return Image.fromarray(np.clip(a, 0, 255).astype("uint8"))
