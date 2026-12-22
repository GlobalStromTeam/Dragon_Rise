"""Compare the two user references with the exported model in fixed orthographic views."""

import numpy as np
from mesh import ART, V
from PIL import Image, ImageDraw, ImageFont
from render import WORK, Model


def reference(path):
    cache = path.parent / "shell.npy"
    if cache.exists() and cache.stat().st_mtime >= path.stat().st_mtime:
        return np.load(cache)
    use = False
    pts = []
    faces = []
    for line in path.open(encoding="utf-8"):
        if line.startswith("o "):
            use = line.split("#")[-1].startswith(
                ("fuse", "gear", "wheel", "tail", "door", "blister", "radiator", "hoist", "fara")
            )
        if line.startswith("v "):
            pts.append([float(x) for x in line.split()[1:4]])
        if line.startswith("f ") and use:
            f = [int(x.split("/")[0]) - 1 for x in line.split()[1:]]
            for k in range(1, len(f) - 1):
                faces.append([f[0], f[k], f[k + 1]])
    shell = (V(pts)[faces] * [1, 1, -1]) + [0, 2, 0]
    np.save(cache, shell)
    return shell


def project(tris, front, top):
    out = Image.new("L", (450 if front else 1200, 420))
    d = ImageDraw.Draw(out)
    xy = (tris[:, :, [0, 1]] if front else tris[:, :, [2, 0]] if top else tris[:, :, [2, 1]]) * [60, -60]
    xy += [225 if front else 380, 210 if top else 340]
    for t in xy.astype(int).reshape(-1, 6).tolist():
        d.polygon(t, 255)
    return out


for name, kind in [("mi4", "4AV"), ("mi8", "8TV")]:
    ref = reference(next((WORK / kind).glob("*.obj")))
    m = Model(name)
    target = m.p[[t[2] not in ("move_propeller", "move_tailPropeller") for t in m.tris]]
    page = Image.new("RGB", (1650, 840), "#f7f8f4")
    for front, top, xy in [(False, False, (0, 0)), (False, True, (0, 420)), (True, False, (1200, 0))]:
        a, b = [project(t, front, top) for t in (ref, target)]
        img = Image.new("RGB", a.size, "#f7f8f4")
        img.paste("#559ebd", mask=a)
        img.paste("#d68c57", mask=b)
        img.paste("#414d4a", mask=Image.fromarray(np.minimum(np.array(a), np.array(b))))
        page.paste(img, xy)
    d = ImageDraw.Draw(page)
    for i, (color, title) in enumerate(
        [
            ("#559ebd", "Reference  " + kind),
            ("#d68c57", "Dragon Rise  " + name),
            ("#414d4a", "Shared silhouette"),
        ]
    ):
        d.rectangle((1270, 504 + i * 44, 1290, 524 + i * 44), color)
        d.text((1304, 502 + i * 44), title, fill="#28352e", font=ImageFont.truetype("arial.ttf", 19))
    page.save(ART / (name + "_fit.png"))
    page.thumbnail((900, 540))
    page.save(WORK / (name + "_fit.png"))
