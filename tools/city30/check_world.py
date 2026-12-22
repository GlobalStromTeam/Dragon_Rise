"""Read generated region files from the isolated Java 1.20.1 GameTest world."""
from release import *
from functools import lru_cache
from collections import Counter
import re,zlib,nbtlib,io
ROOT=max(WORK.glob('world-*/test/level.dat'),key=lambda p:p.stat().st_mtime,default=WORK/'level.dat').parent
@lru_cache(None)
def chunk(i,k):
    f=ROOT/'region'/f'r.{i//32}.{k//32}.mca'
    with f.open('rb') as stream:
        stream.seek(4*((i%32)+32*(k%32)))
        loc=int.from_bytes(stream.read(3),'big')*4096
        assert loc,(i,k)
        stream.seek(loc)
        size=int.from_bytes(stream.read(4),'big')
        assert stream.read(1)==b'\x02'
        data=nbtlib.File.parse(io.BytesIO(zlib.decompress(stream.read(size-1))))
    sects={}
    for s in data['sections']:
        info=s.get('block_states')
        if info is None:continue
        pal=[str(v['Name']).split(':')[1] for v in info['palette']]
        bits=max(4,(len(pal)-1).bit_length())
        sects[int(s['Y'])]=pal,bits,[int(q) for q in info.get('data',[])]
    return sects,str(data['Status'])
def block(x,y,z):
    s,_=chunk(x//16,z//16)
    if y//16 not in s:return 'air'
    pal,bits,cells=s[y//16]
    if len(pal)==1:return pal[0]
    i,j=divmod((y%16)*256+(z%16)*16+(x%16),64//bits)
    return pal[(cells[i]>>(bits*j))&((1<<bits)-1)]
def verify():
    log=(WORK/'natural.log').read_text(encoding='utf8')
    assert 'NATIVE_DONE' in log and 'ERROR' not in log
    checks=[]
    for a in cities():
        s=next(l for l in log.splitlines() if 'NATURAL drcity:'+a.id+' ' in l)
        x1,y1,z1,x2,y2,z2=map(int,re.findall(r'=(-?\d+)',s))
        rot=s.split()[-1]
        def xyz(x,y,z):
            q={'NONE':(x1+x,z1+z),'CLOCKWISE_180':(x2-x,z2-z),'CLOCKWISE_90':(x2-z,z1+x),'COUNTERCLOCKWISE_90':(x1+z,z2-x)}[rot]
            return q[0],y1+DEPTH+y,q[1]
        diff=Counter()
        chunks=Counter()
        for i in range(x1//16,x2//16+1):
            for k in range(z1//16,z2//16+1):
                chunks[chunk(i,k)[1]]+=1
        for pos,v in a.b.items():
            act=block(*xyz(*pos))
            exp=state(v)[0]
            if act!=exp:diff[exp+' -> '+act]+=1
        print(a.id,rot,len(a.b),chunks,sum(diff.values()),diff.most_common(15))
        pts=[]
        for label,x,y,z in a.points+a.checks:
            vals=[block(*xyz(x,j,z)) for j in [y-1,y,y+1]]
            if any(b not in ('grass','air','fern','cave_air') and not b.endswith('_carpet') for b in vals[1:]):print('obstructed',label,vals)
            pts.append([label,*xyz(x,y,z),*vals])
        checks.append(dict(city=a.id,rotation=rot,extent=[x1,y1,z1,x2,y2,z2],chunks=chunks,cells=len(a.b),differences=diff,points=pts))
    (WORK/'world_audit.json').write_text(json.dumps(checks,ensure_ascii=False,indent=2),encoding='utf8')
if __name__=='__main__':verify()
