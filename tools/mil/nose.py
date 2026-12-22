"""Mi-8TV forward shell. Section offsets are in metres from the mast, positive aft."""

import itertools

from mesh import V, X, Y, Z, unit


def flight_deck(m):
    # From keel to crown, each half-ring runs from centreline around to the door.
    # The aft boundary meets the existing 12-sided cargo cabin at z = -2.68.
    half = 1.46 * 0.932
    ribs = V(
        [
            [
                (0, 1.232, -4.14),
                (0.26, 1.22, -4.08),
                (0.508, 1.179, -3.91),
                (0.69, 1.095, -3.58),
                (0.75, 0.947, -3.18),
                (0.57 * half, 0.80, -2.68),
            ],
            [
                (0, 1.348, -4.912),
                (0.323, 1.35, -4.86),
                (0.68, 1.318, -4.632),
                (0.953, 1.292, -4.139),
                (1.12, 1.186, -3.589),
                (0.91 * half, 1.02, -2.68),
            ],
            [
                (0, 1.531, -5.299),
                (0.319, 1.548, -5.265),
                (0.74, 1.62, -5.131),
                (1.106, 1.574, -4.646),
                (1.218, 1.478, -3.736),
                (half, 1.3022, -2.68),
            ],
            [
                (0, 1.81, -5.544),
                (0.313, 1.826, -5.506),
                (0.77, 1.763, -5.244),
                (1.142, 1.744, -4.706),
                (1.246, 1.697, -3.722),
                (half, 1.575, -2.68),
            ],
            [
                (0, 2.025, -5.602),
                (0.315, 2.021, -5.558),
                (0.792, 2.008, -5.281),
                (1.14, 1.972, -4.695),
                (1.259, 1.956, -3.715),
                (half, 1.85, -2.68),
            ],
            [
                (0, 2.308, -5.501),
                (0.306, 2.298, -5.465),
                (0.804, 2.216, -5.214),
                (1.139, 2.018, -4.654),
                (1.251, 2.006, -3.715),
                (half, 1.926, -2.68),
            ],
            [
                (0, 2.983, -4.92),
                (0.27, 2.972, -4.875),
                (0.682, 2.891, -4.723),
                (0.984, 2.823, -4.343),
                (1.106, 2.791, -3.697),
                (half, 2.831, -2.68),
            ],
            [
                (0, 3.121, -4.716),
                (0.265, 3.112, -4.66),
                (0.57, 3.085, -4.535),
                (0.845, 3.043, -4.176),
                (0.961, 3.042, -3.671),
                (half, 3.06, -2.68),
            ],
            [
                (0, 3.218, -4.307),
                (0.192, 3.217, -4.276),
                (0.399, 3.207, -4.172),
                (0.578, 3.2, -3.972),
                (0.712, 3.222, -3.613),
                (0.61 * half, 3.39, -2.68),
            ],
        ]
    )
    m.bone("move_windscreen")
    frames = {}

    def remember(a, b, thickness):
        key = tuple(sorted((tuple(a), tuple(b))))
        frames[key] = max(frames.get(key, 0), thickness)

    for s in [1, -1]:
        R = ribs * [s, 1, 1]
        m.part("Keel and crown")
        for row, normal in [(R[0], -Y), (R[-1], Y)]:
            end = V([0, row[-1, 1], row[-1, 2]])
            for j in range(5):
                m.face([end, row[j], row[j + 1]], "light" if normal[1] > 0 else "shade", normal, "flat")
        for k, (lo, hi) in enumerate(itertools.pairwise(R)):
            for j in range(5):
                a, b, c, d = lo[j], lo[j + 1], hi[j + 1], hi[j]
                n = (a + b + c + d) * 0.25 - [0, 2.043, -3.212]
                # Five upper windshields, two sliding side windows and three curved lower lights.
                upper = k == 5 and j < 4
                lower = k in (2, 3, 4) and j <= 1 and (k != 2 or j != 0)
                if upper or lower:
                    m.part("Flight glazing" if upper else "Chin glazing", "move_windscreen")
                    # Round the leading edge in profile while keeping the main windscreens planar.
                    if lower:
                        da, db = {2: (0.026, 0.019), 3: (0.012, 0.009), 4: (0.021, 0.016)}[k]
                        l = (a + d) * 0.5 - Z * (da if j == 0 else db)
                        r = (b + c) * 0.5 - Z * (db if j == 0 else 0)
                        m.face([a, b, r, l], "blue", n, "flat")
                        m.face([l, r, c, d], "blue", n, "flat")
                        if j > 0:
                            remember(a, l, 0.057)
                            remember(l, d, 0.057)
                        remember(b, r, 0.057)
                        remember(r, c, 0.057)
                    else:
                        m.face([a, b, c, d], "glass", n, "glaze")
                        if j > 0:
                            remember(a, d, 0.057 if j == 1 else 0.064)
                        remember(b, c, 0.069 if j in (2, 3) else 0.057)
                    if k in (2, 5) or (k == 3 and j == 0):
                        remember(a, b, 0.066)
                    if k in (4, 5):
                        remember(c, d, 0.071)
                else:
                    m.part("Forebody")
                    mat = "shade" if k == 0 else "light" if k > 5 else "paint"
                    m.face([a, b, c, d], mat, n, "flat" if k in (3, 4) else "edge")
        m.part("Sliding window rails")
        m.beam(R[5, 3] + s * 0.018 * X, R[5, 4] + s * 0.018 * X, 0.074, "shade")
        m.beam(R[6, 3] + s * 0.019 * X, R[6, 4] + s * 0.019 * X, 0.076, "shade")
        m.beam(R[6, 4], R[6, 5], 0.054, "light")
        m.beam(R[5, 4] - 0.062 * Y, R[5, 5] - 0.062 * Y, 0.043, "shade")
        m.beam(R[5, 4] + 0.068 * Y, R[6, 4] - 0.038 * Y, 0.084, "paint")
        m.beam((s * 1.226, 1.937, -4.101), (s * 1.295, 2.049, -4.132), 0.035, "metal")
        m.box((s * 1.301, 2.069, -4.132), (0.038, 0.051, 0.129), "dark")
        m.part("Windshield wipers")

        def wind(u, v, R=R, s=s):
            p, q = (1 - v) * R[5, 1:3] + v * R[6, 1:3]
            return (1 - u) * p + u * q + V([s * 0.023, 0.014, -0.041])

        m.beam(wind(0.85, 0.01), wind(0.23, 0.596), 0.017, "metal")
        m.beam(wind(0.228, 0.456), wind(0.248, 0.809), 0.025, "dark")
        m.pipe(wind(0.855, 0.01), wind(0.855, 0.01) + Z * 0.079, 0.033, "dark")
        m.part("Chin fittings")
        m.pipe((s * 0.888, 2.049, -5.155), (s * 0.938, 2.056, -5.114), 0.076, "shade", 0.063)
        m.beam((s * 0.806, 1.566, -5.047), (s * 1.179, 1.253, -5.133), 0.036, "metal")
        m.beam((s * 1.097, 1.254, -5.134), (s * 1.225, 1.254, -5.135), 0.043, "shade")
        m.beam((s * 0.21, 1.268, -4.191), (s * 0.21, 1.243, -4.35), 0.168, "deep", 0.052)
        m.box((s * 0.21, 1.218, -4.301), (0.118, 0.018, 0.081), "ivory")
        m.pipe((s * 0.211, 3.222, -3.845), (s * 0.211, 3.233, -3.676), 0.042, "glass")
    m.part("Glazing frames")
    for (a, b), w in frames.items():
        a, b = V(a), V(b)
        m.beam(a, b, w, "paint")
        n = unit((a + b) * 0.5 - [0, 2, -3.4])
        m.beam(a + n * 0.027, b + n * 0.027, 0.018, "edge")
    m.part("Lower nose seam")
    m.beam((-0.321, 1.544, -5.271), (0.321, 1.544, -5.271), 0.044, "deep")
    m.box((0, 1.38, -4.966), (0.296, 0.096, 0.146), "shade", "panel")
