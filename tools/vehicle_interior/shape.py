"""Blockbench space, +Y up. Dimensions and positions are in model units."""
from math import atan2, degrees, hypot, sqrt
from surface import tile

parts={}
O=(0,0,0)
sides=(-1,1)
def start(code,name,cn,mount,view=28):
    global current
    current=dict(code=code,name=code.lower()+'_'+name,cn=cn,mount=mount,view=view,items=[],joints={})
    assert code not in parts
    parts[code]=current

def joint(name,pos,rot=O):
    current['joints'][name]=(pos,rot)

def vadd(a,b):
    return [round(x+y,6) for x,y in zip(a,b)]

def box(label,m,p,size,rot=O,*,j='',pivot=None,front='',top='',back='',side='',bottom='',density=1.45):
    assert min(size)>0
    w,h,l=size
    faces={}
    for f,a,b,art in [('north',w,h,back),('south',w,h,front),('west',l,h,side),
                      ('east',l,h,side),('up',w,l,top),('down',w,l,bottom)]:
        if isinstance(art,tuple):
            faces[f]=tile(*art)
        else:
            faces[f]=tile(m,a*density,b*density,art,-8 if f=='down' else 0)
    current['items'].append(dict(name=label,type='cube',origin=pivot or p,rotation=rot,faces=faces,
        **{'from':vadd(p,[-x/2 for x in size]),'to':vadd(p,[x/2 for x in size])},joint=j))

def line(label,m,a,b,t,depth=None,**kw):
    x,y,z=[q-p for p,q in zip(a,b)]
    length=hypot(x,y,z)
    mid=[(p+q)/2 for p,q in zip(a,b)]
    box(label,m,mid,(t,length,depth or t),(degrees(atan2(z,hypot(x,y))),0,degrees(atan2(-x,y))),**kw)

def wire(label,m,t,*pts,**kw):
    for a,b in zip(pts,pts[1:]):
        line(label,m,a,b,t,**kw)

# A shaded box represents small round parts, including the specular band on the barrel.
def spindle(label,m,p,d,h,inner=0,axis='y',*,j='',cap='',cut=None,finish='round'):
    a,b=d if isinstance(d,tuple) else (d,d)
    if cut is not None:
        if axis=='z':box(label,m,p,(a,b,h),j=j,front=cap)
        else:box(label,m,p,(a,h,b),j=j,top=cap)
        return
    assert not inner
    n=max(5,round(a*2))
    art=(m,n,n,cap if cap not in ('cover','') else 'roundcap')
    barrel=(m,max(5,round(a*2)),max(2,round(h*2)),finish)
    if axis=='z':
        box(label,m,p,(a,b,h),j=j,front=art,back=art,side=barrel,top=barrel)
    elif axis=='x':
        box(label,m,p,(h,b,a),j=j,side=art,front=barrel,back=barrel)
    else:
        box(label,m,p,(a,h,b),j=j,top=art,bottom=art,front=barrel,side=barrel,back=barrel)

# Keep the real openings of the steering wheel, hatch and turret ring.

def octagon(label,m,p,d,h,inner=0,axis='y',*,j='',cap='',cut=None,depth_mat=None):
    w,l=d if isinstance(d,tuple) else (d,d)
    vert={}
    faces={}
    def loop(size,z,tag):
        a,b=size[0]/2,size[1]/2
        k=cut if cut else min(a,b)*(2-sqrt(2))
        assert 0<k<min(a,b)
        pts=[(-a+k,-b),(a-k,-b),(a,-b+k),(a,b-k),(a-k,b),(-a+k,b),(-a,b-k),(-a,-b+k)]
        for i,(x,y) in enumerate(pts):
            vert[tag+str(i)]=dict(y=(x,z,-y),z=(x,y,z),x=(z,y,-x))[axis]
        return pts
    pts=loop((w,l),h/2,'a')
    loop((w,l),-h/2,'b')
    def face(ids,key,st):
        faces['f'+str(len(faces))]=dict(vertices=ids,key=key,st=st)
    def band(i,a,b,t,width):
        x,y=str(i),str((i+1)%8)
        face([a+x,b+x,b+y,a+y],tile(t,width*1.45,h*1.45),[(0,0),(0,1),(1,1),(1,0)])
    if inner:
        assert not cut and w==l and 0<inner<w
        loop((inner,inner),h/2,'c')
        loop((inner,inner),-h/2,'d')
    for i,(u,v) in enumerate(pts):
        U,V=pts[(i+1)%8]
        dist=hypot(U-u,V-v)
        band(i,'a','b',depth_mat or m,dist)
        if inner:
            band(i,'d','c',depth_mat or m,dist*inner/w)
            x,y=str(i),str((i+1)%8)
            for a,b in [('a','c'),('d','b')]:
                face([a+x,a+y,b+y,b+x],tile(m,dist*1.45,(w-inner)*.8,cap),[(0,1),(1,1),(1,0),(0,0)])
    if not inner:
        for a in 'ab':
            for ids in ([0,1,2,7],[7,2,3,6],[6,3,4,5]):
                ids=ids if a=='a' else ids[::-1]
                face([a+str(i) for i in ids],tile(m,w*1.45,l*1.45,cap if a=='a' else ''),
                     [(pts[i][0]/w+.5,.5-pts[i][1]/l) for i in ids])
    current['items'].append(dict(name=label,type='mesh',origin=p,rotation=O,
                                vertices=vert,faces=faces,joint=j,shading='flat'))

def button(x,y,z,c='red',s=.42,**kw):
    box('key socket','ink',(x,y,z),(s+.18,s+.18,.16),**kw)
    box('key',c,(x,y,z+.14),(s,s,.2),**kw)

def handle(p,w,h=.85,t=.38,m='gun',**kw):
    x,y,z=p
    for s in sides:
        box('lug',m,(x+s*(w-t)/2,y,z+h/2),(t,t,h),**kw)
    box('grip',m,(x,y,z+h),(w,t,t),**kw)
