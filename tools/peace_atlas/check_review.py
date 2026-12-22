"""Finish the review-only package, with no runtime files."""
from camps import *
from PIL import Image
import json,zipfile
from pypdf import PdfReader
def check_ring(grid):
    r=grid.r
    gates=wall_openings(r)
    openings=[{(x+i,z) for i in range(-4,5)} for x,z in gates]
    plots=list(instances(r))
    assert len({(x,z) for n,x,z,*_ in plots if n==12})==6
    assert len([n for n,*_ in plots if n==1])==2
    assert len([p for p in grid.points if p[0].endswith('观察室')])==6
    for x,z in grid.boundary:
        assert all((x,j,z) in grid.b for j in range(2,6)),(r,'wall',x,z)
    # Flood from inside the gate on an infinite-air assumption outside the
    # diorama. Include diagonal moves to catch tiny openings at stepped corners.
    moves=[(i,j) for i in (-1,0,1) for j in (-1,0,1) if (i,j)!=(0,0)]
    free={(x,z) for x in range(grid.w) for z in range(grid.d)
          if (x,2,z) not in grid.b and (x,3,z) not in grid.b}
    def flood(openCells,start,neighbors):
        seen={start};stack=[start]
        assert start in openCells
        while stack:
            x,z=stack.pop()
            for dx,dz in neighbors:
                nxt=x+dx,z+dz
                if nxt in openCells and nxt not in seen:seen.add(nxt);stack.append(nxt)
        return seen
    front,back=gates
    interior=(front[0],front[1]-10)
    inside=flood(free-openings[0]-openings[1],interior,moves)
    assert not any(x in (0,grid.w-1) or z in (0,grid.d-1) for x,z in inside),(r,'wall gap')
    for i,(x,z) in enumerate(gates):
        exitpos=(x,grid.d-1 if i==0 else 0)
        assert exitpos in flood(free-openings[1-i],interior,moves),(r,'blocked exit',i)
        for xx,zz in openings[i]:
            for j in range(2,7):assert (xx,j,zz) not in grid.b,(r,'gate clearance',xx,zz,j)
    # Check a continuous surface route with a five-block-wide footprint.
    road={(x,z) for x in range(grid.w) for z in range(grid.d) if grid.trunk.getpixel((x,z))
          and (x,1,z) in grid.b and all((x,j,z) not in grid.b for j in range(2,6))}
    centers={(x,z) for x,z in road if all((x+i,z+j) in road
             for i in range(-2,3) for j in range(-2,3) if 0<=z+j<grid.d)}
    assert (back[0],0) in flood(centers,(front[0],grid.d-1),DIR.values()),(r,'route')
    assert not any('rail' in state(m)[0] for m in grid.b.values())
    print(r,'continuous walls',len(grid.boundary),'cells, two independent gates, six towers, clear road')
def run(geometry_only=False):
    stats=json.loads((TEMP/'buildings.json').read_text(encoding='utf8'))
    camps=json.loads((TEMP/'sites.json').read_text(encoding='utf8'))
    assert len(stats)==39 and len(camps)==3
    assert all(s['reachable']>0 and s['points'] for s in stats+camps)
    for r in REGIONS:
        mask={}
        grid=base(r)
        check_ring(grid)
        for n,x,z,turn,tag in instances(r):
            w,d=SIZES[n-1]
            a=make(r,n)
            for i in range(x,x+w):
                for k in range(z,z+d):
                    assert (i,k) not in mask,(r,n,mask.get((i,k)))
                    mask[i,k]=n
            saved=next(s for s in stats if s['id']==a.id)
            assert saved['dims']==[w,d,a.h-2]
            assert [list(p) for p in a.points]==saved['points']
            for (i,y,k),material in a.b.items():
                if y<=1:continue
                xx,zz=locate(a,x,z,turn,i,k)
                assert state(material)[0]==state(grid.b.get((xx,y,zz),AIR))[0],(r,n,i,y,k,material)
        print(r,len(grid.points),'checks',len(mask),'plot cells')
    if geometry_only:return
    file=OUT/'Peacekeeping_Review.pdf'
    pages=PdfReader(file)
    assert len(pages.pages)==23
    text=''.join(p.extract_text() for p in pages.pages)
    assert '公路转运厅' in text and not any(s in text for s in ('铁路','货线','铁轨','轨道','旧站台'))
    sheets=sorted((OUT/'sheets').glob('*.png'))
    assert len(sheets)==23
    for i,f in enumerate(sheets,1):
        assert f.name.startswith(f'{i:02}_')
        with Image.open(f) as im:
            assert im.size==(2400,1650)
            im.verify()
    target=OUT/'Peacekeeping_Sheets.zip'
    with zipfile.ZipFile(target,'w',compression=zipfile.ZIP_STORED) as dz:
        for f in sheets:dz.write(f,f.name)
    with zipfile.ZipFile(target) as dz:
        assert dz.testzip() is None and len(dz.namelist())==23
    print('PDF',file.stat().st_size,'PNG archive',target.stat().st_size)
if __name__=='__main__':run()
