"""Run with Python 3, Pillow and numpy. Rebuilds only the two Mil aircraft."""

import itertools
from math import cos, pi, sin

import numpy as np
from hound import shell
from mesh import Mesh, V, X, Y, Z
from nose import flight_deck

SIDES = (1, -1)


def star(m, c, n, u, v, r):
    for size, offset, mat in [(1.14, 0, "ivory"), (1, 0.004, "red")]:
        p = V(c) + offset * n
        ring = [
            p + size * r * (1 if i % 2 == 0 else 0.43) * (u * sin(i * pi / 5) + v * cos(i * pi / 5))
            for i in range(10)
        ]
        for i in range(10):
            m.face([p, ring[i - 1], ring[i]], mat, n, "flat")


def number(m, p, s, digits):
    for j, digit in enumerate(digits):
        segs = {"0": "abcdef", "4": "bcfg", "8": "abcdefg", "2": "abdeg", "3": "abcdg"}[digit]
        for k, (x, y, w, h) in enumerate(
            [
                (0, 1, 1.22, 0.24),
                (0.5, 0.5, 0.24, 1),
                (0.5, -0.5, 0.24, 1),
                (0, -1, 1.22, 0.24),
                (-0.5, -0.5, 0.24, 1),
                (-0.5, 0.5, 0.24, 1),
                (0, 0, 1.22, 0.24),
            ]
        ):
            if "abcdefg"[k] in segs:
                c = V(p) + s * (0.3 * (j - 0.5) + x * 0.18) * Z + y * 0.18 * Y
                m.face(
                    [
                        c + i * 0.09 * w * Z + j2 * 0.09 * h * Y
                        for i, j2 in [(-1, -1), (1, -1), (1, 1), (-1, 1)]
                    ],
                    "ivory",
                    s * X,
                    "flat",
                )


