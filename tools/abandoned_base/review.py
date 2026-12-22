"""Read the Forge test world's saved starts, check blocks and render their actual layouts."""
import io
import re
import sys
import zlib
from collections import Counter, deque
from functools import lru_cache
from pathlib import Path

import nbtlib
import numpy as np
from PIL import Image, ImageDraw, ImageFont, ImageColor
from generate import OUT, Site
import axon
from structures import encode

sys.path.extend(['tools/city30','tools/town_atlas'])
import check_world as reader

ART = Path('art/abandoned_base')
ROT = ['NONE','CLOCKWISE_90','CLOCKWISE_180','COUNTERCLOCKWISE_90']
DIR = ['north','east','south','west']
COLORS = dict(cracked_stone_bricks='7c807e',cracked_deepslate_bricks='494751',cobweb='d6d9d3',
              mossy_cobblestone='6c785d',mossy_cobblestone_slab='768569',ladder='b68a52',
              cobblestone_slab='797e80',mossy_stone_bricks='788468',oak_leaves='53783b',
              smooth_sandstone_slab='e1c58a')
axon.RGB.update({k:ImageColor.getrgb('#'+v) for k,v in COLORS.items()})


def starts(style,cx,cz):
    i,k = cx//16,cz//16
    with (reader.ROOT/'region'/f'r.{i//32}.{k//32}.mca').open('rb') as f:
        f.seek(4*((i%32)+32*(k%32)))
        f.seek(int.from_bytes(f.read(3),'big')*4096)
        size = int.from_bytes(f.read(4),'big')
        assert f.read(1)==b'\x02'
        data = nbtlib.File.parse(io.BytesIO(zlib.decompress(f.read(size-1))))
    return data['structures']['starts']['drcity:base_'+style]['Children']


def rotate(entry,n):
    block = str(entry['Name']).split(':')[1]
    def direction(s):
        return DIR[(DIR.index(s)+n)%4] if s in DIR else s
    props = {direction(k):direction(str(v)) for k,v in entry.get('Properties',{}).items()}
    if n%2 and props.get('axis') in ('x','z'):
        props['axis'] = 'x' if props['axis']=='z' else 'z'
    return block,encode(block,props)


def paths(cx,cy,cz,turn,caches):
    # Walk the actual saved world, including any vegetation placed from adjacent
    # chunks. No jumps, ladders, swimming or breaking walls are required.
    x,z = 91,183
    for _ in range(turn): x,z = 183-z,x
    gate = (cx+x-92,cy,cz+z-92)
    @lru_cache(None)
    def block(i,j,k):
        return reader.block(i,j,k)
    def clear(i,j,k):
        b = block(i,j,k)
        return b in ('air','cave_air','grass','fern','dead_bush') or b.endswith('_carpet')
    assert clear(*gate) and clear(gate[0],cy+1,gate[2])
    distance = {gate:0}
    queue = deque([gate])
    reached = {}
    while queue:
        x,y,z = queue.popleft()
        for i,k in ((x+1,z),(x-1,z),(x,z+1),(x,z-1)):
            if not (cx-92<=i<cx+92 and cz-92<=k<cz+92): continue
            if (i,y,k) in caches:
                reached.setdefault(caches[i,y,k],distance[x,y,z])
            for j in (y,y+1,y-1):
                if j<cy or (i,j,k) in distance or not clear(i,j,k) or not clear(i,j+1,k): continue
                floor = block(i,j-1,k)
                if clear(i,j-1,k) or floor in ('water','iron_bars','chain','cobweb','ladder') or floor.endswith('_fence'): continue
                if j>y and (not floor.endswith('_stairs') or not clear(x,y+2,z)): continue
                if j<y and not clear(i,y+1,k): continue
                distance[i,j,k] = distance[x,y,z]+1
                queue.append((i,j,k))
    print('Steps from gate',reached,flush=True)
    assert len(caches)==len(reached)==8


