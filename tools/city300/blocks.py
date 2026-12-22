"""Build three different twenty-district town plans on a 300 by 256 metre grid."""
from cities import *
import export as ex
import json, random, gzip, io
from functools import lru_cache
from nbtlib import Compound,ByteArray,Int,File
import numpy as np
from contextlib import redirect_stdout
OUT=Path('art/city300')
WORK=Path('build/city300')
WIDTH,LENGTH=300,256
# Residential courts, civic centres and industrial land use are distributed differently.
PLAN={
'M': ['terrace','row','school','terrace','mills',
      'caravan','old','bazaar','clinic','housing',
      'row','mall','garden','sports','row',
      'mills','housing','terrace','row','caravan'],
'E': ['mills','terrace','clinic','row','school',
      'housing','garden','old','terrace','row',
      'row','sports','mall','housing','terrace',
      'caravan','row','terrace','mills','row'],
'A': ['sports','school','row','mills','terrace',
      'clinic','terrace','mall','caravan','housing',
      'row','old','bazaar','row','mills',
      'housing','garden','row','terrace','row']}
NAMES={'terrace':'花园住宅','row':'沿街住宅','school':'学校与球场','mills':'工业区','old':'老街中心','bazaar':'集市',
       'garden':'市民公园','clinic':'医院街区','housing':'公寓区','sports':'体育场','mall':'商业中心','caravan':'客运广场','yard':'厂房与货场'}
HOUSING=('row','terrace','housing')
CORNERS=(0,4,15,19)
RIM=(0,1,2,3,4,9,14,19,18,17,16,15,10,5)
def plan(r,rng):
    # Keep civic buildings intact. Move factories and the shallower residential
    # blocks around the perimeter, with staggered loading yards at two corners.
    items=PLAN[r].copy()
    kinds=[items[n] for n in RIM]
    corners=list(CORNERS)
    rng.shuffle(corners)
    for n in corners:
        k=rng.choice([s for s in kinds if s in HOUSING])
        kinds.remove(k)
        items[n]=k
    rng.shuffle(kinds)
    for n in RIM:
        if n not in CORNERS:items[n]=kinds.pop()
    for n in corners[:2]:items[n]='yard'
    return items
def origin(n):return 21+n%5*53,23+n//5*55
def land(r,idx,kind):
    a=new(r,idx+30,'land',NAMES[kind],45)
    a.rng.seed(2300*ord(r)+idx)
    a.checks=[]
    return a
