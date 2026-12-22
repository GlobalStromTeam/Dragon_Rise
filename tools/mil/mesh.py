"""Flat Bedrock mesh authoring in metres, +X port, +Y up, +Z aft."""

import base64
import json
import random
import uuid
from math import cos, pi, sin
from pathlib import Path

import numpy as np
from PIL import Image, ImageColor, ImageDraw
from surface import clear_contact_faces

ROOT = Path(__file__).resolve().parents[2]
ART = ROOT / "art/mil"
ASSETS = ROOT / "src/main/resources/assets/dragonrise_reforge"
DATA = ROOT / "src/main/resources/data/dragonrise_reforge"


def V(p):
    return np.array(p, dtype=float)


X, Y, Z = np.eye(3)


def unit(d):
    return d / np.linalg.norm(d)


def frame(d):
    d = unit(d)
    u = unit(np.cross(Y if abs(d[1]) < 0.95 else X, d))
    return u, np.cross(d, u)


def rounded(p):
    return np.round(p, 5).tolist()


def dump(path, data, compact=False):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(
        json.dumps(
            data,
            ensure_ascii=False,
            allow_nan=False,
            **({"separators": (",", ":")} if compact else {"indent": 2}),
        )
        + "\n",
        encoding="utf-8",
    )


palette = {
    "paint": "555f4b",
    "light": "66705b",
    "shade": "424b3d",
    "deep": "313b30",
    "edge": "808978",
    "dark": "212928",
    "metal": "464e4e",
    "alloy": "889089",
    "tire": "242729",
    "rubber": "323638",
    "void": "13191b",
    "glass": "37515b",
    "seal": "253535",
    "liner": "697266",
    "canvas": "565b44",
    "belt": "393f36",
    "floor": "3e4946",
    "teal": "467978",
    "pad": "484b3c",
    "red": "b83930",
    "green": "669b70",
    "amber": "d59e42",
    "ivory": "d9d7be",
    "wood": "885136",
    "steel": "323940",
    "brass": "b79050",
    "blade": "414749",
    "sky": "697e7c",
    "blue": "436576",
}
N = 1024


