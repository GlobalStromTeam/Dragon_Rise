"""Compile the atlas into independent, rotated-at-runtime Dragon Rise lots."""
import json
import sys
from collections import deque
from pathlib import Path
from random import Random
from math import sin, cos

import numpy as np
from nbtlib import ByteArray, Compound, Int

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / 'cold_war_07'))
import export as ex
from structures import (Site, sites, state, AIR, C, S, P, A, D, T, G, W, Y, L, O, R,
                        PL, GR, BAR, F, CR, SH, DIR, GL)
from grounds import clinic, roads, LOTS

OUT = Path('src/main/resources/data/drcity/bases')
# Each cache has a verified standing position and a separate, adjacent barrel.
# Coordinates are local to the original building before centring and rotation.
MODULES = {
    'roads': (('roads',93,2,180), ('roads',93,2,180)),
    'barracks': (('N05',7,2,24), ('D05',8,2,24)),
    'signals': (('N08',25,11,6), ('D09',24,11,9)),
    'depot': (('W04',34,7,10), ('D04',31,8,12)),
    'command': (('B02',32,2,11), ('D02',30,2,12)),
    'workshop': (('N09',40,2,16), ('N09',40,2,16)),
    'hangar': (('H01',8,7,11), ('D01',41,2,21)),
    'fuel': (('N07',7,2,32), ('D07',13,2,34)),
    'utility': (('S09',36,2,22), ('D08',31,2,32)),
    'range': (('R03',34,9,33), ('D03',37,8,28)),
    'clinic': (('clinic',27,2,9), ('clinic',27,2,9))
}
# Collapse roof bays above the usable floors, retaining the stairs and landings.
BREACH = {
    'N05': (33,22,5,4), 'D05': (35,19,6,4), 'N08': (12,30,5,4),
    'D09': (14,29,5,4), 'D01': (29,25,6,7), 'H01': (26,15,7,8),
    'D04': (10,21,6,6), 'W04': (9,16,6,6), 'N09': (28,20,5,6),
    'N07': (11,10,9,6), 'D07': (12,13,9,6), 'R03': (20,36,5,5),
    'D03': (11,35,5,4), 'D08': (33,33,5,4), 'S09': (14,21,8,6),
    'B02': (12,20,6,4), 'D02': (12,20,6,4), 'clinic': (34,31,5,4),
    'roads': (89,181,5,3)
}


