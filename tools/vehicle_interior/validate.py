"""Verify saved authoring files and exports, alpha materials and non-destructive append."""
from base64 import b64decode
from collections import Counter
from io import BytesIO
from pathlib import Path
from PIL import Image
import numpy as np
from build import ROOT, geo, read, build, parts
from assemble import walk
from render import polygons
from inspect_fit import bounds

def pixels(bb):
    return np.array(Image.open(BytesIO(b64decode(bb['textures'][0]['source'].split(',')[1]))).convert('RGBA'))

def validate_tree(bb):
    items=bb['elements']
    groups=bb['groups']
    order=list(walk(bb['outliner']))
    ids=[g['uuid'] for g in groups+items]
    assert len(ids)==len(set(ids))
    assert len({g['name'] for g in groups})==len(groups)
    assert Counter(n['uuid'] for n in order)==Counter(g['uuid'] for g in groups)
    assert Counter(e for n in order for e in n['children'] if isinstance(e,str))==Counter(e['uuid'] for e in items)
    for e in items:
        if e['type']=='cube':
            assert all(x<y for x,y in zip(e['from'],e['to']))
            assert len(e['faces'])==6
        else:
            edges=Counter()
            for f in e['faces'].values():
                vs=f['vertices']
                assert set(vs)==set(f['uv'])
                edges.update(zip(vs,vs[1:]+vs[:1]))
            assert all(count==1 and edges[(b,a)]==1 for (a,b),count in edges.items()),e['name']
        for f in e['faces'].values():
            assert f['texture']==0
            raw=f['uv']
            uv=np.array(list(raw.values()) if isinstance(raw,dict) else raw).reshape(-1,2)
            assert (uv>=0).all() and (uv<=[bb['resolution']['width'],bb['resolution']['height']]).all()
            assert (np.ptp(uv,axis=0)>0).all()

def main():
    texture=np.array(Image.open(ROOT/'interior.png'))
    assert texture.shape==(512,512,4)
    assert set(np.unique(texture[:,:,3]))=={0,255}
    singles=sorted((ROOT/'parts').glob('*.bbmodel'))
    examples=sorted((ROOT/'examples').glob('*.bbmodel'))
    assert len(singles)==len(parts)==55 and len(examples)==4
    assert len(list((ROOT/'geo').glob('*.geo.json')))==len(singles)+len(examples)
    library=read(ROOT/'interior_library.bbmodel')
    assert np.array_equal(texture,pixels(library))
    validate_tree(library)
    total=0
    for path in singles+examples:
        bb=read(path)
        assert np.array_equal(texture,pixels(bb))
        validate_tree(bb)
        if path in singles:
            total+=len(bb['elements'])
        else:
            layout=read(ROOT/'layouts'/(path.stem+'.json'))
            assert bb==build(layout,path.stem)
        target=read(ROOT/'geo'/(path.stem+'.geo.json'))
        assert target==geo(bb),path.name
        ps=np.array([q for q,uv,n in polygons(path.stem)])
        assert np.isfinite(ps).all()
        assert (np.linalg.norm(np.cross(ps[:,1]-ps[:,0],ps[:,2]-ps[:,0]),axis=1)>.00001).all()
        lo,hi=bounds(bb)
        assert np.all(ps.min((0,1))>=lo-.001) and np.all(ps.max((0,1))<=hi+.001)
        if path.name.startswith(('a01','a02','a03','a04','b0')):
            assert all(e['type']=='cube' for e in bb['elements'])
        if path.name.startswith('a0') and path.name[:3] in ('a01','a02','a03','a04'):
            assert not any(any(w in e['name'] for w in ('strap','belt','buckle')) for e in bb['elements'])
        if path.name.startswith(('e04','e05','t04','s05','b03')):
            holes=[]
            for e in bb['elements']:
                for f in e['faces'].values():
                    u,v,U,V=f['uv']
                    alpha=texture[v:V,u:U,3]
                    if alpha.min()==0 and alpha.max()==255:holes.append(e['name'])
            assert holes,path.name
            print(path.stem,'cutout:',sorted(set(holes)))
    assert total==len(library['elements'])
    print('Verified',len(singles),'parts,',len(examples),'layouts and library,',total,'elements')
    for host,parent,example in [('cm34/CM34.bbmodel','turret','basket'),('zsl92/zsl92.bbmodel','body','radio_bay')]:
        src=ROOT.parent/host
        if not src.exists():continue
        before=read(src)
        after=build(read(ROOT/'layouts'/(example+'.json')),'test',src,parent)
        original=pixels(before)
        merged=pixels(after)
        h,w,_=original.shape
        assert np.array_equal(merged[:h],original)
        assert np.array_equal(merged[h:,:512],texture)
        assert before['elements']==after['elements'][:len(before['elements'])]
        assert before['groups']==after['groups'][:len(before['groups'])]
        parid=next(g['uuid'] for g in before['groups'] if g['name']==parent)
        dest=next(n for n in walk(after['outliner']) if n['uuid']==parid)
        example_ids={b['uuid'] for b in after['groups'][len(before['groups']):]}
        assert any(isinstance(c,dict) and c['uuid'] in example_ids for c in dest['children'])
        for e in after['elements'][len(before['elements']):]:
            for face in e['faces'].values():
                uv=face['uv']
                v=np.array(list(uv.values()) if isinstance(uv,dict) else uv).reshape(-1,2)
                assert (v[:,1]>=h).all() and (v[:,1]<=h+512).all()
        assert read(src)==before
        print('Verified',host,parent,example,'original mesh/cube data, UVs and pixels intact',w,h,'->',w,h+512)
if __name__=='__main__':main()
