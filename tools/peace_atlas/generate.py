"""Compile the reviewed peacekeeping sites into column-major worldgen resources.

Run from the project root with tools/peace_atlas, tools/cold_war_07 and
tools/town_atlas on PYTHONPATH. Uses the Minecraft 1.20.1 block report.
"""
import json
from pathlib import Path

import numpy as np
from nbtlib import ByteArray, Compound, Int
from PIL import Image, ImageDraw, ImageFilter
import export as ex
from camps import AIR, LINES, base, walltrace

REGIONS = {"elms":"E", "oasis":"M", "market":"A"}
OUT = Path("src/main/resources/data/drcity/camps")
PAD = 16


def compile_site(region, report):
    site = base(region)
    # Replace the review model's detached terrain fringe with an elevation
    # blend. Preserve all tower/door footprints, wall elbows and both roads.
    mask = Image.new("L", (site.w, site.d))
    pen = ImageDraw.Draw(mask)
    pen.polygon(LINES[region], fill=1)
    pen.point(walltrace(region), fill=1)
    for room in site.rooms:
        pen.rectangle(room, fill=1)
    mask.paste(1, (0, 0, site.w, site.d), site.trunk.point(lambda t: 255 if t else 0))
    # Adjacent chunks can decorate after the camp was built. Natural stone
    # in European paths is an ore target, smooth stone is not.
    site.b = {(x,y,z):("smooth_stone" if block=="stone" else block) for (x,y,z),block in site.b.items()
              if y >= 1 and mask.getpixel((x,z)) and block != AIR}
    ids = {b:i for i,b in enumerate([AIR] + sorted(set(site.b.values())))}
    assert len(ids) <= 256
    height = max(y for _,y,_ in site.b)
    columns = np.zeros((site.d+2*PAD, site.w+2*PAD, height), dtype=np.uint8)
    for (x,y,z),block in site.b.items():
        columns[z+PAD,x+PAD,y-1] = ids[block]
    assert columns.shape[:2] == (168,200)
    occupied = columns[:,:,0] != 0
    assert np.array_equal(occupied, columns.any(axis=2))
    fringe = Image.fromarray(occupied.astype("uint8"))
    fade = np.full(occupied.shape,PAD,dtype=np.uint8)
    for distance in range(PAD):
        fade[(np.asarray(fringe) != 0) & (fade == PAD)] = distance
        fringe = fringe.filter(ImageFilter.MaxFilter(3))
    return Compound(Height=Int(height), Palette=ex.native_palette(site,report),
                    Columns=ByteArray(columns.flatten().view(np.int8)),
                    Fade=ByteArray(fade.flatten().view(np.int8)))


if __name__ == "__main__":
    report = json.loads((ex.WORK / "generated/reports/blocks.json").read_text(encoding="utf-8"))
    OUT.mkdir(parents=True,exist_ok=True)
    for slug,region in REGIONS.items():
        nbt = compile_site(region,report)
        (OUT / (slug+".nbt")).write_bytes(ex.data(nbt))
        print(slug, len(nbt["Palette"]), np.count_nonzero(nbt["Columns"]), "blocks")
