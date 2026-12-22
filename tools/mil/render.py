"""Read the saved, textured SBM assets back for inspection and icon rendering."""

import json
import sys

import numpy as np
from mesh import ART, ASSETS, ROOT, N, V, Y, unit
from PIL import Image

WORK = ROOT / "build/mil"
WORK.mkdir(parents=True, exist_ok=True)


class Model:
    def __init__(self, name, snapshot=None):
        self.name = name
        geo = json.loads(
            (
                WORK / f"{snapshot}.geo.json"
                if snapshot
                else ASSETS / f"models/bedrock/vehicle/{name}.geo.json"
            ).read_text()
        )
        bones = geo["minecraft:geometry"][0]["bones"]
        self.tex = np.array(
            Image.open(WORK / f"{snapshot}.png" if snapshot else ASSETS / f"textures/entity/{name}.png")
        )
        self.tris = []
        # Keep authoring part names for removable panels in the cutaway.
        bb = json.loads(
            (WORK / f"{snapshot}.bbmodel" if snapshot else ART / f"{name}.bbmodel").read_text(
                encoding="utf-8"
            )
        )
        titles = {g["uuid"]: g["name"] for g in bb["groups"]}
        parts = {e["uuid"]: e for e in bb["elements"]}
        labels = {}

        def visit(node):
            faces = []
            for entry in node["children"]:
                if type(entry) == dict:
                    visit(entry)
                else:
                    part = parts[entry]
                    faces.extend([part["name"]] * len(part["faces"]))
            labels[titles[node["uuid"]]] = faces

        visit(bb["outliner"][0])
        self.parts = []
        for b in bones:
            if "poly_mesh" not in b:
                continue
            mesh = b["poly_mesh"]
            xyz = V(mesh["positions"]) / 16
            uv = V(mesh["uvs"])
            uv[:, 1] = 1 - uv[:, 1]
            if b["name"].startswith("turret_"):
                c = V(b["pivot"]) / 16
                sign = 1 if "left" in b["name"] else -1
                xyz = c + (xyz - c) @ V([[0, 0, sign], [0, 1, 0], [-sign, 0, 0]])
            assert len(labels[b["name"]]) == len(mesh["polys"])
            for title, poly in zip(labels[b["name"]], mesh["polys"]):
                for k in range(1, len(poly) - 1):
                    f = [poly[j] for j in (0, k, k + 1)]
                    self.parts.append(title)
                    self.tris.append((xyz[[i[0] for i in f]], uv[[i[2] for i in f]], b["name"]))
        self.p = V([t[0] for t in self.tris])
        self.uv = V([t[1] for t in self.tris]) * N
        self.n = np.cross(self.p[:, 2] - self.p[:, 0], self.p[:, 1] - self.p[:, 0])
        norm = np.linalg.norm(self.n, axis=-1)
        assert min(norm) > 1e-8 and self.uv.min() >= 0 and self.uv.max() <= N
        self.n /= norm[:, None]
        self.main = np.array([t[2] == "move_propeller" for t in self.tris])
        if not snapshot:
            for seat in [0, 1]:
                camera = next(b for b in bones if b["name"] == f"dummy_dr_seat{seat}_eye")
                self.check_forward_view(V(camera["pivot"]) / 16)

    def check_forward_view(self, eye):
        """Intersect the forward sight line with the exported triangles at pilot eye height."""
        a, b, c = (self.p - eye).transpose(1, 0, 2)
        u = b - a
        v = c - a
        det = u[:, 0] * v[:, 1] - u[:, 1] * v[:, 0]
        valid = np.abs(det) > 1e-10
        det[~valid] = 1
        s = (a[:, 1] * v[:, 0] - a[:, 0] * v[:, 1]) / det
        t = (u[:, 1] * a[:, 0] - u[:, 0] * a[:, 1]) / det
        dz = a[:, 2] + s * u[:, 2] + t * v[:, 2]
        hits = np.flatnonzero(valid & (s >= 0) & (t >= 0) & (s + t <= 1) & (dz < 0))
        opaque = [self.parts[i] for i in hits if self.tris[i][2] != "move_windscreen"]
        assert not opaque, (self.name, eye, "obstructed by", opaque)
        assert any(self.parts[i] == "Flight glazing" for i in hits), eye
        print(self.name, "pilot", eye, "forward view clear")

    def draw(self, wh, center, look, scale, hide=False, cut=None, only=None):
        w, h = wh
        eye = unit(V(look))
        right = unit(np.cross(eye, Y))
        down = np.cross(eye, right)
        screen = (self.p - center) @ np.stack([right, down, eye]).T
        screen[:, :, :2] = screen[:, :, :2] * scale + [w / 2, h / 2]
        lo = np.maximum(np.floor(screen.min(axis=1)[:, :2]).astype(int), 0)
        hi = np.minimum(np.ceil(screen.max(axis=1)[:, :2]).astype(int), [w, h])
        glass = np.array([t[2] == "move_windscreen" for t in self.tris])
        # SBW polyMeshCutout is two-sided. Only the translucent outer glass is culled.
        sel = ((hi > lo).all(axis=1)) & (~glass | (self.n @ eye > 1e-6))
        if only:
            sel &= np.array([p.startswith(only) for p in self.parts])
        if hide:
            sel &= ~self.main
        if cut:
            sel &= cut(self.p.mean(axis=1))
        depth = np.full((h, w), -1e4)
        color = np.zeros((h, w, 4), dtype=np.uint8)
        light = np.clip(
            0.84 + 0.24 * (self.n @ unit(V([0.45, 1, -0.42]))) + 0.12 * np.maximum(self.n @ eye, 0),
            0.65,
            1.18,
        )
        for i in np.concatenate((np.flatnonzero(sel & ~glass), np.flatnonzero(sel & glass))):
            l, t = lo[i]
            r, b = hi[i]
            p, q, s = screen[i]
            dx, dy, dz = q - p
            ex, ey, ez = s - p
            det = dx * ey - ex * dy
            if abs(det) < 1e-7:
                continue
            yy, xx = np.ogrid[t:b, l:r]
            xx = xx + 0.5 - p[0]
            yy = yy + 0.5 - p[1]
            a = (xx * ey - yy * ex) / det
            f = (yy * dx - xx * dy) / det
            z = p[2] + a * dz + f * ez
            d = depth[t:b, l:r]
            inside = (a >= -1e-7) & (f >= -1e-7) & (a + f <= 1.0000001) & (z > d)
            if not inside.any():
                continue
            d[inside] = z[inside]
            u, v, g = self.uv[i]
            uv = (u + (v - u) * a[inside, None] + (g - u) * f[inside, None]).astype(int)
            pixels = color[t:b, l:r]
            rgb = np.clip(self.tex[uv[:, 1], uv[:, 0]] * light[i], 0, 255)
            if glass[i]:
                background = 0.44 * pixels[inside, 3:4].astype(float) / 255
                alpha = 0.56 + background
                pixels[inside, :3] = (0.56 * rgb + background * pixels[inside, :3]) / alpha
                pixels[inside, 3] = np.rint(alpha[:, 0] * 255)
            else:
                pixels[inside, :3] = rgb
                pixels[inside, 3] = 255
        return Image.fromarray(color)


