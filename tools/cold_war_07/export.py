"""Run from repo root with nbtlib, numpy and the 1.20.1 data generator report."""
from pathlib import Path
from collections import deque
import json, zipfile, gzip, io
import numpy as np
from nbtlib import Compound as Tag, Int, Long, String, List, LongArray, File, load
from structures import *

OUT=Path('art/cold_war_07')
WORK=Path('build/cw_atlas')
VER=3465
STAMP=1797782400000
PACK='DR_07_Java_1.20.1.zip'

def walk(a):
    def passable(x,y,z):
        block=a.b.get((x,y,z),AIR)
        return block in [AIR,'grass','fern'] or block.endswith('_carpet')
    def floor(x,y,z):
        return (x,y,z) in a.b and not passable(x,y,z) and not a.b[x,y,z].startswith(('iron_bars','dark_oak_fence','chain','lightning_rod'))
    start=a.anchor[0]
    q=deque([start])
    seen={start:0}
    while q:
        x,y,z=q.popleft()
        for dx,dz in DIR.values():
            i,k=x+dx,z+dz
            for j in [y,y+1,y-1]:
                pos=i,j,k
                if pos in seen or not floor(i,j-1,k): continue
                if not all(passable(i,t,k) for t in range(j,max(y,j)+2)): continue
                if j>y and not passable(x,y+2,z): continue
                if j>y and '_stairs' not in a.b[i,j-1,k]: continue
                seen[pos]=seen[x,y,z]+1
                q.append(pos)
    points=[(name,(x,y,z)) for name,x,y,z in a.points]+[('exit',p) for p in a.anchor[1:]]
    print(a.id,[(name,seen.get(p,'BLOCKED')) for name,p in points])
    for name,(x,y,z) in points:
        if (x,y,z) not in seen:
            print(name, x,y,z, [a.b.get((x,t,z),AIR) for t in range(y-1,y+2)])
    assert all(p in seen for _,p in points),a.id
    return len(seen)

def native_palette(a,reg):
    pal=[]
    for m in [AIR]+sorted(set(a.b.values())):
        name,props=state(m)
        name='minecraft:'+name
        options=reg[name]['states']
        values=next(s for s in options if s.get('default')).get('properties',{}).copy()
        values.update(props)
        assert any(s.get('properties',{})==values for s in options),m
        b=Tag(Name=String(name))
        if values: b['Properties']=Tag({k:String(v) for k,v in values.items()})
        pal.append(b)
    return List[Tag](pal)

def xyz(x,y,z):
    return Tag(x=Int(x),y=Int(y),z=Int(z))

def ints(*nums):
    return List[Int](nums)

def data(root):
    buf=io.BytesIO()
    File(root).write(buf)
    return gzip.compress(buf.getvalue(),compresslevel=6,mtime=0)

def packed(indices,bits):
    longs=[0]*((len(indices)*bits+63)//64)
    for i,v in enumerate(indices):
        j,k=divmod(i*bits,64)
        longs[j]|=(v<<k)&((1<<64)-1)
        if k+bits>64: longs[j+1]|=v>>(64-k)
    return LongArray(np.array(longs,dtype=np.uint64).view(np.int64))

def write(a,reg):
    idx={v:i for i,v in enumerate([AIR]+sorted(set(a.b.values())))}
    palette=native_palette(a,reg)
    blocks=List[Tag]()
    tiles=List[Tag]()
    indices=[]
    w,h,d=a.w,a.h,a.d
    for y in range(h):
        for z in range(d):
            for x in range(w):
                m=a.b.get((x,y,z),AIR)
                i=idx[m]
                indices.append(i)
                block=Tag(pos=ints(x,y,z),state=Int(i))
                if m.startswith(('barrel','blast_furnace')):
                    tile=Tag(id=String('minecraft:'+state(m)[0]),Items=List[Tag]())
                    block['nbt']=tile
                    tiles.append(Tag({**tile,**xyz(x,y,z)}))
                blocks.append(block)
    template=Tag(DataVersion=Int(VER),size=ints(w,h,d),blocks=blocks,palette=palette,entities=List[Tag]())
    (OUT/'nbt'/f'{a.id}.nbt').write_bytes(data(template))
    size=xyz(w,h,d)
    region=Tag(Position=xyz(0,0,0),Size=size,BlockStatePalette=palette,
               BlockStates=packed(indices,max(2,(len(palette)-1).bit_length())),TileEntities=tiles,
               Entities=List[Tag](),PendingBlockTicks=List[Tag](),PendingFluidTicks=List[Tag]())
    meta=Tag(Name=String(a.num+' '+a.cn),Author=String('Dragon Rise'),Description=String(a.brief),
             RegionCount=Int(1),TotalVolume=Int(w*h*d),TotalBlocks=Int(len(a.b)),EnclosingSize=size,
             TimeCreated=Long(STAMP),TimeModified=Long(STAMP))
    lite=Tag(Version=Int(6),SubVersion=Int(1),MinecraftDataVersion=Int(VER),Metadata=meta,Regions=Tag({a.id:region}))
    (OUT/'litematic'/f'{a.id}.litematic').write_bytes(data(lite))
    return len(palette)

def verify(a,reg):
    import litemapy
    model=load(OUT/'nbt'/f'{a.id}.nbt')
    assert list(model['size'])==[a.w,a.h,a.d] and model['DataVersion']==VER
    region=litemapy.Schematic.load(str(OUT/'litematic'/f'{a.id}.litematic')).regions[a.id]
    palette=native_palette(a,reg)
    assert model['palette']==palette
    lookup={k:i for i,k in enumerate([AIR]+sorted(set(a.b.values())))}
    seen=set()
    for entry in model['blocks']:
        pos=tuple(map(int,entry['pos']))
        assert pos not in seen
        seen.add(pos)
        n=lookup[a.b.get(pos,AIR)]
        assert n==entry['state'] and region[pos].to_nbt()==palette[n],(a.id,pos,entry['state'],region[pos],palette[n])
    assert len(seen)==a.w*a.h*a.d
    assert len(region.tile_entities)==sum('nbt' in e for e in model['blocks'])
    print('NBT + Litematica match',a.id,len(seen),'cells',len(palette),'states',len(region.tile_entities),'block entities')

def build():
    reg=json.loads((WORK/'generated/reports/blocks.json').read_text(encoding='utf8'))
    all_sites=sites()
    for obj in all_sites: walk(obj)
    for path in ['nbt','litematic','plates']: (OUT/path).mkdir(parents=True,exist_ok=True)
    with zipfile.ZipFile(OUT/PACK,'w',compression=zipfile.ZIP_DEFLATED) as z:
        z.writestr('pack.mcmeta',json.dumps({'pack':{'pack_format':15,'description':'Dragon Rise | 07 • Cold War • Java 1.20.1'}}))
        for a in all_sites:
            write(a,reg)
            verify(a,reg)
            z.write(OUT/'nbt'/f'{a.id}.nbt',f'data/dr07/structures/{a.id}.nbt')

if __name__=='__main__': build()