def audit(style,cx,cy,cz):
    reader.chunk.cache_clear()
    pieces = starts(style,cx,cz)
    assert len(pieces)==8
    view = Site(style,'','',184,184,'','',4,8)
    # Face the gate in both views. Check each rotated block in world coordinates first.
    front = ROT.index(str(pieces[0]['Turn']))
    errors = Counter()
    foliage = 0
    names = []
    caches = {}
    for piece in pieces:
        x0,_,z0,x1,_,z1 = map(int,piece['BB'])
        module = str(piece['Module'])
        names.append(module.split('/')[1])
        n = ROT.index(str(piece['Turn']))
        tile = nbtlib.load(OUT/(module+'.nbt'))
        palette = [rotate(p,n-front) for p in tile['Palette']]
        columns = np.asarray(tile['Columns']).view(np.uint8).reshape(z1-z0+1,x1-x0+1,-1)
        blocks = np.rot90(columns,-n)
        for k,i,j in zip(*np.nonzero(blocks)):
            x,y,z = x0+int(i),cy-1+int(j),z0+int(k)
            expected,state = palette[blocks[k,i,j]]
            actual = reader.block(x,y,z)
            if actual=='barrel': caches[x,y,z] = module.split('/')[1]
            if actual!=expected:
                if actual.endswith('_leaves') and (expected in ('grass','fern') or expected.endswith('_leaves')):
                    foliage += 1
                else:
                    errors[expected+' -> '+actual]+=1
            u,v = x-cx+92,z-cz+92
            for _ in range(front): u,v = v,183-u
            pos = (u,int(j),v)
            assert pos not in view.b
            view.put(*pos,state)
    print(style,cx,cy,cz,names,len(view.b),'natural foliage',foliage,'other differences',errors,flush=True)
    assert sum(y==0 for x,y,z in view.b)==184**2
    assert not errors
    paths(cx,cy,cz,front,caches)
    view.view = (27,41)
    return view