def hip_shell(m):
    # stations: z, half-beam, keel, lower chine, waist sill, shoulder, crown
    stations = [
        (-2.68, 1.46, 0.8, 1.02, 1.85, 3.06, 3.39),
        (2.8, 1.46, 0.8, 1.02, 1.85, 3.06, 3.39),
        (3.38, 1.35, 0.94, 1.18, 1.89, 3.08, 3.36),
        (4.01, 1.06, 1.31, 1.57, 2.05, 3.06, 3.32),
        (4.56, 0.64, 1.94, 2.13, 2.39, 3, 3.18),
        (4.88, 0.33, 2.54, 2.63, 2.74, 2.92, 3.06),
    ]
    boxstart, boxend, door0, door1 = -2.68, 2.8, -2.65, -1.12
    windows = [-0.67, 0.18, 1.03, 1.88]
    floor, roof, wall = 1.04, 3.06, 1.46

    def ring(row):
        z, w, a, b, c, d, e = row
        side = [
            (0.57 * w, a),
            (0.91 * w, b),
            (w, b + (c - b) * 0.34),
            (w, c),
            (0.93 * w if z < boxstart or z > boxend else w, d),
            (0.61 * w, e),
        ]
        return V([(x, y, z) for x, y in side] + [(-x, y, z) for x, y in side[::-1]])

    rings = list(map(ring, stations))
    mats = [
        "shade",
        "paint",
        "paint",
        "paint",
        "light",
        "light",
        "light",
        "paint",
        "paint",
        "paint",
        "shade",
        "deep",
    ]
    cabin_index = 0
    for i, (a, b) in enumerate(itertools.pairwise(rings)):
        m.part("Cabin shell" if i == cabin_index else "Clamshells" if i > cabin_index else "Forebody")
        skip = [1, 2, 3, 7, 8, 9] if i == cabin_index else []
        m.join(a, b, mats, "panel", skip)
    flight_deck(m)
    m.cap(rings[-1], "paint", Z)
    for s in SIDES:
        m.part("Port panels" if s > 0 else "Starboard panels")
        xx = s * wall
        low = stations[cabin_index][3]

        def panel(z0, z1, y0, y1, mat="paint", xx=xx, s=s):
            if z1 - z0 > 0.005 and y1 - y0 > 0.005:
                m.box((xx - s * 0.04, (y0 + y1) / 2, (z0 + z1) / 2), (0.08, y1 - y0, z1 - z0), mat, "panel")

        start = boxstart
        for z in windows:
            if z == windows[0]:
                start = door1
            left, right = z - 0.32, z + 0.32
            panel(start, left, low, roof)
            yc = 2.28
            panel(left, right, low, yc - 0.32)
            panel(left, right, yc + 0.32, roof)
            ctr = V([xx, yc, z])
            for i in range(8):

                def outer(k, r, ctr=ctr):
                    a = (k + 0.5) * pi / 4
                    v = cos(a) * Y + sin(a) * Z
                    return ctr + r * v / max(abs(cos(a)), abs(sin(a)))

                def inner(k, r, ctr=ctr):
                    a = (k + 0.5) * pi / 4
                    return ctr + r * (cos(a) * Y + sin(a) * Z)

                p, q = inner(i, 0.237), inner(i + 1, 0.237)
                m.face([outer(i, 0.32), outer(i + 1, 0.32), q, p], "paint", s * X, "flat")
                if i % 2 == 0:
                    a, b = outer(i, 0.32), outer(i + 1, 0.32)
                    corner = ctr + 0.32 * np.sign(a + b - 2 * ctr)
                    m.face([a, b, corner], "paint", s * X, "flat")

                m.beam(p, q, 0.044, "seal")
                m.beam(inner(i, 0.255), inner(i + 1, 0.255), 0.024, "edge")
            start = right
        panel(start, boxend, low, roof)
        depth = door1 - door0
        mid = (door1 + door0) / 2
        panel(door0, door1, roof - 0.15, roof, "shade")
        for z in [door0, door1]:
            m.box((xx, floor + (roof - floor) / 2, z), (0.14, roof - floor, 0.081), "shade")
            m.box((xx + s * 0.078, (roof + floor) / 2, z), (0.02, roof - floor - 0.17, 0.025), "edge")
        m.box((xx, roof - 0.06, mid + 0.46), (0.21, 0.081, depth + 1.02), "deep")
        m.box((xx, floor, mid), (0.32, 0.089, depth), "metal")
        for z in [door0 + 0.12, door1 - 0.12]:
            m.beam((xx, floor, z), (xx + s * 0.31, floor - 0.42, z), 0.058, "metal")
        m.box((xx + s * 0.31, floor - 0.42, mid), (0.18, 0.052, depth - 0.16), "alloy")
        m.beam(
            (xx - s * 0.16, roof - 0.26, door0 + 0.03),
            (xx - s * 0.16, floor + 0.25, door0 + 0.03),
            0.05,
            "amber",
        )
        # Close the lower chine behind the interior floor, leave the door cutout open.
        m.beam((s * wall * 0.91, low, boxstart), (s * wall * 0.91, low, boxend), 0.24, "shade", 0.12)
        m.part("Rear door fittings")
        for a, b in zip(rings[cabin_index + 1 : -1], rings[cabin_index + 2 :]):
            k = 0 if s == 1 else 11
            m.beam(a[k], b[k], 0.062, "deep")
            k = 4 if s == 1 else 7
            m.beam(a[k], b[k], 0.072, "shade")
        for z in [boxend - 0.39, boxend - 0.11]:
            m.box((xx + s * 0.03, 1.68, z), (0.1, 0.12, 0.14), "metal")
        star(
            m,
            (xx + s * 0.017, 1.727, 1.5),
            s * X,
            Z,
            Y,
            0.31,
        )
        number(
            m,
            (xx + s * 0.016, 1.729, -0.44),
            s,
            "28",
        )
    for a, b in zip(rings[cabin_index + 1 : -1], rings[cabin_index + 2 :]):
        m.beam((a[0] + a[-1]) / 2, (b[0] + b[-1]) / 2, 0.053, "deep")
    return floor, roof, boxstart, boxend, wall


def fittings(m):
    m.part("Position lights")
    for s in SIDES:
        x = 1.455 * s
        z = -2.76
        y = 2.84
        m.box((x, y, z), (0.132, 0.103, 0.253), "deep")
        m.box((x + s * 0.078, y + 0.013, z - 0.022), (0.08, 0.09, 0.142), "red" if s == 1 else "green")
        for k in range(4):
            m.box((1.413 * s, 2.952, -0.33 + 0.827 * k), (0.12, 0.057, 0.44), "shade")
        m.beam((s * 1.241, 1.563, -4.04), (s * 1.37, 1.55, -3.28), 0.058, "metal")
        m.beam((s * 1.243, 1.432, -4.04), (s * 1.356, 1.42, -3.28), 0.045, "edge")
        m.box((s * 1.208, 3.032, -2.96), (0.179, 0.24, 0.247), "metal")
        m.beam((s * 1.251, 3.1, -2.967), (s * 1.662, 3.148, -2.605), 0.091, "shade")
        m.box((s * 1.63, 3.135, -2.584), (0.173, 0.181, 0.3), "light", "panel")
        m.pipe((s * 1.63, 3.076, -2.583), (s * 1.63, 2.961, -2.583), 0.059, "dark")
    m.box((0, 3.67, 3.18), (0.123, 0.15, 0.124), "red")
    m.box((0, 2.294, 6.335), (0.48, 0.285, 0.822), "shade", "panel")
    m.box((0, 2.17, 6.335), (0.401, 0.099, 0.682), "metal")


