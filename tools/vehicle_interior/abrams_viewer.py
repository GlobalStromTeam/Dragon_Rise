"""Produce a self-contained WebGL inspection copy of the saved Blockbench scenes."""
from base64 import b64encode
from pathlib import Path
import json
import numpy as np
from abrams_views import load,faces,cams,turret,pilot,ART

def payload(bb,show=None):
    polys=list(faces(bb,show))
    xyz=np.stack([p for p,_,_ in polys])
    uv=np.stack([u for _,u,_ in polys])
    if show:uv[:,:,1]+=1024
    normal=np.cross(xyz[:,2]-xyz[:,0],xyz[:,1]-xyz[:,0])
    normal/=np.linalg.norm(normal,axis=1)[:,None]
    data=np.concatenate([xyz,uv/np.array([1024,1536]),np.repeat(normal[:,None],4,axis=1)],2)
    assert np.isfinite(data).all()
    return b64encode(data.astype('<f4').tobytes()).decode()

def export():
    full=load('M1A2_SEPv2')[0]
    cab=load('cabin')[0]
    data={'full':payload(full),'cut':payload(load('M1A2_cutaway')[0]),
        'basket':payload(cab,[n for n in turret if n!='bustle_doors']),
        'driver':payload(cab,pilot[:-1])}
    out=Path(__file__).with_name('abrams_viewer.html').read_text(encoding='utf-8-sig')
    out=out.replace('/*DATA*/',json.dumps(data)).replace('/*POV*/',json.dumps(cams))
    out=out.replace('/*ATLAS*/',full['textures'][0]['source'])
    (ART/'M1A2_3D.html').write_text(out,encoding='utf8')

if __name__=='__main__':export()
