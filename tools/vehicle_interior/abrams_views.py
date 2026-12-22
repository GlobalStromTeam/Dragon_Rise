"""Off-line cutaway proof views rendered from the saved editor projects."""
import numpy as np
from PIL import Image,ImageDraw,ImageFont
import math,sys
from abrams import ART,TEMP,O,read,corners,matrix
from render import rasterize,faceids
from validate import pixels

def faces(bb,show=None,hide=()):
    grp={g['uuid']:g for g in bb['groups']}
    el={e['uuid']:e for e in bb['elements']}
    def walk(obj,M,key):
        if isinstance(obj,str):
            e=el[obj]
            if not e.get('visibility',True):return
            mat=M@matrix(e['origin'],e.get('rotation',O))
            if e['type']=='cube':
                a,b=map(np.array,(e['from'],e['to']))
                f=e.get('inflate',0)
                p=(a-f+corners*(b-a+2*f))@mat[:3,:3].T+mat[:3,3]
                for side,face in e['faces'].items():
                    if face.get('texture') is None:continue
                    if np.any(a==b) and np.linalg.norm(np.cross(p[faceids[side][0]]-p[faceids[side][1]],p[faceids[side][1]]-p[faceids[side][2]]))<1e-7:continue
                    u,v,U,V=face['uv']
                    uv=np.roll(np.array([[u,v],[U,v],[U,V],[u,V]]),face.get('rotation',0)//90,axis=0)
                    yield p[list(faceids[side])],uv,key
            else:
                p={k:np.array(pt)@mat[:3,:3].T+mat[:3,3]+mat[:3,:3]@e['origin'] for k,pt in e['vertices'].items()}
                for f in e['faces'].values():
                    ids=f['vertices'][::-1]
                    yield np.array([p[k] for k in ids]),np.array([f['uv'][k] for k in ids]),key
        else:
            g=grp[obj['uuid']]
            name=g['name']
            if name in hide or not g.get('visibility',True):return
            m=M@matrix(g['origin'],g.get('rotation',O))
            for child in obj['children']:yield from walk(child,m,key or name)
    for top in bb['outliner']:
        if not show or grp[top['uuid']]['name'] in show:
            yield from walk(top,np.eye(4),None)

def load(name):
    bb=read(ART/(name+'.bbmodel'))
    return bb,pixels(bb)

def view(project,az,el,w,h,show=None,hide=(),aa=1,ao=True):
    bb,tex=project
    polys=list(faces(bb,show,hide))
    return rasterize(polys,tex,az,el,w,h,aa,ao)

def preview(project,name,a,e,hide=(),w=1000,h=730,show=None):
    im=view(project,a,e,w,h,show,hide)
    bg=Image.new('RGB',im.size,'#e0e1dc')
    bg.paste(im,(0,0),im)
    bg.save(TEMP/(name+'.png'))

pilot=['pilot_tub','pilot_seat','pilot_instruments','pilot_periscopes']
turret=['basket_floor','basket_posts','basket_grilles','breech','turret_lining','bustle_doors','gunner','commander','loader']
def inside():
    p=load('cabin')
    preview(p,'pilot',29,41,(),750,640,pilot)
    preview(p,'tower',-151,58,(),860,850,turret)
    preview(p,'tower2',20,41,(),800,750,[n for n in turret if n not in ('bustle_doors','basket_grilles')])
    preview(p,'plan',0,90,('overhead',),750,1300)

def pov(project,eye,look,fov,w=800,h=500,aa=1,hide=()):
    bb,tex=project
    eye=np.array(eye,float)
    forward=np.array(look)-eye
    forward/=np.linalg.norm(forward)
    right=np.cross(forward,[0,1,0]);right/=np.linalg.norm(right)
    up=np.cross(right,forward)
    basis=np.stack([right,-up,forward])
    W,H=w*aa,h*aa
    k=.5*W/math.tan(math.radians(fov/2))
    near=.45
    depth=np.zeros((H,W),dtype='float32')
    buf=np.full((H,W,3),[38,43,42],dtype='uint8')
    visible=[]
    for vertices,uv,key in faces(bb,hide=hide):
        pts=(vertices-eye)@basis.T
        if max(pts[:,2])<near:continue
        n=np.cross(pts[1]-pts[0],pts[2]-pts[0])
        if n@pts[0]<=0:continue
        n/=np.linalg.norm(n)
        if min(pts[:,2])<near:
            out=[]
            for i,p in enumerate(pts):
                q=pts[i-1]
                if (p[2]<near)!=(q[2]<near):
                    t=(near-q[2])/(p[2]-q[2])
                    out.append((q+t*(p-q),uv[i-1]+t*(uv[i]-uv[i-1])))
                if p[2]>=near:out.append((p,uv[i]))
            if len(out)<3: continue
            pts,uv=map(np.array,zip(*out))
        x=k*pts[:,:2]/pts[:,2:]+[W/2,H/2]
        if x[:,0].max()<0 or x[:,1].max()<0 or x[:,0].min()>W or x[:,1].min()>H:continue
        light=.85+.145*n[2]+.19*n[1]+.115*n[0]
        visible.append((np.mean(pts[:,2]),x,uv,1/pts[:,2],light))
    for _,pixels2,uv,Z,L in sorted(visible,key=lambda f:f[0]):
        for j in range(1,len(Z)-1):
            ids=[0,j,j+1]
            x,y=pixels2[ids].T
            x0=max(0,int(x.min()));x1=min(W,int(x.max()+1))
            y0=max(0,int(y.min()));y1=min(H,int(y.max()+1))
            if x1<=x0 or y1<=y0:continue
            tile=depth[y0:y1,x0:x1]
            if np.min(tile)>np.max(Z):continue
            ax=x[1]-x[0];ay=y[1]-y[0];bx=x[2]-x[0];by=y[2]-y[0]
            det=ax*by-bx*ay
            if abs(det)<1e-7:continue
            X=np.arange(x0,x1)+.5-x[0]
            Y=np.arange(y0,y1)[:,None]+.5-y[0]
            A=(X*by-Y*bx)/det
            B=(Y*ax-X*ay)/det
            z=(1-A-B)*Z[0]+A*Z[j]+B*Z[j+1]
            mask=(A>=-1e-6)&(B>=-1e-6)&(A+B<=1.000001)&(z>tile)
            if not mask.any():continue
            a=A[mask,None];b=B[mask,None]
            st=((1-a-b)*uv[0]*Z[0]+a*uv[j]*Z[j]+b*uv[j+1]*Z[j+1])/z[mask,None]
            u,v=st.astype(int).T
            px=tex[v.clip(0,len(tex)-1),u.clip(0,tex.shape[1]-1)]
            ok=px[:,3]>127
            mask[mask]=ok
            tile[mask]=z[mask]
            buf[y0:y1,x0:x1][mask]=np.clip(px[ok,:3]*L,0,255)
    oc=np.zeros_like(depth)
    for r in [3,9,24,48]:
        r=max(1,round(r*W/1420))
        for a,b in ((0,r),(r,0),(r,r),(r,-r)):
            q=np.roll(depth,(a,b),(0,1))
            t=np.roll(depth,(-a,-b),(0,1))
            oc+=np.clip((q+t-2*depth)/(.005+depth*.18),0,1)*np.clip(1-(abs(q-depth)+abs(t-depth))/(.01+depth*1.1),0,1)
    xx=np.linspace(-1,1,W)
    yy=np.linspace(-1,1,H)[:,None]
    factor=(1-np.minimum(oc*.049,.38))*(1-.088*(xx**2+yy**2))
    im=Image.fromarray(np.clip(buf*factor[:,:,None],0,255).astype('uint8'))
    return im.resize((w,h),Image.Resampling.LANCZOS) if aa>1 else im

cams={
    'pilot':([0,17.86,-41.86],[0,17.54,-57.5],102),
    'command':([8.1,37.83,-4.75],[11.12,35.42,-13.6],111),
    'loading':([-9.26,36.74,-3.86],[-12.01,31.12,-21],107),
    'doors':([-8,35.16,-14],[1,33,2],99),
    'sight':([9.51,31.98,-15.83],[10,30,-24.2],111),
    'central':([.11,38.61,1.66],[0,30,-19],99),
    'radio':([-3.7,34.9,-13.26],[-16,32.4,-14.41],102)}
def angles():
    p=load('M1A2_SEPv2')
    for key,c in cams.items():
        im=pov(p,*c)
        im.save(TEMP/('eye_'+key+'.png'))

def boards():
    from proof import txt,rule,ink,muted,accent,paper
    def title(canvas,name,serial):
        w=canvas.width
        txt(canvas,53,39,'DRAGON RISE    /    M1A2 SEPv2',23,muted,True)
        txt(canvas,51,80,name,44,ink,True)
        txt(canvas,w-53,118,serial,21,muted,True,'rb')
        rule(canvas,52,153,w-52,153,ink,3)
    def caption(canvas,x,y,n,loc,items):
        txt(canvas,x,y+3,n,23,accent,True)
        txt(canvas,x+55,y,loc,27,ink,True)
        txt(canvas,x+55,y+41,items,21,muted)
    def save(canvas,stem):
        canvas.save(ART/(stem+'.png'))
        canvas.resize((900,round(900*canvas.height/canvas.width)),Image.Resampling.LANCZOS).save(TEMP/('small_'+stem+'.png'))
        print(stem,flush=True)
    p=load('M1A2_SEPv2')
    save(pov(p,*cams['central'],1520,878,aa=2),'fighting_compartment')
    crew=Image.new('RGB',(1900,1420),paper)
    title(crew,'乘员视角','02   /   CREW STATIONS')
    for i,(name,seat,desc) in enumerate([
        ('pilot','驾驶员','三面潜望镜、转向手柄与仪表组'),
        ('sight','炮手','双目瞄具、辅助目镜与双握把控制台'),
        ('command','车长','双屏终端、键盘与操纵杆'),
        ('loading','装填手','炮尾护板、电台、灭火器与急救包')]):
        x=52+(i%2)*910
        y=190+(i//2)*614
        crew.paste(pov(p,*cams[name],884,503,aa=2),(x,y))
        caption(crew,x,y+521,'%02d'%(i+1),seat,desc)
    save(crew,'crew_views')
    board=Image.new('RGB',(1900,1564),paper)
    title(board,'M1A2 SEPv2   /   乘员舱剖视','01   /   INTERIOR STUDY')
    shell=load('M1A2_cutaway')
    cab=load('cabin')
    def put(project,x,y,w,h,az,el,show=None):
        part=view(project,az,el,w,h,show=show,aa=2)
        board.paste(part,(x,y),part)
    put(shell,32,185,940,767,-22,62)
    put(cab,1003,185,829,767,20,39,[n for n in turret if n!='bustle_doors'])
    caption(board,81,965,'01','车体与炮塔','炮塔转向侧面，露出车首中央的驾驶舱')
    caption(board,1008,965,'02','战斗室与吊篮','移去后隔门，展示左侧装填位和右侧错层座位')
    rule(board,52,1066,1848,1066)
    put(cab,59,1084,513,364,-25,50,pilot[:-1])
    board.paste(pov(p,*cams['doors'],596,342,aa=2),(604,1098))
    board.paste(pov(p,*cams['radio'],618,342,aa=2),(1230,1098))
    caption(board,81,1464,'03','驾驶舱','半躺式座椅与两侧设备架')
    caption(board,604,1464,'04','尾舱隔门','双门后方独立布置储弹架')
    caption(board,1230,1464,'05','左舱壁','急救包、灭火器与双层电台')
    save(board,'preview')

if __name__=='__main__':boards()