def transmission(m, big):
    m.part("Transmission")
    if big:
        for s in SIDES:
            m.part("TV2 cowling " + str(s))
            for z0, z1, r, r1, mat in [
                (-3.53, -3.25, 0.377, 0.431, "light"),
                (-3.25, -1.85, 0.431, 0.485, "paint"),
                (-1.85, 0.33, 0.56, 0.55, "paint"),
                (0.33, 1.29, 0.55, 0.36, "shade"),
            ]:
                m.pipe((s * 0.471, 3.552, z0), (s * 0.471, 3.552, z1), r, mat, r1, "panel")
            for z, d, r, mat in [
                (-3.547, 0.036, 0.355, "metal"),
                (-3.559, 0.025, 0.311, "void"),
                (-3.606, 0.05, 0.12, "shade"),
            ]:
                m.pipe((s * 0.471, 3.552, z), (s * 0.471, 3.552, z + d), r, mat)
            # Side exhaust, stepped rim and a recessed nozzle.
            a = V([s * 0.81, 3.83, -0.55])
            b = V([s * 1.343, 3.824, -0.145])
            for t, u, r, mat in [
                (0, 0.88, 0.357, "metal"),
                (0.88, 1, 0.37, "alloy"),
                (1, 1.02, 0.318, "dark"),
                (1.02, 1.04, 0.254, "void"),
            ]:
                m.pipe(a + (b - a) * t, a + (b - a) * u, r, mat)
            m.box((s * 0.956, 3.62, -1.78), (0.047, 0.44, 0.91), "deep", "louvre")
            m.box((s * 1.02, 3.23, -0.78), (0.33, 0.22, 3.34), "shade", "panel")
            # External fuel tanks and straps, aft of the weapon apertures.
            for z0, z1, r, r1 in [
                (-1.09, -0.86, 0.13, 0.32),
                (-0.86, 2.34, 0.32, 0.32),
                (2.34, 2.62, 0.32, 0.16),
            ]:
                m.pipe((s * 1.53, 1.18, z0), (s * 1.53, 1.18, z1), r, "paint", r1, "edge")
            for z in [-0.5, 0.78, 2.03]:
                m.pipe((s * 1.53, 1.18, z), (s * 1.53, 1.18, z + 0.088), 0.334, "deep")
        m.part("Gearbox and oil cooler")
        m.pipe((0, 3.57, -1.62), (0, 3.58, 1.09), 0.68, "paint", 0.71, "panel")
        m.pipe((0, 3.58, 1.09), (0, 3.21, 2.61), 0.71, "paint", 0.34, "panel")
        m.box((0, 4.24, 0.25), (1.32, 0.17, 1.92), "shade", "panel")
        m.box((0, 4.34, 0.68), (0.95, 0.12, 0.68), "deep", "louvre")
    m.part("Rotor mast")
    h = 4.863 if big else 4.431
    for y0, y1, r, mat in [
        (h - 0.85, h - 0.44, 0.41, "shade"),
        (h - 0.44, h - 0.34, 0.34, "alloy"),
        (h - 0.34, h - 0.05, 0.151, "metal"),
        (h - 0.28, h - 0.22, 0.36, "dark"),
    ]:
        m.pipe((0, y0, 0), (0, y1, 0), r, mat)
    m.part("Rotor head", m.bone("move_propeller", pivot=(0, h, 0)))
    m.pipe((0, h - 0.092, 0), (0, h + 0.095, 0), 0.285, "metal")
    m.pipe((0, h + 0.095, 0), (0, h + 0.185, 0), 0.156, "alloy", 0.095)
    n = 5 if big else 4
    R = 10.65 if big else 10.5
    for i in range(n):
        m.part(f"Blade {i + 1}", "move_propeller")
        a = i * 2 * pi / n + 0.29
        u = cos(a) * X + sin(a) * Z
        f = V([0, h, 0])
        v = np.cross(u, Y)
        m.pipe(f + u * 0.19, f + u * 0.94, 0.111, "metal", 0.087)
        m.pipe(f + u * 0.45, f + u * 0.59, 0.151, "alloy")
        m.beam(f + u * 0.24 - Y * 0.25, f + u * 0.69 - v * 0.1, 0.048, "metal")
        for r0, r1, w, mat in [
            (0.82, 1.19, 0.27, "dark"),
            (1.19, R - 0.42, 0.47, "blade"),
            (R - 0.42, R - 0.34, 0.47, "dark"),
            (R - 0.34, R, 0.47, "amber"),
        ]:
            m.beam(f + r0 * u, f + r1 * u, w, mat, 0.05)
        m.beam(f + 1.2 * u + v * 0.232, f + (R - 0.42) * u + v * 0.232, 0.024, "alloy", 0.056, "flat")


