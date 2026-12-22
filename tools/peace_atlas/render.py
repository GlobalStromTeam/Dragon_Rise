"""Plot review models, without writing to the game directories."""
from camps import *
import sys,json,io
from contextlib import redirect_stdout
import export as ex
from concurrent.futures import ProcessPoolExecutor
from PIL import Image
def inspect(a):
    reg=json.loads((ex.WORK/'generated/reports/blocks.json').read_text(encoding='utf8'))
    ex.native_palette(a,reg)
    missed={state(v)[0] for v in a.b.values()}-axon.RGB.keys()
    assert not missed,missed
    log=io.StringIO()
    try:
        with redirect_stdout(log):count=ex.walk(a)
    except AssertionError:
        print(log.getvalue(),flush=True)
        raise
    return count
def output(a,scale=34):
    count=inspect(a)
    view=a
    if a.id=='E13':
        view=deepcopy(a)
        view.b={(a.w-1-i,j,a.d-1-k):v for (i,j,k),v in a.b.items()}
        view.view=(28,40)
    image=axon.render(view,scale)
    image.save(TEMP/(a.id+'.png'),compress_level=3)
    print(a.id,a.cn,len(a.b),len(a.points),'checks',count,'walkable',flush=True)
    return dict(id=a.id,dims=[a.w,a.d,a.h-2],points=a.points,reachable=count,solids=len(a.b))
def detail(k):
    r,n=k
    a=finish(ground(make(r,n)))
    return output(a,35)
def camp(r):
    a=base(r)
    return output(a,19)
def opened(k):
    r,n=k
    a=finish(ground(make(r,n)))
    a.view=(19,53)
    def visible(i,j,k,m):
        if j<3:return True
        if n==13 and r=='E' and k<8:return j<=6
        if n==3 and i>=21:return j<=7 and k>=8
        if n==8 and 6<=i<=10 and 9<=k<=17:return j<=6
        if n==10 and i>=13:return j<=6
        if n==9 and i<=11:return j<=4
        if n==13 and r=='M' and (i in (10,21) and k==16):return j<=4
        if m.startswith(('acacia_leaves','acacia_log')):return False
        if n==2 and i in (20,21) and 7<=k<=11:return j<=6
        if n==2 and k>=19 and i<=9:return j<3
        if j>4:return False
        if any((k==w and x<=i<=u) or (i==u and z<=k<=w) for x,z,u,w in a.rooms):return False
        if r=='A' and n==13 and k>=16:return False
        return True
    a.b={p:m for p,m in a.b.items() if visible(*p,m)}
    axon.render(a,36).save(TEMP/(a.id+'-open.png'),compress_level=4)
    return a.id
if __name__=='__main__':
    cases=[(r,n) for n in range(1,14) for r in REGIONS]
    with ProcessPoolExecutor(max_workers=3) as pool:
        if 'detail' in sys.argv:
            checks=list(pool.map(detail,cases))
            (TEMP/'buildings.json').write_text(json.dumps(checks,ensure_ascii=False),encoding='utf8')
        if 'sites' in sys.argv:
            checks=list(pool.map(camp,REGIONS))
            (TEMP/'sites.json').write_text(json.dumps(checks,ensure_ascii=False),encoding='utf8')
        if 'open' in sys.argv:
            print(list(pool.map(opened,[(r,n) for r in REGIONS for n in CUTS[r]])))
