import numpy as np
from collections import Counter
from abrams import ART, ASSET, read, walk, offsetuv, deepcopy, Image
from abrams_views import faces
from inspect_fit import solids
from validate import validate_tree,pixels

def overlaps(bb,outer=False):
    gs={g['uuid']:g for g in bb['groups']}
    items={e['uuid']:e for e in bb['elements']}
    zones={g['uuid'] for g in read(ART/'cabin.bbmodel')['groups']}
    def tree(n,key='',name=''):
        if isinstance(n,str):
            e=items[n]
            if not e.get('visibility',True):e['name']=None;return
            e['name']=(key,name,e['name'])
            return
        g=gs[n['uuid']]
        if n['uuid'] not in zones:key='outside'
        elif key=='outside':key=''
        if len(g['name'])==1:g['name']='gun'
        for child in n['children']:tree(child,key or g['name'],name or g['name'])
    for n in bb['outliner']:tree(n)
    data=[q for q in solids(bb) if q[1] is not None]
    keys,labels,R,p,r=zip(*data)
    R,p,r=map(np.array,(R,p,r))
    half=(np.abs(R)@r[:,:,None])[:,:,0]
    hits={}
    for i,k in enumerate(keys):
        for j in np.where((abs(p[:i]-p[i])<half[:i]+half[i]-.04).all(1))[0]:
            if labels[j][0]==labels[i][0]:continue
            if outer and 'outside' not in (labels[i][0],labels[j][0]):continue
            # Ring meshes have a real octagonal opening. Ignore parts fully inside it.
            def through_hole(a,b):
                if keys[a]!='t01_race' or labels[a][2] not in ('ring gear','flange','ball race'):return False
                x,z=np.abs(p[b,[0,2]]-[0,-15])+half[b,[0,2]]
                return max(x,z,(x+z)/np.sqrt(2))<15.13
            if through_hole(i,j) or through_hole(j,i):continue
            axes=np.vstack((R[i].T,R[j].T,np.cross(R[i].T[:,None],R[j].T).reshape(-1,3)))
            axes=axes[np.linalg.norm(axes,axis=1)>.0001]
            axes/=np.linalg.norm(axes,axis=1)[:,None]
            depth=np.min(abs(axes@R[i])@r[i]+abs(axes@R[j])@r[j]-abs(axes@(p[i]-p[j])))
            pair=(labels[j][0],labels[i][0])
            if depth>hits.get(pair,(.18,))[0]:
                hits[pair]=(round(float(depth),3),labels[j][0],keys[j],labels[j][2],labels[i][0],keys[i],labels[i][2])
    for hit in sorted(hits.values(),reverse=True):print(*hit)

def check():
    bb=read(ART/'cabin.bbmodel')
    validate_tree(bb)
    tex=pixels(bb)
    assert np.array_equal(tex,Image.open(ART/'cabin.png'))
    assert set(np.unique(tex[:,:,3]))=={0,255}
    geom=read(ART/'cabin.geo.json')['minecraft:geometry'][0]
    assert geom['description']['texture_width']==tex.shape[1]
    assert geom['description']['texture_height']==tex.shape[0]
    assert len(geom['bones'])==len(bb['groups'])
    for b in geom['bones']:
        uv=np.array(b.get('poly_mesh',{}).get('uvs',[]))
        if uv.size:assert uv.min()>=0 and uv.max()<=1
    print('Cabin',len(bb['elements']),'elements,',len(bb['groups']),'groups')
    embedded=deepcopy(bb['elements'])
    for e in embedded:offsetuv(e,0,1024)
    orig=Image.open(ASSET/'textures/entity/m1a2sepv2green.png').convert('RGBA')
    for name in ['M1A2_SEPv2','M1A2_cutaway']:
        src=read(ART/(name+'.bbmodel'))
        tex2=pixels(src)
        assert np.array_equal(tex2,Image.open(ART/'M1A2_SEPv2.png'))
        assert np.array_equal(tex2[:1024],orig) and np.array_equal(tex2[1024:],tex)
        for saved,expected in zip(src['elements'][-len(embedded):],embedded):
            assert dict(saved,visibility=True)==dict(expected,visibility=True)
        groups=src['groups']
        order=list(walk(src['outliner']))
        ids=[q['uuid'] for q in groups+src['elements']]
        assert len(ids)==len(set(ids)) and len({g['name'] for g in groups})==len(groups)
        assert Counter(n['uuid'] for n in order)==Counter(g['uuid'] for g in groups)
        assert Counter(q for n in order for q in n['children'] if isinstance(q,str))==Counter(e['uuid'] for e in src['elements'])
        names={g['uuid']:g['name'] for g in groups}
        parent={names[q['uuid']]:names[n['uuid']] for n in order for q in n['children'] if isinstance(q,dict)}
        for n in bb['outliner']:
            k=names[n['uuid']]
            assert parent[k]==('1' if k=='breech' else 'main' if k.startswith('pilot_') else 'turret')
        quads=list(faces(src))
        assert np.isfinite(np.stack([p for p,u,k in quads])).all()
        uv=np.stack([u for p,u,k in quads])
        assert uv.min()>=0 and (uv<=[1024,1536]).all()
        print(name,len(src['elements']),'elements,',len(quads),'visible textured quads')
        overlaps(src,True)
    overlaps(bb)
if __name__=='__main__':check()
