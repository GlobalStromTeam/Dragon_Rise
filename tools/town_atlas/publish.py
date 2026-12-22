"""Validate both 1.20.1 formats. Assemble a fully connected 5 x 5 road demonstration."""
from towns import *
import export as ex
import json,zipfile,csv,sys
from package import validate
from collections import Counter
from contextlib import redirect_stdout
from io import StringIO
def ring():
    # (cell x, cell z, template number, clockwise quarter turns)
    yield 1,1,1,0
    for x,z,t in [(0,0,0),(4,0,1),(4,4,2),(0,4,3)]:yield x,z,4,t
    for i in (1,2,3):
        n=5 if i==2 else 3
        for x,z,t in [(i,0,0),(4,i,1),(i,4,2),(0,i,3)]:yield x,z,n,t if n==5 else (t+1)%2
def rotate(x,z,dim,t):
    for _ in range(t):x,z=dim-1-z,x
    return x,z
def verify_ring(batch):
    a=new(batch[0].r,99,'ring','环路',75,'S')
    a.b.clear()
    a.anchor=[(37,2,67)]
    lines=[]
    for tx,tz,n,t in ring():
        obj=batch[n-1]
        def at(x,z):
            i,k=rotate(x,z,obj.w,t)
            return i+tx*15,k+tz*15
        ox,oz=at(0,0)
        rot=['none','clockwise_90','180','counterclockwise_90'][t]
        lines.append(f'place template drtown:{obj.id} ~{ox} ~ ~{oz} {rot}')
        for (x,y,z),v in obj.b.items():
            i,k=at(x,z)
            assert (i,y,k) not in a.b
            a.put(i,y,k,v)
        for x,y,z in obj.anchor:
            i,k=at(x,z)
            a.points.append((obj.num,i,y,k))
        for label,x,y,z in obj.points:
            i,k=at(x,z)
            a.points.append((label,i,y,k))
    assert sum(y==1 for x,y,z in a.b)==75*75
    (TEMP/(a.r.lower()+'_ring.tsv')).write_text(''.join(f'{x} {y} {z} minecraft:{state(v)[0]}\n' for (x,y,z),v in sorted(a.b.items())),encoding='utf8')
    with redirect_stdout(StringIO()):ex.walk(a)
    print(a.r,'ring connected',len(a.points),'checks')
    return '\n'.join(lines)+'\n'
def check(a):
    rec=validate(a)
    rec['template']='drtown:'+a.id
    rec['style']=data[a.r][2]
    rec['ports']=a.dirs if int(a.num[1:])<9 else ''
    rec['floorsAndEntrances']=a.checks
    if rec['ports']:
        for d in a.dirs:
            c=a.w//2
            dx,dz=ports[d]
            for j in range(-4,5):
                x,z=c+c*dx+dz*j,c+c*dz+dx*j
                assert all((x,y,z) not in a.b for y in (2,3)),(a.id,x,z)
                core,edge={'M':(SS,'packed_mud'),'E':('stone_bricks',TR),'A':(G,'gravel')}[a.r]
                assert a.b[x,1,z]==(core if abs(j)<=3 else edge),(a.id,x,z)
    tmp=deepcopy(a)
    tmp.points.extend(tmp.checks)
    rec['walkable']=ex.walk(tmp)
    return rec
def main():
    ex.OUT=OUT
    TEMP.mkdir(exist_ok=True,parents=True)
    for directory in ['nbt','litematic','plates']:(OUT/directory).mkdir(exist_ok=True,parents=True)
    allsites=atlas()
    records=[check(a) for a in allsites]
    rings={allsites[n].r.lower():verify_ring(allsites[n:n+12]) for n in (0,12,24)}
    reg=json.loads((ex.WORK/'generated/reports/blocks.json').read_text(encoding='utf8'))
    for a in allsites:
        if len(sys.argv)>1 and a.num not in sys.argv[1:]:continue
        ex.write(a,reg)
        ex.verify(a,reg)
    with zipfile.ZipFile(OUT/PACK,'w',zipfile.ZIP_DEFLATED) as z:
        z.writestr('pack.mcmeta',json.dumps({'pack':{'pack_format':15,'description':'Dragon Rise | Three Towns • 1.20.1'}}))
        for a in allsites:z.write(OUT/'nbt'/(a.id+'.nbt'),'data/drtown/structures/'+a.id+'.nbt')
        for r,s in rings.items():z.writestr('data/drtown/functions/'+r+'_ring.mcfunction',s)
    (OUT/'towns.json').write_text(json.dumps(records,ensure_ascii=False,indent=2),encoding='utf8')
    with (OUT/'materials.csv').open('w',encoding='utf-8-sig',newline='') as f:
        w=csv.writer(f)
        w.writerow(['样板','名称','方块 ID','数量'])
        for a in allsites:
            for k,n in Counter(state(m)[0] for m in a.b.values()).most_common():w.writerow([a.id,a.cn,'minecraft:'+k,n])
    with (OUT/'templates.csv').open('w',encoding='utf-8-sig',newline='') as f:
        w=csv.writer(f)
        w.writerow(['编号','名称','风格','X','Y','Z','路口','非空气方块','放置指令'])
        for a,rec in zip(allsites,records):w.writerow([a.num,a.cn,rec['style'],a.w,a.h,a.d,rec['ports'],len(a.b),'/place template drtown:'+a.id+' ~ ~-2 ~'])
    print('ALL OK',len(allsites),sum(a.w*a.h*a.d for a in allsites))
if __name__=='__main__':main()
