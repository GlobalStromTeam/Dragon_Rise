"""Three civilian districts. Coordinates are blocks, +X east and +Z south."""
from structures import *
from desert import palm
from copy import deepcopy
from pathlib import Path
from math import sin
OUT=Path('art/town_atlas')
TEMP=Path('build/town_atlas')
PACK='Towns_Java_1.20.1.zip'
SA,SS,SB,TC,WT,BR,RT,MB,TR='sand','smooth_sandstone','sandstone','terracotta','white_terracotta','bricks','red_terracotta','mud_bricks','polished_diorite'
SAH='sandstone_slab'
DK='dark_oak_planks'
WIN='light_gray_stained_glass'
CY='cyan_concrete'
J='jungle_log'
AR='acacia_log'
RD='red_wool'
GY='gray_terracotta'
colors=['red_carpet','cyan_carpet','yellow_carpet','green_carpet']
data={
'M':('枣井巷','THE DATE COURT','中东沙漠','阿曼 · 尼兹瓦','折巷经过拱廊和井院，客舍的木梯通往二层和屋顶晒台。','oasis'),
'E':('榆钟街','THE BELL MARKET','欧洲平原','荷兰 · 埃尔堡','红砖山墙面向集市，两条直街在钟楼前的喷泉广场相交。','gables'),
'A':('红土集','THE ROADSIDE MARKET','非洲平原','肯尼亚 · 路边集市','主路两侧留出土路肩，摊棚、候车亭和商铺之间有一圈后巷。','market')}
ports={'S':(0,1),'N':(0,-1),'E':(1,0),'W':(-1,0)}
tiles=[('straight','直路','SN'),('elbow','转角','SE'),('tee','丁字口','SWE'),('cross','十字口','SNEW'),('end','尽端','S'),('square','小广场','SNEW')]
def new(r,n,slug,cn,size=45,dirs='SNEW'):
    a=Site(f'{r.lower()}{n:02d}_{slug}',cn,data[r][1],size,size,data[r][2],data[r][4],3,size//2)
    a.r=r
    a.dirs=dirs
    a.rng.seed(421+n*51+ord(r))
    t=size//2
    a.anchor=[(t+ports[j][0]*t,2,t+ports[j][1]*t) for j in dirs]
    a.ground({'M':SA,'A':GR,'E':GR}[r])
    a.paths={}
    a.rooms=[]
    a.checks=[]
    a.view={'M':(30,34),'E':(29,30),'A':(29,31)}[r]
    if r=='A':
        for x in range(size):
            for z in range(size):
                if a.rng.random()<.50+.26*sin(.4*x+.65*z):a.put(x,1,z,a.rng.choice(['coarse_dirt',TC,'coarse_dirt']))
    return a

def path(a,points,r=3,curb=1,mode=3):
    for (x,z),(u,w) in zip(points,points[1:]):
        assert x==u or z==w
        for i in range(min(x,u)-r-curb,max(x,u)+r+curb+1):
            for k in range(min(z,w)-r-curb,max(z,w)+r+curb+1):
                if not (0<=i<a.w and 0<=k<a.d): continue
                d=max(min(x,u)-i,i-max(x,u),min(z,w)-k,k-max(z,w))
                val=mode if d<=r else 1
                a.paths[i,k]=max(a.paths.get((i,k),0),val)
def area(a,x,z,u,w,mode=2):
    for i in range(x,u+1):
        for k in range(z,w+1): a.paths[i,k]=max(a.paths.get((i,k),0),mode)
def pave(a):
    for (i,k),v in sorted(a.paths.items()):
        pick=a.rng.choice
        if a.r=='M':
            m={3:pick([SS]*6+[SB,'cut_sandstone']),2:pick([SB]*3+[SS,SA]),1:'packed_mud'}[v]
        elif a.r=='E':
            m={3:pick(['stone_bricks']*6+[P,'stone',A]),2:pick([BR]*6+['granite','polished_granite']),1:TR}[v]
        else:
            m={3:G,2:pick(['coarse_dirt',TC,TC,'granite','packed_mud']),1:'gravel'}[v]
            if v==3 and (i==a.w//2 or k==a.w//2) and (abs(i-k)>4 and (max(i,k) if min(i,k)==a.w//2 else min(i,k))%5 in (1,2)):
                if all(a.paths.get((i+dx*3,k+dz*3))==3 for dx,dz in [(1,0),(-1,0)] if i==a.w//2) and all(a.paths.get((i+dx*3,k+dz*3))==3 for dx,dz in [(0,1),(0,-1)] if k==a.w//2):m=W
        a.put(i,1,k,m)
    c=a.w//2
    for d in a.dirs:
        dx,dz=ports[d]
        for n in range(-4,5):
            x,z=c+c*dx+dz*n,c+c*dz+dx*n
            core,edge={'M':(SS,'packed_mud'),'E':('stone_bricks',TR),'A':(G,'gravel')}[a.r]
            a.put(x,1,z,core if abs(n)<=3 else edge)

def roads(r):
    a=new(r,1,data[r][-1],data[r][0])
    if r=='M':
        for pts in [[(22,0),(22,4)],[(22,44),(22,40)],[(0,22),(4,22)],[(44,22),(40,22)]]:path(a,pts)
        path(a,[(22,4),(22,11),(18,11),(18,21),(24,21),(24,32),(22,32),(22,40)],1,1)
        path(a,[(4,22),(11,22),(11,25),(24,25),(24,21),(33,21),(33,22),(40,22)],1,1)
        path(a,[(11,22),(11,12),(18,12)],1,0,2)
        path(a,[(5,22),(5,29),(17,29),(17,38),(22,38)],1,0,2)
        path(a,[(24,32),(36,32),(36,22)],1,0,2)
        area(a,14,18,28,27)
        area(a,28,19,32,23)
    elif r=='E':
        path(a,[(0,22),(44,22)])
        path(a,[(22,0),(22,44)])
        area(a,14,14,30,30)
        for pts in [[(10,22),(10,3),(22,3)],[(34,22),(34,3),(22,3)],[(10,22),(10,41),(34,41),(34,22)]]:path(a,pts,1,0,2)
        for i in (17,27):
            path(a,[(0,i),(44,i)],0,0,2)
    else:
        path(a,[(0,22),(44,22)])
        path(a,[(22,0),(22,5)])
        path(a,[(22,44),(22,39)])
        path(a,[(22,5),(22,9),(18,9),(18,22)],1,1,2)
        path(a,[(22,39),(22,34),(27,34),(27,22)],1,1,2)
        for pts in [[(4,22),(4,11),(18,11),(18,3),(9,3)],[(40,22),(40,10),(22,10)],[(4,22),(4,32),(13,32),(13,39),(22,39)],[(27,35),(40,35),(40,22)]]:
            path(a,pts,1,0,2)
        area(a,2,13,42,17)
        area(a,2,27,42,31)
    pave(a)
    net=deepcopy(a)
    net.id=r.lower()+'02_network'
    net.num=r+'02'
    net.cn=a.cn+' · 空路网'
    net.brief='与街区同尺寸的地表，可自由添加建筑。'
    return a,net.finish()

def finish(a):
    # Compute the persistent leaf states exactly as neighbor updates would.
    reached={(0,0,0)}
    todo=list(reached)
    while todo:
        x,y,z=todo.pop()
        for q in [(x+1,y,z),(x-1,y,z),(x,y+1,z),(x,y-1,z),(x,y,z+1),(x,y,z-1)]:
            if q in a.b and q not in reached:
                reached.add(q)
                todo.append(q)
    for q in set(a.b)-reached:
        assert '_leaves' in a.b[q],(a.id,q,a.b[q])
        a.b.pop(q)
    front={p for p,m in a.b.items() if m.split('[')[0].endswith(('_log','_wood'))}
    for d in range(1,7):
        nxt=set()
        for x,y,z in front:
            for q in [(x+1,y,z),(x-1,y,z),(x,y+1,z),(x,y-1,z),(x,y,z+1),(x,y,z-1)]:
                m=a.b.get(q,'')
                if m.endswith('_leaves[persistent=true]'):
                    a.b[q]=m.split('[')[0]+f'[distance={d},persistent=true]'
                    nxt.add(q)
        front=nxt
    for (x,y,z),v in list(a.b.items()):
        if v==GR and a.b.get((x,y+1,z),'') not in ('','grass','fern') and not a.b[x,y+1,z].endswith('_carpet'):
            a.put(x,y,z,'dirt')
    a.finish()
    for (x,y,z),block in list(a.b.items()):
        if not block.startswith(F+'['):continue
        _,props=state(block)
        for d,(dx,dz) in DIR.items():
            if a.b.get((x+dx,y,z+dz)) in ('melon','pumpkin'):props[d]='false'
        a.b[x,y,z]=encode(F,props)
    return a

def tree(a,x,z,h=8,wide=False):
    m='acacia_leaves[persistent=true]' if wide else 'oak_leaves[persistent=true]'
    log=AR if wide else 'oak_log'
    a.box(x,2,z,x,h,z,log)
    layers=[(h-1,3),(h,4),(h+1,3),(h+2,1)] if wide else [(h-2,2),(h-1,3),(h,3),(h+1,2),(h+2,1)]
    for y,r in layers:
        for i in range(-r,r+1):
            for j in range(-r,r+1):
                p=x+i,y,z+j
                if any(l<=x+i<=u and t<=z+j<=v for l,t,u,v in a.rooms):continue
                if i*i+j*j<(r+.26)**2 and p not in a.b and (abs(i)+abs(j)<r or a.rng.random()>.21):
                    a.put(*p,m)
    if wide:
        for dx,dz in ports.values():
            for t in [1,2]:
                px,pz=x+t*dx,z+t*dz
                if not any(l<=px<=u and t0<=pz<=v for l,t0,u,v in a.rooms):a.put(px,h-1,pz,log)
    a.put(x,1,z,'coarse_dirt')

def shop(a,x,z,cloth,goods=0):
    b,p=a.box,a.put
    for i in [x,x+4]:
        for k in [z,z+2]: b(i,2,k,i,4,k,F)
    for i in range(x,x+5):
        b(i,5,z,i,5,z+2,cloth if (i-x)%2==0 else W)
    b(x+1,2,z+2,x+3,2,z+2,PL)
    for j,n in enumerate([CR,'hay_block','melon','pumpkin','bookshelf']):
        if 1<=j<=3:p(x+j,3,z+2,[CR,'hay_block','melon','pumpkin','bookshelf'][(j+goods)%5])
    p(x+2,4,z,'lantern[hanging=true]')
    p(x+1,2,z,CR)
def basin(a,x,z,stone):
    a.wall(x-2,2,z-2,x+2,2,z+2,stone)
    a.box(x-1,2,z-1,x+1,2,z+1,'water')
    a.box(x,2,z,x,4,z,stone)
    a.put(x,5,z,'lantern')
def light(a,x,z):
    a.put(x,2,z,K)
    a.box(x,3,z,x,5,z,F)
    a.put(x,6,z,'lantern')
def tileset(r):
    out=[]
    for n,(slug,cn,dirs) in enumerate(tiles,3):
        a=new(r,n,slug,data[r][0]+' · '+cn,15,dirs)
        a.brief=cn+' / '+dirs
        for d in dirs:
            dx,dz=ports[d]
            path(a,[(7,7),(7+7*dx,7+7*dz)])
        if slug=='square':area(a,1,1,13,13)
        if slug=='end':area(a,2,2,12,10)
        pave(a)
        if slug=='square':
            if r=='M':shop(a,1,1,RD,1)
            elif r=='E':basin(a,4,4,'stone_bricks')
            else:shop(a,1,1,CY,0)
        if r=='E':
            light(a,12,2)
            a.box(1,2,11,2,2,12,'oak_leaves[persistent=true]')
        if r=='A':
            a.put(1,2,1,'grass')
            a.pole(12,2,12,5,-1)
            a.box(1,2,11,1,2,13,'acacia_slab')
        if r=='M':
            a.crates(1,2,11,2,1,1)
            a.put(12,2,2,SB)
            a.put(12,3,2,'lantern')
        a.points=[('道路中心',7,2,7)]
        out.append(finish(a))
    return out

def room(a,x,z,u,w,m,floors=1,entry='S',style=0,terrace=False):
    b,p=a.box,a.put
    mid=(x+u)//2
    az=(z+w)//2
    a.rooms.append((x,z,u,w))
    h=2+5*floors-1
    floor=PL if a.r=='E' else SS if a.r=='M' else S
    band=SB if a.r=='M' else (P if a.r=='E' else GY)
    b(x,1,z,u,1,w,floor)
    a.wall(x,2,z,u,h,w,m)
    a.wall(x,2,z,u,2,w,band)
    for l in range(floors):
        y=2+5*l
        b(x+1,y+4,z+1,u-1,y+4,w-1,floor)
        p(mid,y+4,az,L)
        for i in (x+2,u-2):
            for k in (z,w):
                b(i,y+1,k,i,y+2,k,WIN if a.r!='E' else GL)
                if a.r=='E': p(i,y+3,k,TR)
        for k in range(z+2,w-1,3):
            for i in (x,u):b(i,y+1,k,i,y+2,k,WIN)
        if a.r=='E':
            for i in [x,u]:
                for k in [z,w]:b(i,y,k,i,y+3,k,BR if m!=BR else RT)
            a.wall(x,y+4,z,u,y+4,w,TR)
        if a.r=='M':
            for i in range(x+1,u,3):p(i,y+3,w,'stripped_spruce_log[axis=z]')
        # Each shop has a counter, shelves, fabric or produce and a different work surface.
        for k in range(z+1,min(z+4,w-1)):
            p(u-1,y,k,[CR,PL,'bookshelf','packed_mud'][style%4])
        p(u-1,y+1,z+1,'lantern')
        p(u-1,y,w-1,CR)
        if not (entry=='N' and x+2==mid):p(x+2,y,z+1,['bookshelf',CR,PL,'hay_block'][style%4])
        if w-z>5:
            b(mid,y,az-1,mid+1,y,az,colors[(style+l)%4])
        if l==0 and floors>1 or l==floors-1 and terrace:
            assert w-z>=8
            start=w-2
            sx=x+1+l
            for j in range(5):
                k=start-j
                b(sx,y,k,sx,y+5,k,AIR)
                if j:b(sx,y,k,sx,y+j-1,k,PL)
                p(sx,y+j,k,'spruce_stairs[facing=north]')
            a.checks.append(('上层',sx,y+5,start-5))
    if entry in 'SN':
        k=w if entry=='S' else z
        b(mid,2,k,mid,4,k,AIR)
        p(mid,5,k,DK)
        if u-x>=7:
            b(mid+1,2,k,mid+1,4,k,AIR)
            p(mid+1,5,k,DK)
        if a.r=='M':
            for i in (mid-1,mid+1+int(u-x>=7)):b(i,2,k,i,4,k,MB)
        a.checks.append(('入户',mid,2,k+(-1 if entry=='S' else 1)))
    else:
        i=x if entry=='W' else u
        b(i,2,az,i,4,az,AIR)
        p(i,5,az,DK)
        a.checks.append(('入户',i+(1 if entry=='W' else -1),2,az))
    return h

def mud(a,x,z,u,w,m,levels=1,side='S',style=1,roof=False):
    h=room(a,x,z,u,w,m,levels,side,style,roof)
    b,p=a.box,a.put
    a.wall(x,h+1,z,u,h+1,w,SAH if style%2==1 else m)
    for i in (x,u):
        for k in (z,w):p(i,h+1,k,m)
    if style%2==0:
        for i in range(x,u+1,2):
            for k in [z,w]:p(i,h+2,k,SAH)
    if not roof:
        b(u-3,h+1,z+1,u-1,h+1,z+2,MB)
        p(u-2,h+2,z+1,SAH)
        p(u-3,h+2,z+1,SAH)
    if levels==2:
        b(x+1,6,w+1,u-1,6,w+1,'spruce_slab[type=top]')
        for i in (x+1,u-1):p(i,7,w+1,F)
        b(x+1,7,w+1,u-1,7,w+1,F)
        b((x+u)//2,7,w,(x+u)//2,9,w,AIR)
    return h

def arcade(a,x,z,count,m):
    b=a.box
    b(x,6,z,x+4*count,6,z+2,m)
    b(x,7,z+2,x+4*count,7,z+2,SAH)
    for i in range(count+1):
        j=x+4*i
        b(j,2,z+2,j,5,z+2,m)
        b(max(x,j-1),5,z+2,min(x+count*4,j+1),5,z+2,m)
        a.put(j,5,z+1,'lantern[hanging=true]')

def oasis(a):
    b,p=a.box,a.put
    mud(a,1,2,9,17,WT,2,'E',2,True)
    mud(a,11,1,17,9,SB,1,'S',1,True)
    mud(a,27,1,34,10,WT,2,'S',3)
    mud(a,35,3,43,16,SS,1,'S',0,True)
    mud(a,21,13,32,17,SB,1,'S',3)
    arcade(a,20,18,3,SS)
    mud(a,27,25,34,30,WT,1,'W',2)
    mud(a,38,27,43,37,SB,1,'W',1)
    mud(a,27,34,35,43,SS,1,'N',3,True)
    mud(a,1,31,9,42,SB,1,'N',1,True)
    mud(a,10,31,15,36,WT,1,'N',0)
    # Shaded passage with an upper room and crenellations.
    for i in [8,14]:
        b(i,2,15,i,8,17,SB)
        b(i,9,15,i,10,17,SS)
    b(8,6,15,14,6,17,MB)
    a.wall(8,7,15,14,9,17,WT)
    b(8,10,15,14,10,17,SS)
    for i in [10,12]:
        b(i,7,17,i,8,17,DK)
        p(i,11,17,SAH)
    b(8,7,16,9,9,16,AIR)
    for i in (9,13):b(i,5,15,i,5,17,SB)
    # A recessed wind tower, open transoms in each face and timber tie rods.
    for i in (1,6):
        for k in (2,7):b(i,12,k,i,17,k,WT)
    for j in [12,16,17]:
        a.wall(1,j,2,6,j,7,SB if j!=16 else MB)
    for i in (3,4):
        for k in (2,7):b(i,13,k,i,15,k,WT)
    for k in (4,5):
        for i in (1,6):b(i,13,k,i,15,k,WT)
    b(1,18,2,6,18,7,SAH)
    for i in (1,6):
        for k in (2,7):p(i,18,k,SS)
    for i in (2,5):b(i,16,1,i,16,8,'spruce_log[axis=z]')
    # Rectangular drinking well with a suspended crossbeam.
    a.wall(15,2,21,19,2,24,SB)
    b(16,2,22,18,2,23,'water')
    for i in (15,19):b(i,3,22,i,5,22,F)
    b(15,6,22,19,6,22,'spruce_log[axis=x]')
    b(17,4,22,17,5,22,'chain')
    shop(a,7,26,RD,1)
    shop(a,27,21,CY,0)
    shop(a,16,33,'yellow_terracotta',3)
    for x,z,h in [(5,20,10),(13,19,11),(23,7,11),(39,20,10),(31,32,9),(39,40,10),(13,40,10),(5,28,8)]:
        palm(a,x,z,h)
    for x,z in [(3,26),(32,12),(17,30),(37,38),(25,14),(41,18)]:
        a.crates(x,2,z,2,1,1)
    for x,z in [(4,37),(28,28),(38,12)]:
        b(x,7,z,x+2,7,z+1,'red_carpet')
    a.points=[('风塔客舍',5,2,10),('晒台民居',14,2,6),('香料行',30,2,6),('拱廊市集',26,2,16),('汲水井院',17,2,25),('织物铺',31,2,28),('南院茶室',31,2,39),('椰枣仓',5,2,36)]
    return finish(a)

def gable(a,x,z,u,w,m=BR,floors=1,side='S',style=0):
    h=room(a,x,z,u,w,m,floors,side,style)
    b,p=a.box,a.put
    red=style%3!=1
    roof='brick_stairs' if red else 'dark_prismarine_stairs'
    tile=RT if red else 'dark_prismarine'
    c=(x+u)//2
    top=h+(u-x)//2+1
    for i in range(x,u+1):
        step=min(i-x,u-i)
        y=h+1+step
        if y>h+1:
            for k in [z,w]:b(i,h+1,k,i,y-1,k,m)
        b(i,y-1,z+1,i,y-1,w-1,tile)
        b(i,y,z,i,y,w,roof+'[facing='+('east' if i<=c else 'west')+']')
        for k in (z,w):
            p(i,y,k,TR if style%2==0 else m)
            if style%2==0 and (i-x)%2==1:p(i,y+1,k,TR)
            if abs(i-c)==0:
                p(i,y+1,k,m)
                p(i,y+2,k,SH)
                p(i,y-1,k,GL)
    for i in range(x,u+1):
        if min(i-x,u-i)==(u-x)//2:b(i,top,z+1,i,top,w-1,tile)
    for j in range(floors):
        y=2+5*j
        for k,sg in [(w,1),(z,-1)]:
            for i in (x+2,u-2):
                if abs(i-c)<1 and j==0:continue
                p(i,y+1,k+sg,'spruce_slab[type=top]') if j and style%2 else None
                p(i,y+3,k,TR)
            if j==0 and (k==w)==(side=='S'):
                for i in range(x+1,u):
                    p(i,5,k+sg,'brick_slab' if i%2 else SL)
                p(x+1,4,k+sg,'lantern[hanging=true]')
    b(x+1,h+2,z+2,x+1,top+1,z+2,BR)
    p(x+1,top+2,z+2,SH)
    if u-x>5:
        for i in (x+1,u-1):
            k=w+1 if side=='N' else z-1
            p(i,2,k,'oak_leaves[persistent=true]')
    return top

def tower(a,x,z):
    b,p=a.box,a.put
    room(a,x,z,x+6,z+9,BR,2,'S',3)
    # A square brick belfry with recessed clock faces and an octagonal copper cap.
    b(x,11,z+3,x+6,11,z+9,TR)
    for i in (x,x+6):
        for k in (z+3,z+9):
            b(i,12,k,i,18,k,BR)
    for j in (12,16,18):
        a.wall(x,j,z+3,x+6,j,z+9,BR if j==12 else TR)
    for i in (x+1,x+5):
        for k in (z+3,z+9):b(i,13,k,i,17,k,BR)
    for k in (z+4,z+8):
        for i in (x,x+6):b(i,13,k,i,17,k,BR)
    for i in (x,x+6):
        b(i,13,z+5,i,15,z+7,W)
        b(i,14,z+6,i,15,z+6,DK)
        p(i,14,z+7,DK)
    for k in (z+3,z+9):
        b(x+2,13,k,x+4,15,k,W)
        b(x+3,14,k,x+3,15,k,DK)
        p(x+4,14,k,DK)
    b(x+1,18,z+4,x+5,18,z+8,CU)
    for j,r in [(19,3),(20,2),(21,2),(22,1),(23,1),(24,0)]:
        for dx in range(-r,r+1):
            for dz in range(-r,r+1):
                if abs(dx)+abs(dz)<=r*1.6+0.5:p(x+3+dx,j,z+6+dz,CU if j!=21 else 'dark_prismarine')
    p(x+3,25,z+6,'lightning_rod')
    b(x,12,z,x+6,12,z+2,'dark_prismarine_slab')
    for i in (x,x+6):
        for k in (z+3,z+9):p(i,19,k,SH)
def bench(a,x,z,length=3):
    a.box(x,2,z,x+length-1,2,z,'spruce_stairs[facing=north]')
def gables(a):
    b,p=a.box,a.put
    gable(a,1,5,8,15,BR,2,'S',0)
    tower(a,11,5)
    gable(a,27,5,32,14,WT,2,'S',2)
    gable(a,36,5,43,16,BR,1,'S',1)
    gable(a,1,29,8,39,WT,1,'N',3)
    gable(a,12,31,17,39,RT,1,'N',1)
    gable(a,27,31,32,39,BR,1,'N',2)
    gable(a,36,29,43,39,WT,2,'N',0)
    basin(a,22,22,'stone_bricks')
    for x,z in [(17,18),(27,18),(17,26),(27,26),(4,18),(40,26)]:light(a,x,z)
    for x,z,h in [(5,26,8),(13,18,8),(32,17,9),(39,19,8),(10,34,8),(35,36,7)]:tree(a,x,z,h)
    for x,z in [(14,28),(29,16),(37,27),(5,17)]:bench(a,x,z)
    shop(a,12,23,'green_wool',0)
    shop(a,28,24,RD,2)
    for x,z in [(1,2),(37,2),(1,42),(37,42)]:
        b(x,2,z,x+5,2,z,'oak_leaves[persistent=true]')
    a.points=[('红砖书铺',5,2,10),('市政钟楼',14,2,10),('面包房',29,2,10),('北街旅店',39,2,11),('喷泉广场',22,2,25),('花店',5,2,34),('木工作坊',29,2,35),('南街公寓',39,2,34)]
    return finish(a)

def fascia(a,x,z,u,w,body,accent,roof,side='S',floors=1,style=0):
    h=room(a,x,z,u,w,body,floors,side,style)
    b,p=a.box,a.put
    t=1 if side=='S' else -1
    k=w if t==1 else z
    mid=(x+u)//2
    # Painted shop signs, open double bay, window frames and a deep canopy.
    for l in range(floors):
        j=l*5
        b(x,5+j,k,u,6+j,k,accent)
        for i in range(x+1,u):
            if (i-x+style)%4 in (1,2):p(i,5+j,k,W)
        for i in [x,u]:
            b(i,2+j,k,i,4+j,k,accent)
        for i in range(x+2,u-1,3):
            b(i,3+j,k,i+1,4+j,k,GL)
        if l:
            b(x,7,min(k+t,k+2*t),u,7,max(k+t,k+2*t),SL)
            b(x,8,k+2*t,u,8,k+2*t,BAR)
            b(mid,7,k,mid+1,9,k,AIR)
    b(mid,2,k,mid+1,4,k,AIR)
    for i in range(x,u+1):
        b(i,5,min(k+t,k+3*t),i,5,max(k+t,k+3*t),('waxed_weathered_cut_copper_slab' if style%2==0 else SH))
    for i in [x,u]:
        b(i,2,k+3*t,i,4,k+3*t,F)
    b(x+1,2,k+1*t,x+2,2,k+1*t,PL)
    p(u-1,2,k+t,CR)
    # A shallow folded sheet roof, ridge running parallel to the street.
    for q in range(z-1,w+2):
        level=min(q-(z-1),w+1-q)//2
        mat,half=roof
        k0=h+1+level//2
        if k0>h+1:b(x,h+1,q,u,k0-1,q,mat)
        b(x-1,k0,q,u+1,k0,q,mat if level%2 else half)
    if floors==2:
        b(x,h+1,k,u,h+2,k,body)
        b(x+1,h+1,k,u-1,h+1,k,accent)
        for i in range(x+2,u-1,2):p(i,h+1,k,W)
metal=(P,SH)
rust=('waxed_cut_copper','waxed_cut_copper_slab')
patina=(CU,'waxed_weathered_cut_copper_slab')
def water_tower(a,x,z):
    b,p=a.box,a.put
    for i in [x-2,x+2]:
        for k in [z-2,z+2]:
            b(i,2,k,i,10,k,P)
            p(i,2,k,'stone_bricks')
    a.wall(x-2,6,z-2,x+2,6,z+2,P)
    b(x-3,10,z-3,x+3,10,z+3,S)
    for i in range(-3,4):
        for k in range(-3,4):
            if i*i+k*k<=10:
                b(x+i,11,z+k,x+i,14,z+k,CY)
                p(x+i,12,z+k,W)
                p(x+i,15,z+k,DS)
    p(x,15,z,K)
    p(x,16,z,'lightning_rod')
    b(x+3,2,z,x+3,10,z,TR)
    p(x+3,2,z+1,CR)
def shelter(a,x,z):
    for i in (x,x+6):
        for k in (z,z+2):a.box(i,2,k,i,5,k,BAR)
    a.box(x,5,z,x+6,5,z+2,'waxed_cut_copper_slab')
    a.box(x+1,2,z+2,x+5,2,z+2,'spruce_stairs[facing=south]')
    a.box(x+1,4,z+2,x+5,4,z+2,CY)
    a.put(x+3,4,z+2,W)
def market(a):
    b,p=a.box,a.put
    fascia(a,2,2,14,10,WT,RT,metal,'S',2,1)
    fascia(a,26,1,33,8,SS,CY,rust,'S',1,2)
    fascia(a,35,2,42,8,W,'yellow_terracotta',metal,'S',1,3)
    fascia(a,2,34,10,42,SS,'green_concrete',rust,'N',1,0)
    fascia(a,15,30,20,36,WT,CY,metal,'N',1,1)
    fascia(a,30,37,42,43,WT,'red_terracotta',patina,'N',1,2)
    fascia(a,31,29,38,33,SS,'light_blue_concrete',metal,'N',1,3)
    water_tower(a,36,14)
    shop(a,5,14,'yellow_wool',0)
    shop(a,11,14,'green_wool',1)
    shop(a,23,13,RD,4)
    shop(a,8,27,CY,1)
    shelter(a,19,27)
    # Roadside power line, not a signal circuit.
    for i in (2,19,42):
        b(i,2,18,i,10,18,'stripped_spruce_log')
        b(i,9,17,i,9,19,'spruce_log[axis=z]')
        for k in (17,19):p(i,10,k,K)
    for k in (17,19):
        for i in range(3,42):
            if i!=19:p(i,10,k,'chain[axis=x]')
    for x,z,h in [(6,12,11),(28,14,10),(40,29,9),(6,30,10),(23,36,10),(16,6,10)]:tree(a,x,z,h,True)
    for i,k in [(2,13),(13,11),(31,16),(25,31),(12,36),(41,32),(28,40),(12,40)]:
        a.crates(i,2,k,2,1,1)
    for i in range(1,44):
        for k in range(1,44):
            if (i,1,k) in a.b and a.b[i,1,k]==GR and (i,2,k) not in a.b and a.rng.random()<.25:
                p(i,2,k,'grass')
    a.points=[('百货商店',8,2,7),('果蔬摊',12,2,15),('布店',29,2,5),('高架水塔',36,2,14),('候车亭',22,2,28),('修车铺',6,2,38),('街角食堂',17,2,34),('粮行',36,2,40)]
    return finish(a)

plots={
 'M':[('inn','风塔客舍'),('arcade','拱廊铺面'),('house','晒台民居'),('well','井院茶摊')],
 'E':[('hall','市政钟楼'),('bookshop','红砖书铺'),('baker','白墙面包房'),('fountain','喷泉花市')],
 'A':[('store','双层百货店'),('cafe','蓝檐食堂'),('tank','高架水塔'),('produce','果蔬市集')]}
def standalone(r,n):
    slug,name=plots[r][n-9]
    a=new(r,n,slug,name,15,'S')
    a.brief='独立地块，正面朝南。'
    area(a,3,10,11,14)
    pave(a)
    b,p=a.box,a.put
    if r=='M':
        if n==9:
            mud(a,2,1,11,10,WT,2,'S',2,True)
            for j in range(12,17):
                a.wall(7,j,1,11,j,5,SB)
                if 13<=j<=15:
                    for k in (2,4):
                        for i in (7,11):p(i,j,k,AIR)
                    for k in (1,5):
                        for i in (8,10):p(i,j,k,AIR)
            b(7,17,1,11,17,5,SAH)
            for i in (7,11):
                for k in (1,5):p(i,17,k,SB)
            palm(a,3,11,10)
        elif n==10:
            mud(a,1,2,13,8,SB,1,'S',2)
            arcade(a,1,9,3,SS)
            a.crates(2,2,12,3,1,1)
        elif n==11:
            mud(a,1,1,10,10,SS,1,'S',3,True)
            palm(a,11,11,10)
            b(5,7,4,8,7,6,'red_carpet')
        else:
            palm(a,3,4,9)
            palm(a,11,10,10)
            shop(a,8,2,RD,1)
            basin(a,6,8,SB)
            a.points=[(name,7,2,11)]
    elif r=='E':
        if n==9:tower(a,4,1)
        if n==10:gable(a,3,2,11,11,BR,2,'S',0)
        if n==11:gable(a,3,2,11,11,WT,1,'S',1)
        if n==12:
            area(a,1,1,13,13)
            pave(a)
            basin(a,7,7,'stone_bricks')
            shop(a,1,1,RD,0)
            tree(a,11,3,8)
            bench(a,11,9)
            a.points=[(name,7,2,11)]
        light(a,2,12)
        a.box(10,2,13,13,2,13,'oak_leaves[persistent=true]')
    else:
        if n==9:fascia(a,1,1,13,9,WT,RT,metal,'S',2,1)
        if n==10:fascia(a,2,3,11,9,SS,CY,rust,'S',1,2)
        if n==11:
            water_tower(a,7,6)
            a.crates(1,2,10,3,2,1)
            a.points=[(name,7,2,6)]
        if n==12:
            shop(a,1,6,RD,0)
            shop(a,8,6,'yellow_wool',1)
            tree(a,7,4,9,True)
            a.points=[(name,7,2,7)]
    if not a.points:
        a.points=[(name,*next(v[1:] for v in a.checks if v[0]=='入户'))]
    return finish(a)
def atlas():
    all_sites=[]
    for r,fn in zip('MEA',[oasis,gables,market]):
        a,net=roads(r)
        all_sites.extend([fn(a),net]+tileset(r)+[standalone(r,n) for n in range(9,13)])
    return all_sites