def decay(a, code, sand, rng):
    cx,cz,low,r = BREACH[code]
    for (x,y,z),m in sorted(a.b.items()):
        name = state(m)[0]
        if not y: continue
        if name in (BAR,F): m = name
        if name=='barrel': m = rng.choice([PL,'stripped_spruce_wood','dark_oak_planks'])
        if name=='redstone_block': m = 'red_terracotta'
        if m=='stone': m = S
        if m==L and rng.random()<.88: m = 'gray_concrete' if sand else 'cyan_terracotta'
        if code=='N09' and sand:
            m = {GR:'sand',O:'smooth_sandstone',GL:'light_gray_stained_glass',
                 'blue_concrete':'orange_terracotta'}.get(m,m)
        d = ((x-cx)**2 + (z-cz)**2)**.5
        if y>=low and d < r+rng.uniform(-1.1,1.1):
            m = AIR
        elif y>=low and d<r+1.7 and rng.random()<.42:
            m = rng.choice(['cracked_stone_bricks',G,'cracked_deepslate_bricks'])
        elif 'stained_glass' in m and rng.random()<.39:
            m = AIR
        elif m in (C,S,P,A,T,'bricks',G,O,D) and rng.random()<.11:
            if m in (C,S,P,A):
                m = rng.choice([A,'cracked_stone_bricks',P,'light_gray_terracotta' if sand else 'mossy_stone_bricks'])
            elif m=='bricks': m = 'red_terracotta'
            else: m = rng.choice(['gray_terracotta',T,'cracked_deepslate_bricks'])
        elif m in (W,Y,R,'blue_concrete') and rng.random()<.29:
            m = {'blue_concrete':'blue_terracotta',W:'light_gray_concrete',R:'red_terracotta',Y:'yellow_terracotta'}[m]
        if y==1 and m in (G,T,A,S,C,P,Y,W,'yellow_terracotta') and (x,2,z) not in a.b:
            patch = sin(.38*x+.17*z)+cos(.37*z-.21*x)+sin(.13*z-.07*x)
            if patch+rng.random()>2.05:
                m = rng.choice(['sand','sandstone','smooth_sandstone'] if sand else
                               [GR,'moss_block','coarse_dirt','mossy_cobblestone'])
        a.put(x,y,z,m)
    # Clear unsupported fragments before growing vegetation. Work upward from
    # actual foundations so the holes never leave floating roof islands.
    todo = deque(q for q in a.b if q[1]==1)
    linked = set(todo)
    while todo:
        x,y,z = todo.popleft()
        for q in ((x-1,y,z),(x+1,y,z),(x,y,z-1),(x,y,z+1),(x,y-1,z),(x,y+1,z)):
            if q in a.b and q not in linked and q[1]>1:
                todo.append(q)
                linked.add(q)
    a.b = {q:m for q,m in a.b.items() if q in linked}
    # Rubble and creepers concentrate at wall feet. Keep a level central aisle.
    for (x,y,z),m in sorted(a.b.items()):
        if y!=1 or (x,2,z) in a.b or (x,3,z) in a.b: continue
        if any(abs(x-i)+abs(z-k)<3 for i,j,k in a.anchor): continue
        if code=='roads' and (103<=x<=111 or min(abs(x-79),abs(z-79),abs(x-136),abs(z-136))<3): continue
        if m in (GR,'coarse_dirt','moss_block') and rng.random()<.33:
            a.put(x,2,z,rng.choice(['grass','fern']))
        elif m=='sand' and rng.random()<.05:
            a.put(x,2,z,'dead_bush')
        elif rng.random()<.24 and any(a.b.get((x+i,3,z+k)) in (C,P,T,G,O,'bricks') for i,k in DIR.values()):
            if not sand and rng.random()<.55:
                for j in range(2,rng.randint(3,6)):
                    if (x,j,z) in a.b: break
                    a.put(x,j,z,'oak_leaves[persistent=true]')
            else:
                a.put(x,2,z,rng.choice(['sandstone_slab','smooth_sandstone_slab'] if sand else
                                       ['mossy_cobblestone_slab','cobblestone_slab',SH]))
    # Webs hang from corners, out of the two-block walking clearance.
    for (x,y,z),m in sorted(a.b.items()):
        if y<5 or m not in (P,C,T,O,S,PL) or rng.random()>.045: continue
        if (x,y-1,z) not in a.b and any((x+i,y-1,z+k) in a.b for i,k in DIR.values()):
            a.put(x,y-1,z,'cobweb')


def module(role, sand, catalog):
    from copy import deepcopy
    code,x,y,z = MODULES[role][int(sand)]
    a = roads(sand) if code=='roads' else clinic(sand) if code=='clinic' else deepcopy(catalog[code])
    rng = Random('07/'+role+str(sand))
    decay(a,code,sand,rng)
    assert (x,y-1,z) in a.b and a.b.get((x,y,z),AIR) in (AIR,'grass','fern','dead_bush'), (code,x,y,z,a.b.get((x,y,z)))
    a.put(x,y,z,CR)
    a.put(x,y-1,z,Y)
    # A yellow stripe and a light distinguish the three archive containers.
    if role in ('signals','depot','barracks'):
        a.put(x,y+1,z,'lantern')
    if role!='roads':
        dx,dz = (48-a.w)//2,(48-a.d)//2
        tile = Site(role,a.cn,'',48,48,'','',4,15)
        tile.box(0,1,0,47,1,47,'sand' if sand else GR)
        for (i,j,k),m in a.b.items(): tile.put(i+dx,j,k+dz,m)
        tile.anchor = [(i+dx,j,k+dz) for i,j,k in a.anchor]
        tile.points = [(n,i+dx,j,k+dz) for n,i,j,k in a.points]
        # Extend the original south entrance to the common 48-block boundary.
        u,_,v = tile.anchor[0]
        for k in range(v+1,48):
            for i in range(u-1,u+2): tile.put(i,1,k,P)
        tile.anchor.insert(0,(u,2,47))
        a = tile
        x,z = x+dx,z+dz
    a.finish()
    # Ore veins generated from adjacent chunks can still replace raw andesite.
    a.b = {q:('stone_bricks' if block==A else block) for q,block in a.b.items()}
    assert a.loot==[(x,y,z)]
    assert a.h<=36
    return a