def plate(style,view,cx,cy,cz):
    img = axon.render(view,14)
    img.thumbnail((2540,1740),Image.Resampling.LANCZOS)
    page = Image.new('RGB',(2700,2120),'#f2f0e7')
    draw = ImageDraw.Draw(page)
    ink = '#1c332e'
    sand = style=='desert'
    accent = '#a34e2c' if sand else '#36694f'
    def text(x,y,s,size,color=ink,font='msyhbd.ttc',anchor='lt'):
        draw.text((x,y),s,fill=color,font=ImageFont.truetype('C:/Windows/Fonts/'+font,size),anchor=anchor)
    text(92,66,'07   /   '+('沙漠废弃基地' if sand else '平原废弃基地'),73)
    text(2602,71,'DRAGON RISE     /     OVERWORLD     +     1.20.1',36,accent,'consolab.ttf','rt')
    text(2602,120,'SEED  0      X  '+str(cx)+'      Y  '+str(cy)+'      Z  '+str(cz),30,ink,'consola.ttf','rt')
    draw.line((92,194,2608,194),fill=ink,width=3)
    page.paste(img,((2700-img.width)//2,212+(1730-img.height)//2),img)
    draw.line((92,1960,2608,1960),fill=ink,width=3)
    text(92,2005,'/drcity base '+style,40,accent,'consolab.ttf')
    text(2608,2005,'自然生成布局  /  轴测复原     ·     营区 184 × 184 格     ·     主门朝前',35,ink,'msyh.ttc','rt')
    page.save(ART/(style+'.png'))
    page.thumbnail((1080,848),Image.Resampling.LANCZOS)
    page.save(Path('build/abandoned_base')/(style+'_proof.png'))


def map_sheet(found):
    """North-up field guide. The layer facing the sky comes from the region files."""
    page = Image.new('RGB',(1932,1288),'#f2f0e7')
    pen = ImageDraw.Draw(page)
    ink = '#1c332e'
    def label(x,y,s,sz,color=ink,font='msyhbd.ttc',anchor='lt'):
        pen.text((x,y),s,font=ImageFont.truetype('C:/Windows/Fonts/'+font,sz),fill=color,anchor=anchor)
    label(68,43,'07 号基地   /   搜寻撤离记录',52)
    label(1864,56,'DRAGON RISE     /     SEED  0     /     NORTH  ↑',29,ink,'consolab.ttf','rt')
    pen.line((68,127,1864,127),ink,3)
    for col,(style,x,y,z) in enumerate(found):
        cx,cy,cz = int(x),int(y),int(z)
        left = 68+932*col
        top = 224
        desert = style=='desert'
        accent = '#97452b' if desert else '#345e4d'
        label(left,158,'沙漠基地' if desert else '平原基地',36,accent)
        label(left+864,167,f'X {x}    Y {y}    Z {z}',27,ink,'consola.ttf','rt')
        reader.chunk.cache_clear()
        height = np.zeros((216,216))
        rgb = np.zeros((216,216,3))
        for j in range(216):
            for i in range(216):
                for h in range(cy+36,cy-48,-1):
                    name = reader.block(cx-108+i,h,cz-108+j)
                    if name in ('air','cave_air','void_air','grass','fern','dead_bush','tall_grass'): continue
                    height[j,i] = h
                    rgb[j,i] = axon.RGB.get(name,(64,99,48) if name.endswith('leaves') else (141,142,114))
                    break
        dy,dx = np.gradient(height)
        shade = np.clip(1+.08*dx+.13*dy,.53,1.28)
        for n in range(1,18):
            shadow = height[:-n,:-n]-height[n:,n:] > n*1.3
            shade[n:,n:][shadow] = np.minimum(shade[n:,n:][shadow],.73)
        img = Image.fromarray(np.clip(rgb*shade[:,:,None],0,255).astype('uint8'))
        page.paste(img.resize((864,864),Image.Resampling.NEAREST),(left,top))
        names = dict(barracks='营房',signals='通信站',depot='军需仓库',command='指挥掩体',
                     range='靶场',utility='水塔' if desert else '锅炉房',fuel='油库',
                     hangar='机库',workshop='维修站',clinic='野战医院',roads='门岗')
        for piece in starts(style,cx,cz):
            role = str(piece['Module']).split('/')[1]
            x0,_,z0,x1,_,z1 = map(int,piece['BB'])
            i,j = (x0+x1+1)//2-cx,(z0+z1+1)//2-cz
            if role=='roads':
                i,j = 0,71
                for _ in range(ROT.index(str(piece['Turn']))): i,j = -j,i
            u,v = left+(108+i)*4,top+(108+j)*4+57
            text = names[role]
            w = 13*len(text)+14
            mission = role in ('barracks','signals','depot')
            pen.rounded_rectangle((u-w,v-21,u+w,v+21),5,'#ffce71' if mission else ink)
            label(u,v-1,text,25,ink if mission else '#fffdf5',anchor='mm')
        label(left,1129,'/drcity base '+style,30,accent,'consolab.ttf')
    pen.line((68,1192,1864,1192),ink,2)
    label(68,1221,'从门岗的交接便条开始。黄色标记为任务区，寻找木桶上方的灯笼。',25,ink,'msyh.ttc')
    label(1864,1221,'主世界实测   /   每图 216 × 216 格   /   上北下南',25,ink,'msyh.ttc','rt')
    page.save(ART/'map.png')
    page.thumbnail((1200,800),Image.Resampling.LANCZOS)
    page.save(Path('build/abandoned_base/map_proof.png'))


if __name__=='__main__':
    folder = Path(sys.argv[1])
    reader.ROOT = folder/'world'
    log = folder.with_suffix('.log').read_text(encoding='utf8',errors='replace')
    found = re.findall(r'BASE_FOUND (\w+) BlockPos\{x=(-?\d+), y=(-?\d+), z=(-?\d+)\}',log)
    assert len(found)==2,found
    ART.mkdir(parents=True,exist_ok=True)
    if '--render' in sys.argv: map_sheet(found)
    for style,*coords in found:
        xyz = list(map(int,coords))
        view = audit(style,*xyz)
        if '--render' in sys.argv: plate(style,view,*xyz)
