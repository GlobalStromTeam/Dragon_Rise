"""Three 96 x 80 civilian towns. Y=0 is the underside. The playing surface is Y=1."""
from towns import *
from airfield import stair
import math
OUT=Path('art/city30')
WORK=Path('build/city30')
RES=Path('src/main/resources/data/drcity')
PACK='Three_Cities_1.20.1.zip'
INFO={
 'M':('oasis','枣井城','中东沙漠','DATE COURT','desert','砂岩拱廊 · 塔楼学舍 · 椰枣加工厂'),
 'E':('elms','榆钟城','欧洲平原','ELM MARKET','plains','砖砌钟楼 · 红瓦校舍 · 机械厂'),
 'A':('market','红土城','东非平原','RED EARTH','savanna','沿街摊棚 · 彩檐商场 · 粮食加工厂')}
SCHEMES={
 'M':(SS,SB,TC,'dark_prismarine',WT,'sandstone_slab'),
 'E':(BR,TR,RT,CU,WT,'brick_slab'),
 'A':(WT,SS,CY,'yellow_terracotta',C,'waxed_weathered_cut_copper_slab')}
def tag(a,desc,x,z,y=2):
    a.points.append((desc,x,y,z))
def citybase(r):
    name,cn,region,en,_,story=INFO[r]
    a=Site(name,cn,en,96,80,region,story,4,22)
    a.r=r
    a.num=r+'30'
    a.rng.seed(120120+ord(r))
    a.rooms=[]
    a.paths={}
    a.checks=[]
    a.view=(29,39)
    a.ground(SA if r=='M' else GR)
    a.anchor=[(71,2,79),(22,2,79),(0,2,22),(95,2,22),(71,2,0),(22,2,0),(0,2,48),(95,2,48)]
    for x in range(96):
        for z in range(80):
            if r=='A' and a.rng.random()<.37:a.put(x,1,z,a.rng.choice(['coarse_dirt','packed_mud',TC]))
            if r=='M' and a.rng.random()<.15:a.put(x,1,z,SB)
    # The old town is preserved down to its walkable upper floors.
    old={'M':oasis,'E':gables,'A':market}[r](roads(r)[0])
    a.b.update(old.b)
    a.paths.update(old.paths)
    a.checks.extend(old.points+old.checks)
    a.rooms.extend(old.rooms)
    tag(a,old.points[0][0],old.points[0][1],old.points[0][3],old.points[0][2])
    # Two parallel avenues and two streets lead to the stadium and industry.
    for x in range(96):
        for z in range(80):
            if x<45 and z<45:continue
            dx=min(abs(x-71),abs(x-22) if z>=45 else 900)
            dz=min(abs(z-48),abs(z-22) if x>=45 else 900)
            m=min(dx,dz)
            if m>5:continue
            mat=G if r!='E' else 'gray_concrete'
            if m>=4:mat=({ 'M':SS,'E':BR,'A':'packed_mud'}[r] if m==5 else TR)
            elif max(dx,dz)>=6:
                t=x if dz<dx else z
                if m==0 and t%6 in (1,2,3):mat=Y if r=='A' else W
                elif m==3:mat=P
            if m<4 and max(dx,dz) in (6,7) and m in (0,2):mat=W
            a.put(x,1,z,mat)
            a.paths[x,z]=3 if m<=3 else 1
    return a