def paint_tile(key):
    mat, w, h, shade, style, seed = key
    rand = random.Random(seed + 31 * w + 79 * h)
    color = ImageColor.getrgb("#" + palette[mat])

    def rgb(d):
        return tuple(max(1, min(255, v + shade + d)) for v in color)

    img = Image.new("RGB", (w, h), rgb(0))
    d = ImageDraw.Draw(img)
    if style == "panel" or style == "edge":
        if h >= 4:
            d.line((0, h - 1, w - 1, h - 1), rgb(-17))
        if w >= 7 and h >= 5 and style == "panel":
            d.line((0, 1, 0, h - 2), rgb(-12))
            for k in range(1, w - 1, 9):
                if rand.random() < 0.6:
                    d.point((k, 1), rgb(24))
                    d.point((k, 2), rgb(-14))
            for _ in range(w * h // 96):
                x, y = rand.randrange(w), rand.randrange(h)
                d.line((x, y, x + rand.randint(0, 3), y), rgb(rand.choice([-5, 5, 7])))
        if w >= 3 and h >= 2:
            x = rand.randint(0, 2)
            while x < w:
                d.line((x, 0, x + rand.randint(1, 7), 0), rgb(rand.choice([22, 35, 42])))
                if rand.random() < 0.35:
                    d.point((x, 0), rgb(74))
                x += rand.randint(6, 13)
    if style == "glaze" and w >= 7 and h >= 6:
        d.line((w // 2, 1, w - 2, 1), rgb(22))
        d.line((w // 2 + 2, 2, w - 2, 2), rgb(12))
        d.line((1, h - 3, 3, h - 5), rgb(11))
    if mat == "wood":
        for j in range(1, h, 3):
            d.line((rand.randint(0, w // 2), j, w - 1, j), rgb(rand.choice([-18, 15])))
    if style == "louvre":
        for j in range(1, h - 1, 3):
            d.line((1, j, w - 2, j), rgb(-32))
            d.line((1, j + 1, w - 2, j + 1), rgb(18))
    if style == "dial":
        for y in range(4, h - 2, 8):
            for x in range(4, w - 2, 8):
                d.ellipse((x - 3, y - 3, x + 3, y + 3), "#101b20", outline="#879690")
                d.line((x, y, x + rand.choice([-1, 0, 1]), y - 2), "#e5e6d5")
                d.point((x - 2, y + 1), "#c85b43")
    if style == "keys":
        for y in range(1, h - 1, 3):
            for x in range(1, w - 1, 3):
                d.rectangle(
                    (x, y, x + 1, y + 1), rand.choice(["#a7b4a7", "#222c2f", "#192628", "#dda641", "#c14d3b"])
                )
    if style == "tread":
        for x in range(2, w, 4):
            d.line((x, 0, x, h - 1), rgb(-9))
    return img


class Mesh:
    def __init__(self, name):
        self.name = name
        self.bones = {}
        self.parts = {}
        self.bone("root", None)
        self.bone("base", "root")
        self.bone("body", "base")
        self.part("Fuselage")

    def bone(self, name, parent="body", pivot=(0, 0, 0), yaw=0):
        assert name not in self.bones and (parent in self.bones or parent is None)
        b = self.bones[name] = {"name": name, "pivot": rounded(V(pivot) * 16)}
        if parent:
            b["parent"] = parent
        if yaw:
            b["rotation"] = [0, yaw, 0]
        return name

    def part(self, name, bone="body"):
        self.layer = self.parts.setdefault((bone, name), [])

    def face(self, points, mat, normal, style="edge", scale=None):
        pts = V(points)
        n = unit(np.cross(pts[1] - pts[0], pts[2] - pts[0]))
        assert np.isfinite(n).all()
        # SBM mirrors X when baking. Reverse order here to keep its outward normals.
        if n @ normal > 0:
            pts = pts[::-1]
        else:
            n = -n
        # Orthonormal projection keeps steep, thin faces from collapsing to a UV line.
        u = unit(np.cross(Y if abs(n[1]) < 0.94 else X, n))
        v = np.cross(u, n)
        uv = pts @ np.stack([u, v]).T
        uv -= uv.min(axis=0)
        span = uv.max(axis=0)
        uv /= np.maximum(span, 1e-8)
        if style == "flat":
            w, h = 2, 2
        elif (
            style == "skin"
            and abs(n[0]) > 0.65
            and pts[:, 2].min() < 0.25
            and pts[:, 2].max() > -1.55
            and pts[:, 1].min() < 2.03
            and pts[:, 1].max() > 1.21
        ):
            # All facets on each marked flank share the same pixel grid.
            raw = pts[:, [2, 1]] * 40
            start = np.floor(raw.min(0))
            size = np.maximum(2, np.ceil(raw.max(0)) - start)
            uv = (raw - start) / size
            w, h = size.astype(int).tolist()
        else:
            density = scale or (54 if mat in ("steel", "wood", "brass") else 17)
            w, h = np.maximum(2, np.ceil(span * density)).astype(int).tolist()
        shade = round((n[1] * 10 - abs(n[2]) * 3) / 3) * 3
        if mat in ("ivory", "red", "green", "amber"):
            shade = 0
        key = (mat, w, h, shade, style, len(self.layer) % 5 if w * h > 75 else 0)
        self.layer.append((pts, uv, key))

    def join(self, a, b, mat, style="edge", skip=()):
        for i in range(len(a)):
            if i in skip:
                continue
            j = (i + 1) % len(a)
            self.face(
                [a[i], a[j], b[j], b[i]],
                mat if isinstance(mat, str) else mat[i],
                a[i] + a[j] - 2 * np.mean(a, axis=0),
                style,
            )

    def cap(self, ring, mat, normal):
        mid = np.mean(ring, axis=0)
        for i in range(len(ring)):
            self.face([mid, ring[i - 1], ring[i]], mat, normal, "flat")

    def box(self, c, size, mat, style="edge", axes=None):
        axes = np.eye(3) if axes is None else V(axes)
        a, b, d = axes * V(size)[:, None] * 0.5
        c = V(c)
        for i, (u, v, w) in enumerate([(a, b, d), (b, d, a), (d, a, b)]):
            for sign in [-1, 1]:
                k = c + sign * w
                self.face([k - u - v, k + u - v, k + u + v, k - u + v], mat, w * sign, style)

    def beam(self, start, end, width, mat, height=None, style="edge"):
        a, b = V(start), V(end)
        assert np.linalg.norm(b - a) > 1e-6, (a, b)
        u, v = frame(b - a)
        self.box(
            (a + b) / 2, (width, height or width, np.linalg.norm(b - a)), mat, style, (u, v, unit(b - a))
        )

    def pipe(self, start, end, r, mat, r2=None, style="flat", caps=True):
        a, b = V(start), V(end)
        assert np.linalg.norm(b - a) > 1e-6, (a, b)
        u, v = frame(b - a)
        shape = V([u * cos(t * pi / 4 + pi / 8) + v * sin(t * pi / 4 + pi / 8) for t in range(8)]) / cos(
            pi / 8
        )
        lo = a + r * shape
        hi = b + (r if r2 is None else r2) * shape
        self.join(lo, hi, mat, style)
        if caps:
            self.cap(lo, mat, a - b)
            self.cap(hi, mat, b - a)

    def atlas(self):
        faces = [f for layer in self.parts.values() for f in layer]
        pad = 2
        tex = Image.new("RGB", (N, N), "#333a32")
        pos = {}
        x = y = row = 0
        for pts, uv, key in sorted(faces, key=lambda f: (-f[2][2], -f[2][1])):
            _, w, h, *_ = key
            if x + w + 2 * pad > N:
                x, y, row = 0, y + row, 0
            if y + h + 2 * pad > N:
                raise ValueError(("atlas overflow", key, y))
            tile = paint_tile(key)
            if key[4] == "skin":
                from hound import skin

                tile = skin(tile, pts, uv)
            tex.paste(
                Image.fromarray(np.pad(np.asarray(tile), ((pad, pad), (pad, pad), (0, 0)), mode="edge")),
                (x, y),
            )
            pos[id(pts)] = V([x + pad, y + pad])
            row = max(row, h + pad * 2)
            x += w + pad * 2
        return tex, pos

    def export(self):
        name = self.name

        def uid(s):
            return str(uuid.uuid5(uuid.NAMESPACE_URL, "dragonrise/mil/" + name + "/" + s))

        clear_contact_faces(self.parts)
        tex, atlas = self.atlas()
        texpath = ASSETS / f"textures/entity/{name}.png"
        tex.save(texpath)
        groups = []
        nodes = {}
        elements = []
        for i, (k, b) in enumerate(self.bones.items()):
            groups.append(
                {
                    "name": k,
                    "uuid": uid(k),
                    "origin": rounded(V(b["pivot"]) * [-1, 1, 1]),
                    "rotation": [0, -b.get("rotation", [0, 0, 0])[1], 0],
                    "color": i % 8,
                    "visibility": True,
                    "export": True,
                    "children": [],
                }
            )
            nodes[k] = {"uuid": uid(k), "isOpen": k in ("root", "base"), "children": []}
            if k != "root":
                nodes[b["parent"]]["children"].append(nodes[k])
        for (bone, title), layer in self.parts.items():
            if not layer:
                continue
            mesh = self.bones[bone].setdefault(
                "poly_mesh", {"normalized_uvs": True, "positions": [], "uvs": [], "polys": []}
            )
            e = {
                "name": title,
                "uuid": uid(bone + "/" + title),
                "type": "mesh",
                "shading": "flat",
                "origin": [0, 0, 0],
                "rotation": [0, 0, 0],
                "vertices": {},
                "faces": {},
                "visibility": True,
                "export": True,
                "color": len(elements) % 8,
            }
            elements.append(e)
            nodes[bone]["children"].append(e["uuid"])
            idx = {}
            for pts, uv, key in layer:
                poly = []
                face = {"texture": 0, "vertices": [], "uv": {}}
                for p, t in zip(pts, atlas[id(pts)] + uv * key[1:3]):
                    q = rounded(p * 16)
                    if tuple(q) not in idx:
                        idx[tuple(q)] = len(mesh["positions"])
                        mesh["positions"].append(q)
                    i = idx[tuple(q)]
                    vn = f"v{i}"
                    e["vertices"][vn] = [-q[0], q[1], q[2]]
                    face["vertices"].append(vn)
                    face["uv"][vn] = rounded(t)
                    poly.append([i, len(mesh["polys"]), len(mesh["uvs"])])
                    mesh["uvs"].append([round(t[0] / N, 9), round(1 - t[1] / N, 9)])
                assert len(set(face["vertices"])) == len(pts)
                e["faces"][f"f{len(e['faces'])}"] = face
                mesh["polys"].append(poly)
        desc = {
            "identifier": "geometry." + name,
            "texture_width": N,
            "texture_height": N,
            "visible_bounds_width": 32,
            "visible_bounds_height": 9,
            "visible_bounds_offset": [0, 3, 0],
        }
        dump(
            ASSETS / f"models/bedrock/vehicle/{name}.geo.json",
            {
                "format_version": "1.16.0",
                "minecraft:geometry": [{"description": desc, "bones": list(self.bones.values())}],
            },
            True,
        )
        texture = {
            "name": name + ".png",
            "id": "0",
            "uuid": uid("texture"),
            "width": N,
            "height": N,
            "uv_width": N,
            "uv_height": N,
            "internal": True,
            "source": "data:image/png;base64," + base64.b64encode(texpath.read_bytes()).decode(),
        }
        dump(
            ART / f"{name}.bbmodel",
            {
                "meta": {"format_version": "5.0", "model_format": "bedrock", "box_uv": False},
                "name": name,
                "model_identifier": name,
                "resolution": {"width": N, "height": N},
                "groups": groups,
                "elements": elements,
                "textures": [texture],
                "outliner": [nodes["root"]],
            },
            True,
        )
        print(
            name,
            len(groups),
            "bones",
            len(elements),
            "meshes",
            sum(len(e["faces"]) for e in elements),
            "faces",
        )