def tail(m, big):
    if not big:
        tail_rotor(m, False, V([0, 3.496, 12.773]))
        return
    m.part("Tail cone")
    length = 12.87
    y = 3.117

    def axis(z):
        return V([0, y - (z - 2) * 0.052, z])

    for z0, z1, r, r2 in [
        (1.04, 3.61, 0.745, 0.59),
        (3.61, 6.7, 0.59, 0.433),
        (6.7, 9.32, 0.433, 0.313),
        (9.32, 11.69, 0.313, 0.223),
    ]:
        m.pipe(axis(z0), axis(z1), r, "paint", r2, "panel")
        m.pipe(axis(z1), axis(z1 + 0.061), r2 + 0.009, "shade")
    m.beam(axis(1.46) + 0.69 * Y, axis(11.58) + 0.21 * Y, 0.127, "light", 0.072)
    for z in [5.5, 7.37, 8.55]:
        radius = np.interp(z, [3.61, 6.7, 9.32], [0.59, 0.433, 0.313])
        m.beam(axis(z) + Y * (radius - 0.03), axis(z) + Y * (radius + 0.2) - Z * 0.05, 0.045, "metal")
    t = V([0, 4.032, length - 0.14])
    root = axis(11.566)
    m.part("Fin and skid")
    fin = V(
        [
            (root[1] - 0.22, 11.34),
            (root[1] - 0.13, 11.99),
            (t[1] + 0.14, length),
            (t[1] + 0.19, length - 0.38),
            (root[1] + 0.23, 11.24),
        ]
    )
    for s in SIDES:
        points = V([(s * 0.12, y, z) for y, z in fin])
        m.cap(points, "paint", s * X)
        for i in range(len(points)):
            a, b = points[i - 1], points[i]
            if s == 1:
                m.face([a, b, b - 0.24 * X, a - 0.24 * X], "shade", a + b - 2 * points.mean(0), "edge")
        pos, span = (9.65, 1.897)
        tip = axis(pos + 0.107) + s * (span - 0.08) * X - Y * 0.116
        m.beam(axis(pos) + s * 0.14 * X - Y * 0.115, tip, 0.81, "paint", 0.104, "panel")
        m.beam(tip, tip + s * 0.08 * X, 0.81, "red", 0.108)
        m.beam(axis(9.5) + s * 0.19 * X - Y * 0.18, axis(10.47) - Y * 1.38, 0.042, "metal")
    m.beam(axis(10.47) - Y * 1.38, root - Y * 0.11, 0.053, "shade")
    m.beam(axis(10.19) - Y * 1.4, axis(10.66) - Y * 1.39, 0.062, "metal")
    m.pipe(t - X * 0.26, t + X * 0.26, 0.184, "shade")
    m.box(t + Y * 0.209, (0.18, 0.095, 0.155), "red")
    tail_rotor(m, big, t)


def tail_rotor(m, big, t):
    s = -1
    p = t + s * (0.747 if big else 0.69) * X
    m.pipe(t, p, 0.087, "metal")
    m.part("Tail rotor", m.bone("move_tailPropeller", pivot=p))
    m.pipe(p - X * 0.093, p + X * 0.093, 0.147, "metal")
    for i in range(3):
        a = i * 2 * pi / 3 + 0.24
        u = Y * cos(a) + Z * sin(a)
        w = np.cross(X, u)
        R = 1.937 if big else 1.81
        for r0, r1, mat in [
            (0.09, 0.3, "metal"),
            (0.3, R - 0.36, "blade"),
            (R - 0.36, R - 0.24, "ivory"),
            (R - 0.24, R, "red"),
        ]:
            m.box(p + u * (r0 + r1) / 2, (0.046, 0.192, r1 - r0), mat, axes=(X, w, u))