def school(a):
    b,p=a.box,a.put
    wall,stone,paint,trim,infill,slab=SCHEMES[a.r]
    x,u,z,w=46,65,2,15
    a.rooms.append((x,z,u,w))
    b(x,1,z,u,1,w,S)
    for y in (2,7):
        b(x,y+4,z,u,y+4,w,stone)
        a.wall(x,y,z,u,y+3,w,wall)
        a.wall(x,y,z,u,y,w,stone)
        for i in range(x+1,u):
            if i not in [50,55,60,64]:
                for k in [z,w]:b(i,y+1,k,i,y+2,k,GL)
        for k in (4,7,10,13):
            for i in (x,u):b(i,y+1,k,i,y+2,k,GL)
        for i in (54,57):b(i,y,z+1,i,y+3,10,infill)
        b(47,y,10,64,y+3,10,infill)
        for i in [52,58]:b(i,y,10,i+1,y+2,10,AIR)
        # Pairs of classrooms, each with a writing board, desks and book storage.
        for i in [47,58]:
            b(i+1,y+1,3,i+5,y+2,3,M)
            b(i+1,y,3,i+5,y,3,'spruce_slab')
            for col in [i+1,i+4]:
                for j in (5,8):
                    b(col,y,j,col+1,y,j,PL)
                    b(col,y,j+1,col+1,y,j+1,'spruce_stairs[facing=south]')
            b(i+6,y,4,i+6,y+1,6,'bookshelf')
            for j in [5,8]:p(i+3,y+4,j,L)
        for i in (47,53,58,64):b(i,y,15,i,y+4,15,stone)
        p(55,y+4,12,L)
        b(62,y,14,64,y+1,14,'bookshelf')
        b(55,y,10,56,y+2,10,AIR)
    b(55,2,15,56,5,15,AIR)
    b(55,2,3,56,11,9,AIR)
    b(55,11,3,56,11,9,stone)
    b(55,6,3,56,6,4,stone)
    stair(a,55,9,2,5)
    b(55,7,3,56,8,4,AIR)
    # Stair landing opens into the upper hall by a door on the west.
    b(54,7,4,54,9,5,AIR)
    b(53,7,4,53,9,6,AIR)
    b(53,7,5,53,9,9,AIR)
    b(53,7,10,53,9,10,AIR)
    b(52,6,16,59,6,17,slab)
    for i in [52,59]:b(i,2,17,i,5,17,stone)
    b(54,7,15,57,11,15,paint)
    b(55,8,15,56,9,15,W)
    p(56,9,15,K)
    for i in (48,62):p(i,5,15,L)
    if a.r=='E':
        for k in range(1,17):
            d=min(k-1,16-k)
            y=12+d//2
            b(46,12,k,65,y,k,RT)
            b(45,y,k,66,y,k,'brick_slab' if d%2==0 else BR)
        for i in [49,63]:
            b(i,14,7,i,17,7,BR)
            p(i,18,7,SH)
    else:
        a.wall(46,12,2,65,12,15,slab)
        for i in range(46,66,3):
            p(i,12,15,stone)
            p(i,12,2,stone)
        if a.r=='M':
            a.wall(47,12,3,51,15,7,SB)
            for i in [48,50]:
                for k in (3,7):b(i,13,k,i,14,k,DK)
            b(47,16,3,51,16,7,SAH)
        else:
            for k in (4,9):b(48,12,k,63,12,k+2,CU)
            b(46,6,16,65,6,16,CY)
    tag(a,'双层学校',55,12)
    a.checks+=[('西教室',50,2,7),('东教室',61,2,7),('楼上走廊',56,7,12),('楼上教室',61,7,7)]

