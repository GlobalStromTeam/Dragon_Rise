"""Independent native-world checks for all 20 districts and the ungraded boundaries."""
from blocks import *
from nbtlib import File
import re,io,zlib,sys
from collections import Counter
import check_world as reader
from PIL import Image
from draw import axon
axon.RGB[I]=(205,209,198)
def ground(x,z,start):
    for y in range(start+47,start-55,-1):
        v=reader.block(x,y,z)
        if v in ('air','cave_air','grass','fern','tall_grass','dead_bush','snow','cactus','seagrass','vine','sugar_cane','bamboo','poppy','dandelion','short_grass','large_fern') or v.endswith(('_leaves','_log','_sapling','_tulip','_orchid','_flower','_mushroom','_bush')):continue
        return y
    raise ValueError((x,z))
def root(i,k):
    f=reader.ROOT/'region'/f'r.{i//32}.{k//32}.mca'
    with f.open('rb') as stream:
        stream.seek(4*((i%32)+32*(k%32)))
        stream.seek(int.from_bytes(stream.read(3),'big')*4096)
        size=int.from_bytes(stream.read(4),'big')
        assert stream.read(1)==b'\x02'
        return File.parse(io.BytesIO(zlib.decompress(stream.read(size-1))))
def area(name,x,z):
    i,k=(x+142)//16,(z+128)//16
    nbt=root(i,k)
    starts=nbt['structures']['starts']
    site=starts['drcity:'+name]['Children'][0]
    levels=list(map(int,site['Streets']))
    layout=str(site['City'])
    approaches=list(map(int,site['Approaches']))
    print('approach limits W E N S',approaches)
    print(layout,'heights',levels)
    data=File.parse(io.BytesIO(gzip.decompress((RES/'layouts'/(layout+'.nbt')).read_bytes())))
    pal=[str(p['Name']).split(':')[1] for p in data['Palette']]
    blocks=np.frombuffer(data['Columns'].tobytes(),dtype=np.uint8).reshape((256,300,-1))
    assert len(levels)==20
    diff=Counter()
    roads=0
    edges=[]
    def cell(dx,y,dz):return reader.block(x+dx,y,z+dz)
    def street(t,offset,stride,maxv):
        q=max(0,t-offset)
        return min(maxv,q//stride+max(0,q%stride-44)/(stride-44))
    def height(a,b):
        px=street(a,21,53,4)
        pz=street(b,23,55,3)
        l,j=min(3,int(px)),min(2,int(pz))
        u,v=px-l,pz-j
        m=l+j*5
        return int((1-v)*((1-u)*levels[m]+u*levels[m+1])+v*((1-u)*levels[m+5]+u*levels[m+6])+.5)
    count=flooded=0
    banks=[]
    fade=np.frombuffer(data['Fade'].tobytes(),dtype=np.uint8).reshape((256,300))
    for dx in range(21,278):
        for dz in range(23,233):
            y=height(dx,dz)
            if fade[dz,dx]==0:
                if pal[blocks[dz,dx,1]]!='water' and cell(dx,y+1,dz)=='water':flooded+=1
                for di,dj in [(0,-1),(0,1),(-1,0),(1,0)]:
                    if fade[dz+dj,dx+di]==1:
                        banks.append(ground(x+dx+di,z+dz+dj,y)-y)
            for h in np.flatnonzero(blocks[dz,dx]):
                expect=pal[blocks[dz,dx,h]]
                act=cell(dx,y+int(h),dz)
                count+=1
                if act!=expect:diff[(expect,act)]+=1
    for u in [69,122,175,228]:
        for v in [72,127,182]:
            roads+=any(cell(u,h,v)=='gray_concrete' for h in range(height(u,v)-4,height(u,v)+5))
    for u,v,di,dj in ([(2,q,-1,0) for q in range(4,252)]+[(296,q,1,0) for q in range(4,252)]+
                      [(q,4,0,-1) for q in range(2,297)]+[(q,251,0,1) for q in range(2,297)]):
        a=ground(x+u,z+v,height(u,v))
        b=ground(x+u+di,z+v+dj,height(u,v))
        edges.append(a-b)
    checks=json.loads((OUT/(layout+'.json')).read_text(encoding='utf8'))
    blocked=[]
    for label,u,y,v in checks['access']:
        for j in [y-1,y]:
            m=cell(u,height(u,v)+j,v)
            if m not in ('air','grass','fern','cave_air','tall_grass') and not m.endswith('_carpet'):
                blocked.append([label,u,y,v,m])
    print(name,'checked',count,'diff',sum(diff.values()),diff.most_common(12),'roads',roads,'edge',Counter(edges),'blocked',blocked[:6])
    print('water above occupied ground',flooded,'footprint transition',Counter(banks))
    assert roads==12
    return dict(name=name,layout=layout,boundsXZ=[x,z,x+299,z+255],heights=levels,roads=roads,blocks=count,changes=sum(diff.values()),
        approachLimits=approaches,unexpectedWater=flooded,footprintEdgePairs=len(banks),footprintWithinOne=sum(abs(v)<=1 for v in banks),
        testedPositions=len(checks['access']),obstructed=blocked,boundaryPairs=len(edges),withinOne=sum(abs(v)<=1 for v in edges),worst=max(map(abs,edges)),histogram=dict(sorted(Counter(edges).items())))
def run(n):
    reader.ROOT=WORK/('world'+n)/'world'
    audit=[]
    for name,x,z in re.findall(r'CITY_BOUNDS (\w+) (-?\d+) (-?\d+) 300 256',(WORK/('run'+n+'.log')).read_text(encoding='utf8',errors='replace')):
        reader.chunk.cache_clear()
        audit.append(area(name,int(x),int(z)))
    assert len(audit)==3
    (OUT/'generation.json').write_text(json.dumps(audit,ensure_ascii=False,indent=2),encoding='utf8')
    assert not any(q['obstructed'] or q['unexpectedWater'] or q['changes'] for q in audit)
if __name__=='__main__':run(sys.argv[1])