def gear(m, big):
    m.wheels = []
    for s in SIDES:
        m.part("Undercarriage " + str(s))
        for i, (x, z, r, width) in enumerate(
            [(0.151, -3.42, 0.301, 0.162), (2.165, 1, 0.427, 0.36)]
            if big
            else [(0.745, -2.998, 0.206, 0.15), (1.91, 0.79, 0.348, 0.31)]
        ):
            c = V([s * x, r, z])
            m.wheels.append(
                {
                    "Side": "Left" if s == 1 else "Right",
                    "Index": i,
                    "Position": [s * x, r, -z],
                    "Radius": r,
                    "Width": width,
                }
            )
            if not big and i == 0:
                axle = c + s * 0.106 * X
                ankle = V([s * 0.765, 0.478, -3.067])
                m.beam(axle, ankle, 0.067, "metal")
                m.pipe(ankle, (s * 0.765, 0.697, -3.073), 0.031, "alloy")
                m.pipe((s * 0.765, 0.65, -3.073), (s * 0.765, 1.48, -3.077), 0.046, "shade")
                m.beam((s * 0.765, 0.947, -3.074), (s * 0.549, 1.147, -2.467), 0.026, "metal")
            elif not big:
                axle = V([s * 1.747, 0.348, 0.788])
                top = V([s * 0.917, 2.581, 0.574])
                joint = V([s * 1.54, 0.858, 0.756])
                m.pipe(axle, joint, 0.061, "alloy")
                m.pipe(joint, top, 0.076, "shade", 0.059)
                m.beam(axle, (s * 0.532, 0.895, 1.761), 0.071, "shade")
                m.beam(axle, (s * 0.497, 0.925, 0.702), 0.059, "metal")
                m.pipe(axle - X * 0.08, axle + X * 0.08, 0.077, "metal")
            elif i == 0:
                top = V([s * (0.06 if big else 0.55), 1.32, z - 0.17])
                axle = c - s * 0.128 * X
                m.beam(axle, top, 0.104, "metal")
                m.beam(axle, axle + Y * 0.36 - Z * 0.062, 0.076, "alloy")
                m.beam(axle, top + Z * 0.84, 0.056, "shade")
            else:
                top = V([s * (1.293 if big else 1.061), 2.628, z - 0.08])
                axle = c - s * 0.2 * X
                m.pipe(axle, top, 0.076, "metal")
                m.pipe(axle * 0.79 + top * 0.21, top, 0.108, "shade")
                m.pipe(axle * 0.92 + top * 0.08, axle * 0.79 + top * 0.21, 0.082, "alloy")
                for off in [-1, 1]:
                    m.beam(axle, (s * 1.04, 1.02, z + off * 1.08), 0.09, "shade")
                m.box(top, (0.27, 0.24, 0.25), "metal")
            m.pipe(axle, c + X * s * 0.05, 0.089, "metal")
            for t, u, r0, r1, mat in [
                (-0.5, -0.31, 0.81, 1, "tire"),
                (-0.31, 0.31, 1, 1, "rubber"),
                (0.31, 0.5, 1, 0.81, "tire"),
                (0.5, 0.53, 0.55, 0.55, "metal"),
                (0.53, 0.59, 0.459, 0.459, "paint"),
                (0.59, 0.66, 0.22, 0.22, "alloy"),
            ]:
                m.pipe(
                    c + X * s * t * width,
                    c + X * s * u * width,
                    r * r0,
                    mat,
                    r * r1,
                    "tread" if mat == "rubber" else "flat",
                )
            for a in range(6):
                p = c + X * s * 0.61 * width + r * 0.33 * (cos(a * pi / 3) * Y + sin(a * pi / 3) * Z)
                m.box(p, (0.017, 0.034, 0.034), "deep", "flat")


def seat(m, position, eye, angle=0, station=None):
    i = len(m.seats)
    p = V(position)
    side = 1 if p[0] > 0 else -1
    prefix = "dummy_dr_seat" + str(i)
    m.bone(prefix, pivot=p, yaw=angle)
    cam = {
        "ThirdPersonPosition": m.bone(prefix + "_third", pivot=(0, 6.19, 18.5)),
        "HasFirstPersonFreeCamera": i != 0 and not station,
        "HasThirdPersonFreeCamera": i != 0,
    }
    if not station:
        cam["Position"] = m.bone(prefix + "_eye", pivot=p + Y * eye - Z * 0.03)
    out = m.bone(prefix + "_exit", pivot=(side * 2.67, 0.48, -1.88 if m.name == "mi8" else 1.51))
    info = {
        "HasNightVision": False,
        "Position": prefix,
        "IsEnclosed": not station,
        "BanHand": True,
        "CanRotateHead": i != 0,
        "RotateWithVehicle": i != 0,
        "CameraPos": cam,
        "DismountInfo": {"Position": out, "CanEject": False},
    }
    if station:
        cam.update(
            Position="dummy_dr_" + station + "_eye",
            ZoomPosition="dummy_dr_" + station + "_sight",
            Direction="Barrel:" + station,
            ZoomDirection="Barrel:" + station,
        )
        info.update(
            Turrets=[station],
            Weapons=["PKM_" + station],
            MinYaw=-56,
            MaxYaw=56,
            MinPitch=-42,
            MaxPitch=23,
            Sensitivity=[0.7, 0.85, 1],
            CanRotateBody=True,
        )
    elif i == 0:
        info["Sensitivity"] = [0, 0, 0]
    else:
        info.update(MinYaw=-95, MaxYaw=95, MinPitch=-55, MaxPitch=55)
    m.seats.append(info)


