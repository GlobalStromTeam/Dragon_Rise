"""Generate the shared palette, editable kit, example layouts and Bedrock geometry."""
from pathlib import Path
import sys, json
from copy import deepcopy
import numpy as np
from surface import pack
from parts import parts
import layouts

ROOT=Path(__file__).resolve().parents[2]/'art'/'vehicle_interior'
sys.path.insert(0,str(ROOT))
from assemble import blank, group, uid, write, read, build

def single(part,rects):
    name=part['name']
    bb=blank(name)
    color='ADESTB'.index(part['code'][0])
    nodes={'':group(bb,bb['outliner'],name,color=color,opened=True)}
    for tag,(p,r) in part['joints'].items():
        nodes[tag]=group(bb,nodes[''],name+'_'+tag,p,r,color)
    for n,src in enumerate(part['items']):
        e=deepcopy(src)
        e.update(uuid=uid(name+'/'+str(n)),color=color,export=True,visibility=True,autouv=0)
        nodes[e.pop('joint')].append(e['uuid'])
        if e['type']=='cube':
            e['box_uv']=False
            e['faces']={d:dict(uv=rects[k],texture=0) for d,k in e['faces'].items()}
        else:
            for f in e['faces'].values():
                f['texture']=0
                u,v,U,V=rects[f.pop('key')]
                f['uv']={i:[round(u+(U-u)*a,5),round(v+(V-v)*b,5)]
                         for i,(a,b) in zip(f['vertices'],f.pop('st'))}
        bb['elements'].append(e)
    return bb

def geo(bb):
    groups={g['uuid']:g for g in bb['groups']}
    elems={e['uuid']:e for e in bb['elements']}
    bones=[]
    def pos(p):return [-p[0],p[1],p[2]]
    def rot(r):return [-r[0],-r[1],r[2]]
    def section(node,parent=None):
        g=groups[node['uuid']]
        bone=dict(name=g['name'],pivot=pos(g['origin']))
        bones.append(bone)
        if parent:bone['parent']=parent
        if any(g['rotation']):bone['rotation']=rot(g['rotation'])
        for child in node['children']:
            if isinstance(child,dict):
                section(child,g['name'])
                continue
            e=elems[child]
            if e['type']=='cube':
                a,b=e['from'],e['to']
                cube=dict(origin=[-b[0],a[1],a[2]],size=[round(y-x,6) for x,y in zip(a,b)],uv={})
                if any(e['rotation']):
                    cube.update(pivot=pos(e['origin']),rotation=rot(e['rotation']))
                for k,f in e['faces'].items():
                    u,v,U,V=f['uv']
                    if k in ('up','down'):u,v,U,V=U,V,u,v
                    cube['uv'][k]=dict(uv=[u,v],uv_size=[U-u,V-v])
                bone.setdefault('cubes',[]).append(cube)
                continue
            assert not any(e['rotation'])
            pm=bone.setdefault('poly_mesh',dict(normalized_uvs=True,positions=[],normals=[],uvs=[],polys=[]))
            idx={}
            for k,v in e['vertices'].items():
                idx[k]=len(pm['positions'])
                pm['positions'].append(pos([round(x+y,6) for x,y in zip(e['origin'],v)]))
            for f in e['faces'].values():
                face=[]
                ids=f['vertices']
                a,b,c=[np.array(e['vertices'][i]) for i in ids[:3]]
                n=np.cross(b-a,c-a)
                norm=pos((n/np.linalg.norm(n)).round(7).tolist())
                for i in ids:
                    u,v=f['uv'][i]
                    face.append([idx[i],len(pm['normals']),len(pm['uvs'])])
                    pm['uvs'].append([round(u/512,9),round(1-v/512,9)])
                pm['normals'].append(norm)
                pm['polys'].append(face)
    for node in bb['outliner']:section(node)
    w,h,y=bb['visible_box']
    desc=dict(identifier='geometry.'+bb['model_identifier'],texture_width=512,texture_height=512,
        visible_bounds_width=w,visible_bounds_height=h,visible_bounds_offset=[0,y,0])
    return {'format_version':'1.12.0','minecraft:geometry':[dict(description=desc,bones=bones)]}

def save(bb,folder=''):
    name=bb['name']
    path=ROOT/folder/(name+'.bbmodel')
    write(path,bb)
    if folder!='':
        write(ROOT/'geo'/(name+'.geo.json'),geo(read(path)))
    print(name,len(bb['elements'])) if folder!='parts' else None

def main():
    rects=pack(ROOT/'interior.png')
    catalog=[]
    for n,(k,p) in enumerate(parts.items()):
        bb=single(p,rects)
        save(bb,'parts')
        if not catalog or catalog[-1]['group'][-1]!=k[0]:
            catalog.append(layouts.block('section_'+k[0]))
        x=(n%8-3.5)*28
        z=(n//8-2.5)*38
        if k[0]=='T':x=(int(k[1:])-1)%5*50-100;z=145+(int(k[1:])-1)//5*46
        if k[0]=='B':x=int(k[1:])*36-108;z=-137
        layouts.put(catalog[-1],k,x,0,z)
    chart=build(catalog,'interior_library')
    chart['visible_box']=[30,8,1]
    save(chart)
    for name,func in [('apc',layouts.cabin),('basket',layouts.basket),('radio_bay',layouts.bay),('breeches',layouts.breeches)]:
        layout=func()
        (ROOT/'layouts').mkdir(exist_ok=True)
        path=ROOT/'layouts'/(name+'.json')
        path.write_text(json.dumps(layout,indent=1,ensure_ascii=False),encoding='utf-8')
        save(build(read(path),name),'examples')

if __name__=='__main__':main()
