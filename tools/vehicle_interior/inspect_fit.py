"""Report overlapping oriented element bounds between instances. Check mounts visually."""
import numpy as np
from render import root,matrix,corners
import json,sys

def solids(bb):
    nodes={g['uuid']:g for g in bb['groups']}
    items={e['uuid']:e for e in bb['elements']}
    def rec(node,parent,key=''):
        if isinstance(node,str):
            obj=items[node]
            m=parent@matrix(obj['origin'],obj['rotation'])
            if obj['type']=='cube':
                lo=np.array(obj['from'])
                hi=np.array(obj['to'])
            else:
                pts=np.array(list(obj['vertices'].values()))+obj['origin']
                lo,hi=pts.min(0),pts.max(0)
            yield key,obj['name'],m[:3,:3],(lo+hi)/2@m[:3,:3].T+m[:3,3],(hi-lo)/2
        else:
            g=nodes[node['uuid']]
            key=key or (g['name'] if g['name'][1].isdigit() else '')
            m=parent@matrix(g['origin'],g['rotation'])
            for child in node['children']:yield from rec(child,m,key)
    for n in bb['outliner']:yield from rec(n,np.eye(4))

def bounds(bb):
    data=list(solids(bb))
    keys,labels,R,p,r=zip(*data)
    R,p,r=map(np.array,(R,p,r))
    half=(np.abs(R)@r[:,:,None])[:,:,0]
    return (p-half).min(0),(p+half).max(0)

def check(name):
    data=list(solids(json.loads((root/'examples'/(name+'.bbmodel')).read_text())))
    keys,labels,R,p,r=zip(*data)
    R,p,r=map(np.array,(R,p,r))
    half=(np.abs(R)@r[:,:,None])[:,:,0]
    contacts={}
    for i,k in enumerate(keys):
        if k.startswith(('s01','s02','t02','t01')):continue
        for j in np.where((abs(p[:i]-p[i])<half[:i]+half[i]-.04).all(1))[0]:
            if keys[j]==k or keys[j].startswith(('s01','t02','t01')):continue
            axes=np.vstack((R[i].T,R[j].T,np.cross(R[i].T[:,None],R[j].T).reshape(-1,3)))
            axes=axes[np.linalg.norm(axes,axis=1)>.0001]
            axes/=np.linalg.norm(axes,axis=1)[:,None]
            depth=np.min(abs(axes@R[i])@r[i]+abs(axes@R[j])@r[j]-abs(axes@(p[i]-p[j])))
            pair=(keys[j][:3],k[:3])
            if depth>contacts.get(pair,(.075,))[0]:
                contacts[pair]=(round(float(depth),3),keys[j],labels[j],k,labels[i])
    for hit in sorted(contacts.values(),reverse=True):print(*hit)

if __name__=='__main__':
    for model in ['basket','apc','radio_bay']:check(model)