def cockpit(m, big):
    m.seats = []
    y, z = (1.388, -3.821) if big else (2.67, -0.913)
    m.part("Cockpit floor and console")
    m.box(
        (0, y - 0.034, z - 0.005 if big else z - 0.12),
        (1.70 if big else 1.856, 0.072, 1.47 if big else 1.64),
        "floor",
        "panel",
    )
    m.box((0, y + 0.27, z - 0.32), (0.347, 0.54, 1.13), "metal", "panel")
    m.box((0, y + 0.55, z - 0.32), (0.325, 0.04, 1.05), "teal", "keys")
    m.box(
        (0, y + 0.72, z - 0.872), (1.801 if big else 1.758, 0.49, 0.294), "teal" if big else "metal", "panel"
    )
    for side in SIDES:
        m.box(
            (side * (0.728 if big else 0.79), y + 0.257, z - (0.72 if big else 0.878)),
            (0.104, 0.512, 0.167),
            "metal",
        )
    m.box((0, y + 0.986, z - 0.854), (1.852 if big else 1.756, 0.061, 0.39), "dark")
    if not big:
        # Keep the high instrument coaming inside the steep glazing.
        m.layer = m.parts[("body", "Cockpit floor and console")]
        for pts, _, _ in m.layer:
            pts[:, 1] = y + (pts[:, 1] - y) * 0.724
            pts[:, 2] = z + (pts[:, 2] - z) * 0.818
    for s in SIDES:
        m.part("Pilot station " + str(s))
        p = V([s * (0.539 if big else 0.484), y, z])
        seat(m, p, 1.217 if big else 1.018)
        for h, w, d, mat in [(0.18, 0.43, 0.37, "metal"), (0.332, 0.595, 0.117, "pad")]:
            m.box(p + Y * h, (w, d, 0.55), mat, "panel")
        m.box(p + Z * 0.242 + Y * 0.655, (0.56, 0.681, 0.117), "canvas", "panel")
        m.box(p + Z * 0.239 + Y * 0.996, (0.38, 0.18, 0.15), "pad")
        for k in SIDES:
            m.beam(
                p + Z * 0.161 + X * k * 0.152 + Y * 0.96,
                p + Z * 0.172 + X * k * 0.202 + Y * 0.39,
                0.056,
                "belt",
                0.031,
            )
            m.box(p - Z * 0.539 + X * k * 0.132 + Y * 0.136, (0.197, 0.078, 0.158), "metal", "tread")
        m.beam(p - Z * 0.37 + Y * 0.078, p - Z * 0.29 + Y * 0.59, 0.047, "metal")
        m.beam(p - Z * 0.29 + Y * 0.59, p - Z * 0.252 + Y * 0.745, 0.068, "dark")
        m.box(p - Z * 0.252 + Y * 0.75, (0.08, 0.042, 0.061), "red")
        m.beam(p + X * s * 0.314 + Y * 0.239, p + X * s * 0.314 - Z * 0.395 + Y * 0.506, 0.058, "metal")
        m.face(
            [
                p + X * a + Y * b * (1 if big else 0.724) - Z * (0.718 if big else 0.587)
                for a, b in [(-0.342, 0.527), (0.342, 0.527), (0.342, 0.914), (-0.342, 0.914)]
            ],
            "void",
            Z,
            "dial",
            56,
        )
        m.box(
            p - Z * (0.704 if big else 0.57) + Y * (0.703 if big else 0.514) - X * s * 0.405,
            (0.12, 0.36, 0.038),
            "teal",
            "keys",
        )
    m.part("Overhead switch panel")
    m.box((0, y + (1.695 if big else 1.177), z - 0.25), (0.392, 0.132, 0.856), "metal", "keys")