def street(a,x,z,u,w,wide=False):
    b=a.box
    b(x,1,z,u,1,w,{'E':'stone_bricks','M':SS,'A':'packed_mud'}[a.r])
    if wide:
        b(x,1,z+1,u,1,w-1,G)
        for i in range(x+1,u-1,6):b(i,1,(z+w)//2,i+2,1,(z+w)//2,W)
def house(a,x,z,u,w,side,style,n=1):
    if a.r=='M':
        mud(a,x,z,u,w,[WT,SS,SB,SS,WT][style%5],n,side,style,style%3==0 and n<=2)
    elif a.r=='E':gable(a,x,z,u,w,[BR,WT,BR,RT,WT][style%5],n,side,style)
    else:fascia(a,x,z,u,w,[SS,WT,W,C][style%4],[CY,RT,M,'yellow_terracotta','light_blue_concrete'][style%5],
         [patina,metal,rust,metal][style%4],side,n,style)
def plant(a,x,z,h):
    x=max(4,min(40,x))
    z=max(4,min(40,z))
    if a.r=='M':palm(a,x,z,h)
    else:tree(a,x,z,h,a.r=='A')
def copy_site(a,base,rect,x,z):
    x1,z1,x2,z2=rect
    dx,dz=x-x1,z-z1
    for (i,j,k),v in base.b.items():
        if x1<=i<=x2 and z1<=k<=z2 and j>=1:a.put(i+dx,j,k+dz,v)
    for i,k,u,w in base.rooms:
        if x1<=i<=x2 and z1<=k<=z2:a.rooms.append((i+dx,k+dz,u+dx,w+dz))
    for name,i,j,k in base.checks+base.points:
        if x1<=i<=x2 and z1<=k<=z2:a.checks.append((name,i+dx,j,k+dz))
@lru_cache(None)
def source(r,func):
    a=Site('raw','', '',96,80,'','',3,44)
    a.r=r
    a.rooms=[]
    a.checks=[]
    a.ground(SA if r=='M' else GR)
    func(a)
    return a
def insert(a,func,rect,x,z):copy_site(a,source(a.r,func),rect,x,z)
def homes(a,idx,typ,rng):
    # Trim complete parcels, including their redundant driveways. Both sides of
    # a corner can recede, leaving an L-shaped or stepped residential fringe.
    vacant=set()
    for outer,edge in [(idx%5==0,[0,3,6]),(idx%5==4,[2,5,8]),(idx<5,[0,1,2]),(idx>=15,[6,7,8])]:
        if not outer:continue
        if idx in CORNERS:
            corner=(6 if idx>=15 else 0)+(2 if idx%5==4 else 0)
            if edge[-1]==corner:edge.reverse()
            count=rng.choice((2,2,3))
        else:
            if rng.randrange(2):edge.reverse()
            count=rng.choice((0,1,2,3))
        vacant.update(edge[:count])
    # Stagger front and rear walls without narrowing the through-streets.
    for x in [13,28]:street(a,x,0,x+2,44)
    for z in [11,27]:street(a,0,z,44,z+5,typ=='row')
    gap=(idx*5+1)%9
    for j in range(3):
        for i in range(3):
            k=j*3+i
            if k in vacant:continue
            x=1+i*15
            z=1+j*16
            if typ=='terrace' and k==gap:
                basin(a,x+5,z+5,SS if a.r=='M' else 'stone_bricks')
                plant(a,x+2,z+4,9)
                plant(a,x+9,z+6,10)
                bench(a,x+4,z+8)
                continue
            s=a.rng.randrange(18)
            side='S' if j==0 or j==1 and (idx+i)%2==0 else 'N'
            n=1+int((s+idx+k)%4<2)
            if typ=='housing':n=2+int((s+k)%3!=0)
            if typ=='row' and k%2==1 and a.r=='E':
                # Two narrow-front houses on one parcel.
                house(a,x,z,x+5,z+9,side,s,n)
                house(a,x+6,z,x+11,z+9,side,s+1,1)
            else:
                l=a.rng.randrange(2)
                house(a,x+l,z,x+10+(1-l),z+9,side,s,n)
    def empty(x,z):
        return (int(z>=13)+int(z>=31))*3+min(2,x//15) in vacant
    for x in (13,30):
        for z in (11,32):
            if not empty(x,z):light(a,x,z)
    for x,z in [(14,5),(29,22),(14,38)]:
        if not empty(x,z):plant(a,x,z,10+idx%3)
    a.open_ground=empty

def yard(a,idx,rng):
    # One sawtooth-roof workshop, a separate depot and an apron. The open
    # corner stays native terrain, without cutting the building at the seam.
    west,north=idx%5==0,idx<5
    px=rng.randrange(15,24) if west else rng.randrange(1,10)
    pz=rng.randrange(11,19) if north else rng.randrange(4,10)
    lane=pz-4
    x0,x1=(px-1,44) if west else (0,px+20)
    a.box(x0,1,lane,x1,1,pz+1,P)
    insert(a,works,(76,53,95,78),px,pz)
    dock=px-11 if west else px+21
    depotZ=pz+rng.randrange(8,15)
    a.box(dock,1,depotZ-4,dock+9,1,depotZ+9,'gravel')
    room(a,dock+1,depotZ,dock+8,depotZ+8,BR if a.r=='E' else C,1,'N',idx)
    a.box(dock,7,depotZ-1,dock+9,7,depotZ+9,DS)
    a.crates(dock+1,2,depotZ-3,2,2,2)
    a.crates(px+14,2,lane+1,4,2,2)
    light(a,px+1,lane)
    curb=px+16 if west else px+2
    if north:a.box(curb,1,pz+26,curb+2,1,44,'gravel')
    else:a.box(curb,1,0,curb+2,1,lane,'gravel')
    a.open_ground=lambda i,k:not (x0<=i<=x1 and lane<=k<pz+2 or
        px<=i<px+20 and pz<=k<pz+26 or dock<=i<=dock+9 and depotZ-4<=k<=depotZ+9 or
        curb<=i<=curb+2 and (k>=pz+26 if north else k<=lane))
def hospital(a):
    b,p=a.box,a.put
    m,t,paint,_,_,slab=SCHEMES[a.r]
    room(a,2,2,26,17,m,3,'S',0)
    for y in [2,7,12]:
        for x in [5,8,11,17,20,23]:
            for z in (5,11):
                b(x,y,z,x+1,y,z+2,W)
                b(x,y+1,z,x+1,y+1,z+2,'cyan_carpet')
                b(x,y+1,z,x+1,y+1,z,'white_carpet')
            b(x,y+1,17,x+1,y+2,17,GL)
            p(x,y+4,9,L)
        b(2,y+4,17,26,y+4,17,t)
    b(11,6,18,17,6,20,slab)
    for x in (11,17):b(x,2,20,x,5,20,t)
    b(12,8,17,16,12,17,W)
    b(14,8,17,14,12,17,'lime_concrete')
    b(12,10,17,16,10,17,'lime_concrete')
    a.wall(2,17,2,26,17,17,slab)
    for x in (5,19):b(x,17,5,x+3,18,8,P)
    a.checks.append(('住院大厅',14,2,15))
def central(a,idx,kind):
    for z in [19]:street(a,0,z,44,z+6,True)
    street(a,21,0,23,44)
    if kind=='school':
        insert(a,school,(45,1,66,17),1,1)
        insert(a,court,(46,28,65,42),24,2)
        for x in [1,12,24,35]:
            house(a,x,30,x+8,41,'N',idx+x,1+(x%2))
        for x in (10,22,33):plant(a,x,28,9)
    elif kind=='clinic':
        hospital(a)
        house(a,30,2,42,14,'S',idx,2)
        parking(a,2,27,4,True)
        for x in (22,33):house(a,x,30,x+9,41,'N',x,2)
        plant(a,29,17,10)
    elif kind=='mall':
        insert(a,mall,(76,1,95,17),1,1)
        insert(a,mall,(76,1,95,17),24,1)
        parking(a,3,27,4,True)
        parking(a,26,27,4,True)
        for x in (6,15,29,38):car(a,x-2,27,RT if x%2 else W) if x in (15,38) else None
        for z in (6,16,30,41):light(a,22,z)
    elif kind=='mills':
        for x in [1,24]:insert(a,works,(76,53,95,78),x,18)
        street(a,0,11,44,17,True)
        for x in (1,13,25,35):
            house(a,x,1,x+8,10,'S',x+idx,1)
        for x in (11,22,33):light(a,x,11)
    elif kind=='sports':
        insert(a,pitch,(27,53,66,79),2,17)
        insert(a,court,(46,28,65,42),1,1)
        parking(a,25,2,4,False)
        street(a,22,13,44,16)
    elif kind=='garden':
        for x in (2,33):
            for z in [2,29]:house(a,x,z,x+9,z+12,'S' if z==2 else 'N',idx+x+z,1)
        # Reflecting ponds enclosed by retaining walls, spanned by a promenade.
        for z in [6,27]:
            a.box(14,1,z,30,1,z+11,'water')
            a.wall(13,1,z-1,31,1,z+12,TR)
            a.box(21,1,z,23,1,z+11,PL)
            for x in (13,31):light(a,x,z+6)
        for x in (5,15,29,39):
            for z in (17,27):plant(a,x,z,9)
        for x in (16,26):bench(a,x,18)
    else:
        for i in [1,12,24,35]:
            house(a,i,2,i+8,13,'S',idx+i,2 if i%2 else 1)
        for x in [3,11,28,36]:shop(a,x,15,[RD,CY,'yellow_wool','green_wool'][(x//5)%4],x%4)
        if kind=='caravan':
            for x in [1,10,28,36]:shelter(a,x,27)
            parking(a,4,32,3,False)
            parking(a,28,32,3,False)
            plant(a,22,34,10)
        else:
            for x in (1,12,24,35):house(a,x,33,x+8,42,'N',x,1)
            for x in (3,11,27,35):shop(a,x,27,'yellow_terracotta' if x%3 else RD,1)
        for x in (2,40):light(a,x,19)

def avenues(a,rng):
    xs,zs=(69,122,175,228),(72,127,182)
    # One winding gravel lane per side. Other streets stop at a different depth
    # by the last occupied parcels instead of connecting to a perimeter ring.
    for vertical,axes,cross,last in ((True,xs,zs,LENGTH),(False,zs,xs,WIDTH)):
        roads=[rng.choice(axes),rng.choice(axes)]
        for axis in axes:
            along=lambda i,d:(axis+d,i) if vertical else (i,axis+d)
            stops=[rng.randrange(28,48),last-rng.randrange(28,46)]
            for i in range(stops[0],stops[1]+1):
                near=min(abs(i-k) for k in cross)
                for d in range(-4,5):
                    if abs(d)>near:continue
                    x,z=along(i,d)
                    m=G
                    if abs(d)==4:m={'M':SS,'E':BR,'A':'packed_mud'}[a.r]
                    elif abs(d)==3:m=P
                    elif near in (6,7) and abs(d) in (0,2):m=W
                    elif d==0 and near>7 and i%7<3:m=Y if a.r=='A' else W
                    a.put(x,1,z,m)
            for end in (0,1):
                if roads[end]!=axis:continue
                sign=1 if end else -1
                bend=rng.choice((-1,1))
                limit=(last-6-stops[end] if end else stops[end]-6)
                for n in range(1,limit+1):
                    shift=bend*int(6*max(0,(n-limit*.55)/(limit*.45))**1.45)
                    for d in range(-2,3):
                        if abs(d)==2 and n>limit*.65:continue
                        x,z=along(stops[end]+sign*n,d+shift)
                        a.put(x,1,z,'gravel' if n>limit*.36 else G)
    for x in xs:
        for z in zs:
            for dx,dz in [(-3,-3),(3,3)]:light(a,x+dx,z+dz)
def build(r,variant=0):
    slug,cn,tag,en,bio,desc=INFO[r]
    rng=random.Random(1729*ord(r)+variant)
    if variant:slug+='_'+str(variant)
    a=Site(slug,cn,en,WIDTH,LENGTH,tag,desc,2,127)
    a.r=r
    a.num=r+'300'
    a.rooms=[]
    a.index=[]
    a.points=[]
    a.anchor=[(122,2,127),(69,2,72),(228,2,182),(175,2,72)]
    a.view=(24,44)
    avenues(a,rng)
    for n,kind in enumerate(plan(r,rng)):
        x,z=origin(n)
        if kind=='old':
            s={'M':oasis,'A':market,'E':gables}[r](roads(r)[0])
        else:
            s=land(r,n,kind)
            if kind in HOUSING:homes(s,n,kind,rng)
            elif kind=='yard':yard(s,n,rng)
            else:central(s,n,kind)
            s=finish(s)
        omit=getattr(s,'open_ground',lambda i,k:False)
        covered={(i,k) for i,j,k in s.b if j>1}
        for (i,j,k),v in s.b.items():
            if j==0:continue
            if j==1 and (i,k) not in covered and omit(i,k):continue
            if j==1:v={'stone':S,'diorite':TR,'andesite':P,'granite':'polished_granite'}.get(v,v)
            a.put(x+i,j,z+k,v)
        a.rooms.extend((i+x,k+z,u+x,w+z) for i,k,u,w in s.rooms)
        a.points.extend((str(n)+' '+title,i+x,j,k+z) for title,i,j,k in s.checks+s.points)
        a.index.append(dict(id=n+1,kind=kind,label=NAMES[kind],x=x,z=z,buildings=len(s.rooms)))
    a.fix_connections()
    return a
def resources():
    for r in 'MEA':
        name=INFO[r][0]
        structure=dict(type='drcity:city',layout=name,biomes='#drcity:has_structure/'+name,
                       step='top_layer_modification',terrain_adaptation='none',spawn_overrides={})
        (RES/'worldgen/structure'/(name+'.json')).write_text(json.dumps(structure,indent=2)+'\n',encoding='utf8')
        lines=['data modify storage drcity:sites ok set value 0b',
          'execute as @s[type=minecraft:player] at @s if dimension minecraft:overworld if loaded ~-160 ~ ~-144 if loaded ~160 ~ ~144 if loaded ~-160 ~ ~144 if loaded ~160 ~ ~-144 store success storage drcity:sites ok byte 1 run place structure drcity:'+name+' ~ ~ ~',
          f'execute if data storage drcity:sites {{ok:1b}} run data modify storage drcity:sites {name} set from entity @s Pos',
          'execute if data storage drcity:sites {ok:1b} run tellraw @s {"text":"已放置整座城市，已记录站位。","color":"green"}',
          'execute unless data storage drcity:sites {ok:1b} run tellraw @s {"text":"请在主世界开阔平地试放，并确保周边 11 个区块已加载。","color":"red"}']
        (RES/'functions/place'/(name+'.mcfunction')).write_text('\n'.join(lines)+'\n',encoding='utf8')
    # Dry-land screening removes most candidates even in the correct biome.
    f=RES/'worldgen/structure_set/towns.json'
    obj=json.loads(f.read_text(encoding='utf8'))
    obj['placement'].update(spacing=80,separation=56,frequency=.65)
    obj['placement']['exclusion_zone']['chunk_count']=10
    f.write_text(json.dumps(obj,indent=2)+'\n',encoding='utf8')
def write(a,reg):
    blocks=[AIR]+sorted(set(a.b.values()))
    keys={v:i for i,v in enumerate(blocks)}
    assert len(blocks)<256
    states=ex.native_palette(a,reg)
    h=a.h-1
    cubes=np.zeros((256,300,h),np.uint8)
    for (x,y,z),v in a.b.items():
        cubes[z,x,y-1]=keys[v]
    # Chamfer distance to the actual built footprint, including paths. Preserve
    # the open corners and grade only a narrow, rounded band outside each lot.
    dist=np.where(cubes.any(axis=2),0,48).astype('int16')
    for _ in range(16):
        arr=np.pad(dist,1,constant_values=48)
        for di,dj,cost in ((0,1,3),(1,0,3),(2,1,3),(1,2,3),(0,0,4),(2,0,4),(0,2,4),(2,2,4)):
            np.minimum(dist,arr[di:di+LENGTH,dj:dj+WIDTH]+cost,out=dist)
    fade=((dist+1)//3).astype('int8')
    data=Compound(Height=Int(h),Palette=states,Columns=ByteArray(cubes.reshape(-1).view(np.int8)),
                  Fade=ByteArray(fade.reshape(-1)))
    binary=ex.data(data)
    (RES/'layouts').mkdir(exist_ok=True,parents=True)
    path=RES/'layouts'/(a.id+'.nbt')
    path.write_bytes(binary)
    read=File.parse(io.BytesIO(gzip.decompress(binary)))
    assert read['Palette']==states and read['Columns'].tobytes()==cubes.tobytes()
    print(a.id,'buildings',len(a.rooms),'blocks',len(a.b),'height',h,'palette',len(blocks),'KB',len(binary)//1024)
    (OUT/(a.id+'.json')).write_text(json.dumps(dict(id=a.id,name=a.cn,size=[WIDTH,LENGTH],buildings=len(a.rooms),
        districts=a.index,access=a.points),ensure_ascii=False,indent=2),encoding='utf8')
def main():
    WORK.mkdir(exist_ok=True,parents=True)
    OUT.mkdir(exist_ok=True,parents=True)
    reg=json.loads((ex.WORK/'generated/reports/blocks.json').read_text(encoding='utf8'))
    for r,variant in [(r,v) for v in range(4) for r in 'MEA']:
        a=build(r,variant)
        write(a,reg)
        with (WORK/(a.id+'_walk.log')).open('w',encoding='utf8') as out,redirect_stdout(out):
            for i in range(WIDTH):
                for k in range(LENGTH):a.b.setdefault((i,1,k),SA if r=='M' else GR)
            ex.walk(a)
    resources()
if __name__=='__main__':main()