def bg(img):
    out = Image.new("RGB", img.size, "#ebece5")
    out.paste(img, mask=img.getchannel("A"))
    return out


def fitted(img, wh, margin):
    crop = img.crop(img.getbbox())
    scale = min((x - margin * 2) / y for x, y in zip(wh, crop.size))
    crop = crop.resize(tuple(round(x * scale) for x in crop.size), Image.Resampling.LANCZOS)
    out = Image.new("RGBA", wh)
    out.paste(crop, tuple((x - y) // 2 for x, y in zip(wh, crop.size)))
    return out


def views(name):
    m = Model(name)
    side = m.draw((1830, 550), (0, 2.83, 2), (1, 0, 0), 70)
    bg(side).save(WORK / (name + "_side.png"))
    hero = m.draw((2304, 1312), (0, 2.75, 0.94), (1, 0.34, -1.21), 87)
    bg(hero).save(WORK / (name + "_hero.png"))
    bg(m.draw((1060, 720), (0, 2.4, -1.14), (1, 0.18, -0.77), 159, True)).save(WORK / (name + "_front.png"))
    bg(
        m.draw(
            (1460, 780),
            (0, 1.81, 0.15),
            (1, 0.754, -0.384),
            189,
            cut=(lambda points: points[:, 1] < 2.66) if name == "mi4" else None,
            only=(
                "Cargo deck",
                "Deck tracks",
                "Folding seat",
                "Rear pressure",
                "Gunner",
                "Starboard panels",
                "Pintle",
                "Trunnion",
                "PKM",
                "Skeleton stock",
                "Forward bulkhead",
            ),
        )
    ).save(WORK / (name + "_cabin.png"))
    fitted(hero, (128, 128), 10).save(
        ASSETS.parent / f"superbwarfare/textures/vehicle_icon/container/{name}.png"
    )
    icon = fitted(side, (512, 128), 2)
    icon.save(ASSETS / f"textures/vehicle_icon/{name}_icon.png")
    bg(
        m.draw(
            (1250, 805),
            (0, 1.85 if name == "mi8" else 3.21, -4.06 if name == "mi8" else -1.26),
            (0.44, 0.61, 1),
            409,
            only=("Pilot", "Cockpit floor"),
        )
    ).save(WORK / (name + "_deck.png"))
    if name == "mi8":
        bg(
            m.draw(
                (1400, 656),
                (1.495, 1.945, -1.884),
                (0.41, 0.34, -1),
                790,
                only=("PKM", "Skeleton stock", "Trunnion"),
                cut=lambda a: a[:, 0] > 0,
            )
        ).save(WORK / "pkm.png")
    return m


if __name__ == "__main__":
    for name in sys.argv[1:] or ["mi4", "mi8"]:
        views(name)