def cabin(m, big, section):
    floor, roof, start, end, w = section
    start = -3.02 if big else start
    m.part("Cargo deck")
    m.box(
        (0, floor - 0.055, (start + end) / 2),
        (w * (1.89 if big else 1.365), 0.122, end - start + 0.18),
        "floor",
        "panel",
    )
    m.part("Ceiling")
    m.box(
        (0, roof - 0.017, (start + end) / 2),
        (w * (1.86 if big else 1.525), 0.073, end - start),
        "liner",
        "panel",
    )
    for s in SIDES:
        m.part("Deck tracks")
        for k in [0.3, 0.64]:
            m.box((k * s, floor + 0.018, (start + end) / 2), (0.052, 0.024, end - start), "metal")
        for z in np.arange(start + 0.23, end, 0.47):
            m.box((s * 0.294, floor + 0.032, z), (0.067, 0.012, 0.094), "dark", "flat")
        m.part("Cabin lighting")
        m.box((s * 0.41, roof - 0.075, (start + end) / 2), (0.153, 0.06, end - start), "shade")
        for z in np.arange(start + 0.4, end, 1.22):
            m.box((s * 0.41, roof - 0.114, z), (0.09, 0.034, 0.28), "ivory")
            m.beam(
                (s * (w - (0.122 if big else 0.37)), roof - 0.103, z),
                (s * (w - (0.122 if big else 0.37)), roof - 0.27, z),
                0.047,
                "shade",
            )
        m.beam(
            (s * (w - (0.119 if big else 0.367)), roof - 0.25, start),
            (s * (w - (0.119 if big else 0.367)), roof - 0.25, end),
            0.041,
            "alloy",
        )
        if big:
            m.part("Forward bulkhead")
            m.box((s * 0.881, 2.046, -2.942), (0.953, 2.01, 0.123), "liner", "panel")
            m.box((s * 0.858, 2.252, -2.86), (0.5, 0.53, 0.089), "metal", "keys")
            m.pipe((s * 0.547, 1.31, -2.792), (s * 0.547, 1.9, -2.792), 0.098, "red")
            m.box((s * 0.547, 1.924, -2.792), (0.12, 0.073, 0.074), "metal")
    if big:
        for s in SIDES:
            m.part("Gunner seats")
            p = V([s * 0.728, floor, -1.884])
            seat(m, p, 1.23, -90 * s, "left" if s > 0 else "right")
            m.pipe(p, p + Y * 0.382, 0.088, "metal")
            m.box(p + Y * 0.408, (0.417, 0.091, 0.476), "pad", "panel")
    for i, z in enumerate([-0.67, 0.15, 0.97, 1.79, 2.57] if big else [-1.067, -0.338, 0.402, 1.14, 1.878]):
        for s in SIDES:
            if not big and s == 1 and i >= 3:
                continue
            m.part(f"Folding seat {i} {s}")
            p = V([s * (w - 0.448), floor, z])
            seat(m, p, 1.26 if big else 1.183, 90 * s)
            m.box(p + Y * 0.394, (0.527, 0.085, 0.63), "canvas", "panel")
            m.box(p + Y * 0.719 + s * X * 0.265, (0.084, 0.56, 0.627), "pad", "panel")
            for k in SIDES:
                m.beam(p + Z * k * 0.247 - s * X * 0.2 + Y * 0.35, p + Z * k * 0.247, 0.046, "alloy")
                m.beam(
                    p + Z * k * 0.247 + s * X * 0.31 + Y * 0.33,
                    p + Z * k * 0.247 + s * X * 0.31 + Y * 1.04,
                    0.042,
                    "metal",
                )
                m.box(p + Z * k * 0.185 + Y * 0.447, (0.303, 0.017, 0.054), "belt")
                m.box(p + Z * k * 0.129 + Y * 0.465, (0.073, 0.031, 0.092), "alloy", "flat")
    m.part("Rear pressure frame")
    m.box((0, 1.95, end + 0.37), (w * (1.57 if big else 1.36), 1.62, 0.12), "liner", "panel")
    for s in SIDES:
        m.box((s * 0.105, 1.985, end + 0.288), (0.051, 1.51, 0.07), "shade")
        m.box((s * 0.45, 2.26, end + 0.277), (0.48, 0.348, 0.072), "deep", "louvre")