def encode(a,report):
    ids = {m:i for i,m in enumerate([AIR]+sorted(set(a.b.values())))}
    assert len(ids)<=256
    columns = np.zeros((a.d,a.w,a.h-1),dtype=np.uint8)
    for (x,y,z),m in a.b.items(): columns[z,x,y-1] = ids[m]
    fade = np.zeros((a.d,a.w),dtype=np.uint8)
    if a.w==216:
        z,x = np.indices(fade.shape)
        fade = np.maximum.reduce([16-x,16-z,x-199,z-199,0*x]).astype(np.uint8)
        for u,v in LOTS: fade[v:v+48,u:u+48]=16
    assert np.array_equal(fade==0,columns[:,:,0]!=0)
    assert np.array_equal(fade==0,columns.any(axis=2))
    return ex.data(Compound(Height=Int(a.h-1),Palette=ex.native_palette(a,report),
                            Columns=ByteArray(columns.flatten().view(np.int8)),Fade=ByteArray(fade.flatten().view(np.int8))))


def check(a):
    # Conservative traversal from the road, without jumping, mining or placing
    # blocks. Atlas stairs allow access to the upper office and roof platform.
    x,y,z = a.loot[0]
    candidates = [(x+i,y,z+k) for i,k in DIR.values() if (x+i,y,z+k) not in a.b and (x+i,y-1,z+k) in a.b]
    for target in candidates:
        a.points.append(('物资',*target))
        try:
            ex.walk(a)
            return
        except AssertionError:
            a.points.pop()
    raise ValueError((a.id,a.loot,'inaccessible'))


def check_connections(tiles):
    # The frame has no floor in the lots. Reach each possible threshold using
    # only the shared roads, then use the individual lot walk to the cache.
    frame = tiles['roads']
    for name,tile in tiles.items():
        if name=='roads': continue
        u,_,_ = tile.anchor[0]
        for x,z in LOTS:
            if (x==84)!=(name=='signals'): continue
            rear = name in ('fuel','utility','command','barracks','signals')
            middle = name in ('workshop','hangar','command','barracks')
            front = name in ('range','clinic','depot')
            if z==27 and rear: pos = (x+u,z+48)
            elif z==141 and front: pos = (x+47-u,z-1)
            elif z==84 and middle: pos = (x+48,z+47-u) if x==27 else (x-1,z+u)
            else: continue
            frame.points.append((name,pos[0],2,pos[1]))
    ex.walk(frame)


if __name__=='__main__':
    report = json.loads((ex.WORK/'generated/reports/blocks.json').read_text(encoding='utf8'))
    catalog = {a.num:a for a in sites()}
    for sand,style in enumerate(('plains','desert')):
        folder = OUT/style
        folder.mkdir(parents=True,exist_ok=True)
        tiles = {role:module(role,bool(sand),catalog) for role in MODULES}
        for role,a in tiles.items():
            check(a)
        check_connections(tiles)
        for role,a in tiles.items():
            (folder/(role+'.nbt')).write_bytes(encode(a,report))