def mall(a):
    b,p=a.box,a.put
    wall,stone,paint,trim,infill,slab=SCHEMES[a.r]
    a.rooms.append((77,2,94,15))
    b(77,1,2,94,1,15,TR)
    a.wall(77,2,2,94,10,15,wall)
    for y in [2,7]:
        for i in (77,94):
            for k in (4,8,12):b(i,y+1,k,i,y+2,k+1,WIN)
        for i in [78,82,86,90]:
            b(i,y,15,i+2,y+3,15,GL)
        b(77,y+4,2,94,y+4,15,stone)
        b(77,y+4,15,94,y+4,15,paint)
        for i in (78,89):
            b(i,y,3,i+4,y+1,3,'bookshelf' if i==78 else 'hay_block')
            # Perfume and book stalls face a central atrium.
            for k in (6,9):
                b(i+1,y,k,i+3,y,k,PL)
                for t in (1,3):p(i+t,y+1,k,[CR,'bookshelf','melon','pumpkin'][((i+k+t+y)//2)%4])
            b(i+1,y,12,i+3,y,12,[CU,TC][y==7])
            p(i+1,y+1,12,CR)
            p(i+2,y+4,8,L)
    b(84,2,15,87,5,15,AIR)
    b(84,6,5,87,6,11,AIR)
    a.wall(83,7,5,88,7,11,BAR)
    b(84,7,5,87,7,5,AIR)
    b(84,2,3,85,10,10,AIR)
    stair(a,84,10,2,5)
    b(84,6,3,87,6,5,stone)
    b(83,11,4,88,11,12,GL)
    for k in (4,8,12):b(83,12,k,88,12,k,slab)
    for i in (82,89):b(i,12,4,i,12,12,stone)
    for i in [77,82,89,94]:b(i,2,15,i,11,15,stone)
    for i in range(77,95):b(i,6,16,i,6,17,slab if i%2==0 else SL)
    b(81,10,15,90,11,15,trim)
    for i in [82,84,87,89]:p(i,10,15,L)
    a.wall(77,12,2,94,12,15,slab)
    if a.r=='E':
        for i in (78,90):
            for j in range(3):b(i+j,12+j,15,i+4-j,12+j,15,BR)
    elif a.r=='M':
        for i in [77,81,90,94]:
            b(i,2,17,i,6,17,SB)
            b(max(77,i-1),5,17,min(94,i+1),5,17,SB)
    else:
        b(78,12,15,93,12,15,'yellow_terracotta')
        for i in (78,91):b(i,12,4,i+1,13,6,P)
    tag(a,'天窗商场',86,13)
    a.checks+=[('二层商铺',81,7,7),('商场东廊',90,2,8)]

def car(a,x,z,color):
    b,p=a.box,a.put
    b(x,2,z,x+2,2,z+4,color)
    for i in [x,x+2]:
        for k in [z+1,z+3]:p(i,2,k,K)
        p(i,2,z,L)
        p(i,2,z+4,RT)
    b(x,3,z+1,x+2,3,z+3,WIN)
    b(x,4,z+1,x+2,4,z+3,SL)
    b(x+1,3,z+2,x+1,3,z+2,color)
    p(x+1,2,z,'polished_blackstone')
def parking(a,x,z,places,double):
    b,p=a.box,a.put
    u=x+4*places
    w=z+(15 if double else 10)
    b(x,1,z,u,1,w,P)
    for i in range(x,u+1,4):
        b(i,1,z,i,1,z+4,W)
        if double:b(i,1,w-4,i,1,w,W)
    for i in range(x+2,u,4):
        p(i,1,z,TR)
        if double:p(i,1,w,TR)
    if double:
        b(x-2,1,z+6,x,1,z+9,P)
        car(a,x+1,z,RT)
        car(a,x+5,w-4,CY)
        car(a,x+13,w-4,W)
    else:
        b(u,1,z+5,u+2,1,z+9,P)
        car(a,x+9,z,CY if a.r=='A' else RT)
    # White pixel P on blue, visible from both approaches.
    sx=x+1
    b(sx,2,w,sx,4,w,K)
    b(sx-1,5,w,sx+1,9,w,'blue_concrete')
    b(sx-1,5,w,sx-1,9,w,W)
    for j in (7,9):b(sx-1,j,w,sx+1,j,w,W)
    p(sx+1,8,w,W)
    p(sx,4,w,L)
    tag(a,'商场公共停车场' if double else '社区公共停车场',x+7,z+7)
def circle(a,cx,cz,r,m):
    for i in range(-r,r+1):
        for k in range(-r,r+1):
            if abs(math.hypot(i,k)-r)<.5:a.put(cx+i,1,cz+k,m)
def court(a):
    b,p=a.box,a.put
    b(46,1,28,65,1,42,'red_terracotta')
    b(47,1,29,63,1,41,'orange_terracotta')
    a.wall(47,1,29,63,1,41,W)
    b(55,1,29,55,1,41,W)
    circle(a,55,35,2,W)
    for x,d in [(47,1),(63,-1)]:
        l,h=sorted([x,x+d*4])
        b(l,1,33,h,1,37,CY)
        a.wall(l,1,33,h,1,37,W)
        b(x-d,2,35,x-d,6,35,P)
        b(x,5,34,x,7,36,W)
        p(x,6,35,GL)
        p(x+d,5,35,R)
        p(x+d,4,35,BAR)
    for k in [28,42]:
        for x in (46,65):
            b(x,2,k,x,7,k,BAR)
            p(x,8,k,L)
        for x in (48,59):b(x,2,k,x+3,2,k,'spruce_stairs[facing='+('north' if k==28 else 'south')+']')
    tag(a,'篮球场',55,35)
def pitch(a):
    b,p=a.box,a.put
    for i in range(27,67):
        b(i,1,53,i,1,79,'green_wool' if (i//4)%2 else 'moss_block')
    a.wall(30,1,55,62,1,75,W)
    b(46,1,55,46,1,75,W)
    circle(a,46,65,4,W)
    for x,d in [(30,1),(62,-1)]:
        l,h=sorted([x,x+d*6])
        a.wall(l,1,59,h,1,71,W)
        p(x+d*4,1,65,W)
        l,h=sorted([x,x-d*2])
        for k in [62,68]:
            b(x,2,k,x,5,k,W)
            b(l,5,k,h,5,k,W)
            b(x-d*2,2,k,x-d*2,4,k,BAR)
        b(x,5,62,x,5,68,W)
        b(x-d*2,5,62,x-d*2,5,68,W)
        for k in [63,65,67]:b(x-d*2,2,k,x-d*2,4,k,BAR)
        for k in [55,75]:
            b(x,2,k,x,3,k,F)
            p(x,4,k,Y)
    for x in (28,64):
        for k in (54,76):
            b(x,2,k,x,10,k,P)
            b(x-1,10,k,x+1,11,k,L)
            b(x-1,12,k,x+1,12,k,SH)
    for x in [32,40,49,57]:
        for row in range(2):
            b(x,2,77+row,x+5,2+row,77+row,P)
            b(x,3+row,77+row,x+5,3+row,77+row,'spruce_stairs[facing=south]')
    tag(a,'足球场',46,65)
    a.checks+=[('西球门',30,2,65),('东球门',62,2,65)]
def works(a):
    b,p=a.box,a.put
    wall,stone,paint,trim,infill,slab=SCHEMES[a.r]
    wall={'M':WT,'E':BR,'A':C}[a.r]
    a.rooms.append((77,58,94,77))
    b(76,1,53,95,1,78,P)
    a.wall(77,2,58,94,9,77,wall)
    a.wall(77,2,58,94,3,77,P)
    for i in (77,94):
        for k in range(59,77,4):b(i,5,k,i,7,k+2,GL)
        for k in range(58,78,4):b(i,2,k,i,9,k,P)
    for i in range(79,93,3):
        b(i,5,77,i+1,7,77,GL)
        b(i,6,58,i+1,8,58,GL)
    b(80,2,58,85,6,58,AIR)
    b(89,2,58,91,4,58,AIR)
    b(77,2,62,77,5,65,AIR)
    b(79,7,57,86,7,58,paint)
    b(88,5,57,92,5,58,paint)
    for i in [79,86]:
        b(i,2,58,i,6,58,G)
        for j in (2,4,6):p(i,j,58,Y)
    # Three banks of north lights integrated into a sawtooth roof.
    top={'M':SS,'E':'deepslate_tiles','A':CU}[a.r]
    for k in [58,65,72]:
        for t in range(7):
            j=12-t//2
            if t==0:b(77,10,k,94,11,k,GL)
            for i in (77,94):b(i,9,k+t,i,j,k+t,wall)
            b(77,j,k+t,94,j,k+t,top)
            if t in (1,3,5):b(78,j-1,k+t,93,j-1,k+t,top)
        for i in [80,85,90]:p(i,9,k,L)
        b(77,9,k,94,9,k,G)
    b(77,9,77,94,9,77,wall)
    for i in [80,89]:
        b(i,2,64,i+2,2,73,G)
        b(i+1,3,64,i+1,3,73,DS)
        for k in [65,69,73]:
            b(i,3,k,i,4,k,P)
            p(i+1,3,k,CR if a.r!='E' else I)
            p(i+2,3,k,'blast_furnace[facing=east]')
            p(i,5,k,Y)
    for i in [78,86]:
        a.crates(i,2,75,3,2,2)
    a.crates(90,2,54,3,2,2)
    # Reinforced square smokestack with a dark open throat.
    b(91,2,72,93,12,74,BR)
    for j in range(13,23):
        a.wall(91,j,72,93,j,74,TR if j in (16,20) else BR)
    a.wall(91,23,72,93,23,74,DS)
    p(92,12,73,K)
    for i in (80,85):b(i,1,53,i,1,57,Y)
    tag(a,{'E':'机械厂','M':'椰枣加工厂','A':'粮食加工厂'}[a.r],85,67)
    a.checks+=[('装卸口',82,2,58),('工厂侧门',77,2,63)]

def local(a):
    b,p=a.box,a.put
    if a.r=='M':
        mud(a,1,67,9,77,WT,1,'N',3,True)
        mud(a,11,67,17,77,SB,1,'N',0,True)
    elif a.r=='E':
        gable(a,1,67,8,77,WT,1,'N',0)
        gable(a,10,67,16,77,BR,1,'N',1)
    else:
        fascia(a,1,68,8,77,SS,CY,rust,'N',1,0)
        fascia(a,10,68,16,77,WT,RT,metal,'N',1,1)
    tag(a,'社区门诊',5,72)
    # Illuminated green pharmacy cross and a nursing desk.
    k=68 if a.r=='A' else 67
    b(3,5,k,5,5,k,'lime_concrete')
    b(4,4,k,4,6,k,'lime_concrete')
    b(3,2,75,5,2,75,W)
    b(3,3,75,5,3,75,'cyan_carpet')
    p(5,3,75,'white_carpet')
    p(6,2,75,CR)
    for x,z in [(47,17),(64,17),(76,18),(94,17),(66,29),(66,41),(75,42),(93,43),(2,44),(31,44),(43,52),(60,52),(75,55),(75,75),(19,65),(25,76)]:
        if (x,2,z) not in a.b:light(a,x,z)
    for x,z,h in [(17,55,8),(18,72,8),(26,53,9),(66,52,8),(45,26,9),(91,44,9),(67,4,9),(75,29,8)]:
        if a.r=='M':palm(a,x,z,h)
        else:tree(a,x,z,h,a.r=='A')

def reflect(a,fx,fz):
    if not fx and not fz:return a
    def coord(x,y,z):return (95-x if fx else x,y,79-z if fz else z)
    mirror={}
    if fx:mirror.update(east='west',west='east')
    if fz:mirror.update(north='south',south='north')
    def flip(v):
        m,props=state(v)
        if not props:return v
        vals={mirror.get(n,n):mirror.get(k,k) for n,k in props.items()}
        if vals==props:return v
        return encode(m,vals)
    pal={m:flip(m) for m in set(a.b.values())}
    a.b={coord(*key):pal[m] for key,m in a.b.items()}
    a.paths={coord(x,1,z)[::2]:m for (x,z),m in a.paths.items()}
    a.anchor=[coord(*pos) for pos in a.anchor]
    a.checks=[(name,*coord(x,y,z)) for name,x,y,z in a.checks]
    a.points=[(name,*coord(x,y,z)) for name,x,y,z in a.points]
    a.rooms=[(95-u if fx else x,79-w if fz else z,95-x if fx else u,79-z if fz else w) for x,z,u,w in a.rooms]
    return a
def make(r):
    a=citybase(r)
    school(a)
    mall(a)
    parking(a,78,28,4,True)
    parking(a,3,54,3,False)
    court(a)
    pitch(a)
    works(a)
    local(a)
    # Vanilla places ores and stone patches after structures. Keep raw host rocks out of the pavement.
    protected={'stone':S,'granite':'polished_granite','andesite':P,'diorite':TR}
    for pos,v in list(a.b.items()):
        if pos[1]<=1 and v in protected:a.b[pos]=protected[v]
    a=reflect(a,r=='E',r=='A')
    a.spawn={'M':(71,2,48),'E':(24,2,48),'A':(71,2,31)}[r]
    a.checks.append(('市区路口',*a.spawn))
    return finish(a)
def cities():
    return [make(r) for r in 'MEA']
if __name__=='__main__':
    import export as ex
    import draw
    from package import validate
    for r in 'MEA':
        a=make(r)
        validate(a)
        print(a.id,len(a.b),a.h,{state(m)[0] for m in a.b.values()}-draw.axon.RGB.keys())
        a.points.extend(a.checks)
        ex.walk(a)
