"""Compare the structures in a saved Forge GameTest world with the reviewed camps."""
import json
from collections import Counter
from pathlib import Path
import re
import sys

import numpy as np
import nbtlib
import check_world as reader
from camps import base, wall_openings, walltrace
from generate import OUT, REGIONS, PAD

WORK = Path("build/city300")


def check(slug, x, z, y, tx, tz, distance, biome):
    layout=nbtlib.load(OUT/(slug+".nbt"))
    names=[str(b["Name"]).split(":")[1] for b in layout["Palette"]]
    data=np.asarray(layout["Columns"]).view(np.uint8).reshape(168,200,-1)
    actual=reader.block
    errors=Counter()
    for k,i,j in zip(*np.nonzero(data)):
        expected=names[data[k,i,j]]
        b=actual(x+int(i)-PAD, y+int(j), z+int(k)-PAD)
        if b!=expected:
            errors[expected+" -> "+b]+=1
    print(slug,biome,distance,"blocks from city,",np.count_nonzero(data),"blocks checked",errors,flush=True)
    site=base(REGIONS[slug])
    assert not any("rail" in name for name in names)
    assert np.hypot(x+84-tx-8,z+68-tz)<=1000
    def at(i,j,k):
        return actual(x+i,y+j-1,z+k)
    for i,k in walltrace(site.r):
        assert all(at(i,j,k)!="air" for j in range(2,6)), (slug,"wall",i,k)
    for i,k in wall_openings(site.r):
        assert all(at(i+dx,j,k)=="air" for j in range(2,7) for dx in range(-4,5)), (slug,"gate",i,k)
    towers=0
    for label,i,j,k in site.points:
        for offset in [0,1]:
            block=at(i,j+offset,k)
            assert block in ("air","grass","fern") or block.endswith("_carpet"), (label,block,i,j,k)
        if label.endswith("观察室"):
            towers+=1
            assert at(i,16,k)!="air" and at(i,11,k)!="air", (slug,label)
    assert towers==6
    assert not errors, errors
    return dict(style=slug, biome=biome, town=[tx+8,tz], camp=[x+84,y+1,z+68],
                distance=round(float(distance),1), checkedBlocks=int(np.count_nonzero(data)),
                differences=dict(errors), checkedPositions=len(site.points), gates=2, towers=towers)


if __name__=="__main__":
    n=sys.argv[1]
    reader.ROOT=WORK/("world"+n)/"world"
    log=(WORK/("run"+n+".log")).read_text(encoding="utf8",errors="replace")
    assert "CAMP_CHECK_DONE" in log and "BUILD SUCCESSFUL" in log
    rows=re.findall(r"CAMP_BOUNDS (\w+) (-?\d+) (-?\d+) (\d+) (-?\d+) (-?\d+) ([\d.]+) (minecraft:\w+)",log)
    assert {r[0] for r in rows}==REGIONS.keys()
    results=[]
    for slug,*coords,distance,biome in rows:
        reader.chunk.cache_clear()
        results.append(check(slug,*map(int,coords),distance,biome))
    Path("art/peace_atlas/worldgen.json").write_text(json.dumps(dict(seed=0,camps=results),indent=2)+"\n",encoding="utf8")
