"""Reopen the exported Bedrock geometry and render it in Blockbench model space."""
from pathlib import Path
from math import sin,cos,radians
import json,sys
import numpy as np
from PIL import Image,ImageFont,ImageDraw

root=Path(__file__).resolve().parents[2]/'art'/'vehicle_interior'
tmp=root.parents[1]/'build'/'cabin_ref'
atlas=np.array(Image.open(root/'interior.png').convert('RGBA'))
faceids=dict(south=(7,6,5,4),north=(2,3,0,1),up=(3,2,6,7),down=(4,5,1,0),
             east=(6,2,1,5),west=(3,7,4,0))
corners=np.array([[0,0,0],[1,0,0],[1,1,0],[0,1,0],[0,0,1],[1,0,1],[1,1,1],[0,1,1]])
flip=np.array([-1,1,1])

def matrix(o,rot):
    x,y,z=map(radians,rot)
    a,b,c=cos(x),cos(y),cos(z)
    A,B,C=sin(x),sin(y),sin(z)
    m=np.eye(4)
    m[:3,:3]=[[b*c,c*B*A-a*C,c*B*a+A*C],[b*C,C*B*A+a*c,C*B*a-c*A],[-B,b*A,b*a]]
    m[:3,3]=o-m[:3,:3]@o
    return m

def transform(obj):
    return matrix(flip*obj.get('pivot',[0,0,0]),np.array(obj.get('rotation',[0,0,0]))*[-1,-1,1])

def polygons(name,hide=()):
    bones=json.loads((root/'geo'/(name+'.geo.json')).read_text())['minecraft:geometry'][0]['bones']
    matrices={None:np.eye(4)}
    for b in bones:
        par=b.get('parent')
        if par not in matrices or b['name'].startswith(tuple(hide)):continue
        m=matrices[b['name']]=matrices[par]@transform(b)
        for c in b.get('cubes',[]):
            mat=m@transform(c)
            p=flip*c['origin']-np.array(c['size'])*[1,0,0]+corners*c['size']
            p=p@mat[:3,:3].T+mat[:3,3]
            for side,f in c['uv'].items():
                a,v=f['uv']
                w,h=f['uv_size']
                if side in ('up','down'):a,v,w,h=a+w,v+h,-w,-h
                yield p[list(faceids[side])],[[a,v],[a+w,v],[a+w,v+h],[a,v+h]],b['name']
        pm=b.get('poly_mesh')
        if pm:
            pts=(np.array(pm['positions'])*flip)@m[:3,:3].T+m[:3,3]
            uv=np.array(pm['uvs'])*[512,-512]+[0,512]
            for face in pm['polys']:
                face=face[::-1]
                yield pts[[q[0] for q in face]],uv[[q[2] for q in face]],b['name']

def render(name,yaw,pitch,W,H,hide=(),aa=1,ao=True):
    return rasterize(list(polygons(name,hide)),atlas,yaw,pitch,W,H,aa,ao)

def rasterize(polys,atlas,yaw,pitch,W,H,aa=1,ao=True):
    w,h=W*aa,H*aa
    # Orbit the camera around the model.
    rot=matrix([0,0,0],[pitch,0,0])[:3,:3]@matrix([0,0,0],[0,-yaw,0])[:3,:3]
    points=np.stack([f[0] for f in polys])@rot.T
    lo=points.min((0,1))
    hi=points.max((0,1))
    k=min(w/(hi[0]-lo[0]),h/(hi[1]-lo[1]))*.965
    points=(points-(hi+lo)/2)*[k,-k,k]+[w/2,h/2,0]
    normals=np.cross(points[:,1]-points[:,0],points[:,2]-points[:,0])
    normals=normals/np.linalg.norm(normals,axis=1)[:,None]
    depth=np.full((h,w),-1e6,np.float32)
    buf=np.zeros((h,w,4),np.uint8)
    uvs=np.array([f[1] for f in polys])
    for i in np.argsort(-points[:,:,2].mean(axis=1)):
        n=normals[i]
        if n[2]<.0005:continue
        light=.77+.18*n[2]-.21*n[1]+.124*n[0]
        for ids in ([0,1,2],[0,2,3]):
            vs=points[i,ids]
            x,y,z=vs.T
            x0=max(0,int(x.min()))
            y0=max(0,int(y.min()))
            x1=min(w,int(x.max())+1)
            y1=min(h,int(y.max())+1)
            if x0>=x1 or y0>=y1:continue
            region=depth[y0:y1,x0:x1]
            if region.min()>z.max()+.0001:continue
            sx=np.arange(x0,x1)+.5-x[0]
            sy=np.arange(y0,y1)[:,None]+.5-y[0]
            a=x[1]-x[0];b=y[1]-y[0];c=x[2]-x[0];d=y[2]-y[0];det=a*d-b*c
            if abs(det)<1.e-7:continue
            B=(sx*d-sy*c)/det
            C=(sy*a-sx*b)/det
            Z=z[0]+B*(z[1]-z[0])+C*(z[2]-z[0])
            mask=(B>=-1e-6)&(C>=-1e-6)&(B+C<=1.000001)&(Z>region)
            if not mask.any():continue
            uv=uvs[i,ids]
            U=uv[0]+B[mask,None]*(uv[1]-uv[0])+C[mask,None]*(uv[2]-uv[0])
            u,v=U.astype(int).T
            sample=atlas[v,u]
            opaque=sample[:,3]>127
            if not opaque.all():
                mask[mask]=opaque
                sample=sample[opaque]
            region[mask]=Z[mask]
            tgt=buf[y0:y1,x0:x1]
            tgt[mask,:3]=np.clip(sample[:,:3]*light,0,255).astype('uint8')
            tgt[mask,3]=255
    if ao:
        # Subtle contact shading, applied to this offline view only.
        oc=np.zeros_like(depth)
        for r in sorted(set([2,max(3,int(k*.35)),max(4,int(k*.88))])):
            for x,y in ((r,0),(0,r),(r,r),(r,-r)):
                a=np.roll(depth,(x,y),(0,1))-depth
                b=np.roll(depth,(-x,-y),(0,1))-depth
                oc+=np.clip((a+b)/(r*2),0,1)*np.clip(1-(abs(a)+abs(b))/(k*9+r),0,1)
        buf[:,:,:3]=(buf[:,:,:3]*(1-np.minimum(oc*.045,.32))[:,:,None]).astype('uint8')
    im=Image.fromarray(buf)
    if aa>1:im=im.resize((W,H),Image.Resampling.LANCZOS)
    return im

def test():
    for name,a,e,w,h,hide in [('basket',27,32,840,670,()),('apc',-58,41,1070,720,('apc_starboard','apc_overhead')),
                            ('radio_bay',23,16,720,550,()),('apc',9,27,800,800,())]:
        im=render(name,a,e,w,h,hide)
        bg=Image.new('RGB',im.size,'#dddeda')
        bg.paste(im,(0,0),im)
        bg.save(tmp/f'{name}{a}.png')
        print(name,a,flush=True)

if __name__=='__main__':test()