def mounts(m):
    for s, station in [(1, "left"), (-1, "right")]:
        p = V([s * 1.501, 2.074, -1.884])
        m.part("Pintle " + station)
        m.pipe(p - Y * 1.02, p - Y * 0.124, 0.058, "metal")
        m.pipe(p - Y * 0.32, p - Y * 0.125, 0.081, "shade")
        m.beam(p - Y * 0.38, p - Y * 0.94 + Z * 0.611, 0.064, "metal")
        m.beam(p - Y * 0.38, p - Y * 0.94 - Z * 0.611, 0.064, "metal")
        a = m.bone("turret_" + station + "_yaw", pivot=p)
        b = m.bone("turret_" + station + "_pitch", a, p)
        m.part("Trunnion " + station, a)
        m.box(p - Y * 0.135, (0.261, 0.067, 0.163), "shade")
        for k in SIDES:
            m.box(p + X * k * 0.105 - Y * 0.059, (0.036, 0.146, 0.123), "metal")
        m.part("PKM receiver " + station, b)
        m.box(p + Z * 0.096, (0.123, 0.119, 0.365), "steel", "panel")
        m.box(p + Z * 0.092 + Y * 0.071, (0.137, 0.043, 0.361), "metal")
        m.box(p + Z * 0.026 + Y * 0.102, (0.074, 0.025, 0.173), "dark")
        m.box(p + Z * 0.126 - Y * 0.172, (0.165, 0.214, 0.213), "shade", "panel")
        m.box(p + Z * 0.126 - Y * 0.079, (0.184, 0.043, 0.234), "paint")
        for k in range(6):
            m.box(
                p + X * (0.072 + k * 0.016) + Z * 0.084 - Y * 0.003 * k,
                (0.013, 0.019, 0.087),
                "brass",
                "flat",
            )
        m.beam(p + Z * 0.239 - Y * 0.049, p + Z * 0.292 - Y * 0.202, 0.064, "wood", 0.076)
        m.part("Skeleton stock " + station, b)
        for start, end, w in [
            ((0.245, 0), (0.557, -0.008), 0.06),
            ((0.265, -0.035), (0.412, -0.118), 0.048),
            ((0.412, -0.118), (0.554, -0.135), 0.045),
            ((0.544, 0.009), (0.548, -0.162), 0.061),
        ]:
            m.beam(p + Z * start[0] + Y * start[1], p + Z * end[0] + Y * end[1], w, "wood")
        m.box(p + Z * 0.584 - Y * 0.07, (0.072, 0.193, 0.025), "tire")
        m.part("PKM barrel and foresight " + station, b)
        m.pipe(p - Z * 0.069, p - Z * 0.748, 0.026, "steel", 0.021, "edge")
        m.pipe(p - Z * 0.706, p - Z * 0.796, 0.035, "metal")
        m.pipe(p - Z * 0.797, p - Z * 0.799, 0.021, "void")
        m.pipe(p - Z * 0.058 - Y * 0.039, p - Z * 0.438 - Y * 0.039, 0.019, "metal")
        m.box(p - Z * 0.625 + Y * 0.045, (0.033, 0.115, 0.035), "steel")
        m.box(p - Z * 0.625 + Y * 0.103, (0.035, 0.018, 0.026), "alloy")
        m.beam(p - Z * 0.171, p - Z * 0.211 + Y * 0.128, 0.023, "metal")
        m.beam(p - Z * 0.211 + Y * 0.128, p - Z * 0.085 + Y * 0.128, 0.033, "wood")
        for k in SIDES:
            m.beam(p + X * k * 0.031 - Z * 0.61, p + X * k * 0.052 - Z * 0.26 - Y * 0.076, 0.023, "steel")
        for suffix, offset in [
            ("muzzle", -Z * 0.805),
            ("eye", Z * 0.411 + Y * 0.203),
            ("sight", Z * 0.297 + Y * 0.154),
        ]:
            m.bone("dummy_dr_" + station + "_" + suffix, b, p + offset)


def aircraft(big):
    m = Mesh("mi8" if big else "mi4")
    section = hip_shell(m) if big else (1.071, 2.626, -1.475, 2.241, 1.206)
    cockpit(m, big)
    cabin(m, big, section)
    if big:
        mounts(m)
        fittings(m)
    transmission(m, big)
    tail(m, big)
    gear(m, big)
    # Calibrated beam measured at the reference cabin, narrowing the skin,
    # the interior and all functional points together. Gear remains at true track.
    for (bone, title), layer in m.parts.items():
        if title.startswith(("Undercarriage", "Tail", "Fin", "Rotor", "Blade", "TV2", "Gearbox")):
            continue
        if big and title in (
            "Forebody",
            "Keel and crown",
            "Flight glazing",
            "Chin glazing",
            "Sliding window rails",
            "Windshield wipers",
            "Chin fittings",
            "Glazing frames",
            "Lower nose seam",
        ):
            continue
        for points, _, _ in layer:
            points[:, 0] *= 0.932 if big else 0.838
    for bone in m.bones.values():
        if bone["name"].startswith(("turret_", "dummy_dr_")) and not bone["name"].endswith("_exit"):
            bone["pivot"][0] = round(bone["pivot"][0] * (0.932 if big else 0.838), 5)
    if not big:
        shell(m)
    m.export()
    return m


if __name__ == "__main__":
    for big in (False, True):
        aircraft(big)
