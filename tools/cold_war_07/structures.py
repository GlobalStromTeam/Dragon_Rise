"""North is -Z. Inclusive cuboids, local Y=0 is the underside of each diorama."""
from collections import Counter
from random import Random
from math import hypot

AIR='air'
C='light_gray_concrete'
P='polished_andesite'
A='andesite'
G='gray_concrete'
S='smooth_stone'
D='deepslate_tiles'
I='iron_block'
K='polished_blackstone'
O='green_terracotta'
M='green_concrete'
B='brown_terracotta'
Y='yellow_concrete'
R='red_concrete'
W='white_concrete'
T='cyan_terracotta'
GL='light_blue_stained_glass'
L='sea_lantern'
BAR='iron_bars'
GR='grass_block'
LO='spruce_log'
F='dark_oak_fence'
SL='smooth_stone_slab'
DS='deepslate_tile_slab'
PL='spruce_planks'
CU='waxed_weathered_cut_copper'
SH='polished_andesite_slab'
LE='spruce_leaves[persistent=true]'
CR='barrel[facing=up]'
N='polished_andesite_stairs[facing=north]'
ST='polished_andesite_stairs[facing=south]'
DIR={'north':(0,-1),'south':(0,1),'east':(1,0),'west':(-1,0)}

def state(s):
    key,_,props=s.partition('[')
    return key,dict(f.split('=') for f in props.rstrip(']').split(',') if f)

def encode(key,values):
    return key+('['+','.join(k+'='+v for k,v in sorted(values.items()))+']' if values else '')

class Site:
    def __init__(self,ident,cn,en,w,d,tag,brief,cut,section):
        self.id,self.cn,self.en,self.w,self.d=ident,cn,en,w,d
        self.num=ident.split('_')[0].upper()
        self.tag,self.brief,self.cut,self.section=tag,brief,cut,section
        self.b={}
        self.rng=Random(701+ord(ident[0]))
        self.points=[]
        self.anchor=[]
        self.loot=[]
    @property
    def h(self):
        return max(p[1] for p in self.b)+1
    def put(self,x,y,z,m):
        assert 0<=x<self.w and 0<=y<48 and 0<=z<self.d,(self.id,x,y,z,m)
        if m==AIR: self.b.pop((x,y,z),None)
        else: self.b[x,y,z]=m
    def box(self,x,y,z,u,v,w,m):
        assert x<=u and y<=v and z<=w,(x,y,z,u,v,w,m)
        for i in range(x,u+1):
            for k in range(z,w+1):
                for j in range(y,v+1):
                    self.put(i,j,k,m)
    def wall(self,x,y,z,u,v,w,m):
        self.box(x,y,z,u,v,z,m)
        self.box(x,y,w,u,v,w,m)
        self.box(x,y,z,x,v,w,m)
        self.box(u,y,z,u,v,w,m)
    def ground(self,kind=GR):
        self.box(0,0,0,self.w-1,0,self.d-1,'stone')
        self.box(0,1,0,self.w-1,1,self.d-1,kind)
    def paving(self,x,z,u,w):
        for i in range(x,u+1):
            for k in range(z,w+1):
                m=P if i%6==0 or k%6==0 else self.rng.choice([C]*13+[A,'stone'])
                self.put(i,1,k,m)
    def pine(self,x,y,z,h):
        for dh,r in [(h-5,2),(h-4,2),(h-3,1),(h-2,2),(h-1,1),(h,1),(h+1,0)]:
            for i in range(-r,r+1):
                for k in range(-r,r+1):
                    if abs(i)+abs(k)<=r+int(r>1) and (not (i and k) or self.rng.random()>.19):
                        self.put(x+i,y+dh,z+k,LE)
        self.box(x,y,z,x,y+h-2,z,LO)
        self.put(x,y-1,z,'dirt')
    def stripes(self,x,y,z,u,v,w):
        for i in range(x,u+1):
            for k in range(z,w+1):
                for j in range(y,v+1):
                    self.put(i,j,k,K if (i+k+j)%4<2 else Y)
    def crates(self,x,y,z,dx,dz,h=2):
        for i in range(x,x+dx):
            for k in range(z,z+dz):
                for j in range(y,y+h):
                    self.put(i,j,k,self.rng.choice([CR,CR,PL,'stripped_spruce_wood','spruce_planks','barrel[facing=south]']))
    def pole(self,x,y,z,h,side=-1):
        self.put(x,y,z,P)
        self.box(x,y+1,z,x,y+h,z,BAR)
        self.box(min(x,x+side),y+h,z,max(x,x+side),y+h,z,'chain[axis=x]')
        self.put(x+side,y+h-1,z,L)
        self.put(x+side,y+h,z,DS)
    def marker(self,x,y,z,h):
        for t in range(h):
            self.put(x,y+t,z,R if (t//2)%2 else W)
        self.put(x,y+h,z,'redstone_block')
        self.put(x,y+h+1,z,'lightning_rod')
    def post(self,x,z):
        for j,m in enumerate((K,Y,K,'yellow_carpet')): self.put(x,2+j,z,m)
    def sign(self,x,y,z,ch,m=W):
        glyphs={'0':['111','101','101','101','111'],'7':['111','001','010','010','010'],
                '+':['000','010','111','010','000'],'3':['111','001','111','001','111'],
                '4':['101','101','111','001','001']}
        for j,row in enumerate(reversed(glyphs[ch])):
            for i,pixel in enumerate(row):
                if pixel=='1': self.put(x+i,y+j,z,m)
    def consoles(self,x,y,z,n):
        for i in range(n):
            self.put(x+i,y,z,'smooth_stone')
            self.put(x+i,y+1,z,['observer[facing=south]','black_concrete','note_block[instrument=basedrum]','gray_concrete'][i%4])
            if i%2==1: self.put(x+i,y,z+1,'spruce_stairs[facing=south]')
    def fix_connections(self):
        for (x,y,z),m in list(self.b.items()):
            if m not in [BAR,F]: continue
            props={}
            for name,(dx,dz) in DIR.items():
                other=self.b.get((x+dx,y,z+dz),AIR).split('[')[0]
                ok=other not in (AIR,'grass','fern','chain','lantern','lightning_rod',BAR if m==F else F) and not other.endswith(('_carpet','_slab'))
                if other.endswith('_stairs') and dx: ok=False
                props[name]=str(ok).lower()
            self.b[x,y,z]=encode(m,props)
    def finish(self):
        for (x,y,z),m in list(self.b.items()):
            if m in ('grass','fern') and self.b.get((x,y-1,z)) not in (GR,'dirt','coarse_dirt','moss_block'):
                self.put(x,y,z,AIR)
        self.fix_connections()
        self.loot=sorted(p for p,m in self.b.items() if m.startswith('barrel'))
        return self

def hangar():
    a=Site('h01_hangar','拱顶维修机库','HARDENED HANGAR',47,43,'夺取飞行记录仪','沿黄线进入机库，登上西侧检修台。取回记录仪后，穿过值班室从东门撤离。',4,18)
    p,b=a.put,a.box
    a.ground()
    a.paving(1,1,43,42)
    b(0,1,36,46,1,42,'stone')
    for i in [7,8,30,31]:
        b(i,1,34,i,1,42,W if i in [7,31] else P)
    for k in range(6,43):
        p(19,1,k,Y)
        if k%4<=1:
            for i in (11,27): p(i,1,k,W)
    for i in range(12,27):
        if i!=19: p(i,1,12,W)
    for i in (6,32): b(i,1,5,i,1,33,Y)
    for i in range(3,36):
        dist=abs(i-19)
        top=[16,16,16,16,16,16,15,15,15,14,14,13,12,11,10,8,6][dist]
        b(i,2,3,i,top,3,C)
        b(i,2,33,i,top,33,C)
        for k in range(3,34):
            rib=(k-3)%5==0
            if dist>=15: b(i,2,k,i,top,k,P if rib else T)
            p(i,top,k,P if rib else O)
            if dist in [15,14,13,12,11,9,6]: p(i,top-1,k,P if rib else O)
            if rib:
                p(i,top+1,k,S)
                if dist>=14: b(i,2,k,i,top,k,P)
            elif dist in [3,4] and k not in [4,32]:
                p(i,top,k,GL)
            if rib and dist==7 and k not in [3,33]:
                b(i,13,k,i,14,k,'chain')
                p(i,12,k,L)
    for k in (3,8,13,18,23,28,33):
        for i in (2,36):
            b(i,2,k,i,7,k,C)
            b(i,2,k,i,3,k,G)
            p(i,8,k,SH)
    # Wide portal, olive sliding leaves and tracking beam.
    b(9,2,33,29,10,33,AIR)
    for i in (*range(4,10),*range(29,35)):
        height=9 if i in (4,34) else 10
        b(i,2,34,i,height,34,O if i%3 else M)
        b(i,4,34,i,4,34,W)
        p(i,8,34,GL)
        if i in (9,29): a.stripes(i,2,34,i,9,34)
    b(7,11,34,31,11,34,G)
    b(7,11,35,31,11,35,DS)
    for i in (9,13,19,25,29): p(i,10,35,L)
    b(14,12,34,24,16,34,T)
    a.sign(16,12,34,'0')
    a.sign(20,12,34,'7')
    for i in (8,30):
        for k in (36,40): a.post(i,k)
    # Travelling crane, unsupported hook is attached to the travelling carriage.
    for i in (9,29):
        b(i,10,5,i,10,31,D)
        for k in range(8,30,5): b(i,2,k,i,9,k,T)
    b(9,11,19,29,11,20,Y)
    for i in (10,11,16,17,24,25,28): p(i,11,20,K)
    b(21,10,19,22,10,20,K)
    b(21,7,20,21,9,20,'chain')
    p(21,6,20,Y)
    p(22,6,20,K)
    # Inspection mezzanine and access stairs.
    b(5,6,5,11,6,14,P)
    b(11,7,5,11,7,14,BAR)
    b(8,7,14,10,7,14,BAR)
    for k in (5,14): b(10,2,k,10,5,k,T)
    for n in range(5):
        if n: b(6,2,19-n,7,1+n,19-n,T)
        b(6,2+n,19-n,7,2+n,19-n,N)
    a.consoles(6,7,6,4)
    p(7,7,10,CR)
    a.crates(5,2,23,3,4,2)
    a.crates(30,2,26,3,4,3)
    a.crates(24,2,5,4,2,2)
    b(15,2,3,18,5,3,AIR)
    b(14,6,3,19,6,3,Y)
    b(15,1,0,18,1,3,P)
    # Dispatch annex and attached compressor bank.
    a.wall(34,2,10,44,6,25,C)
    b(34,7,10,45,7,26,D)
    b(35,8,11,44,8,25,SH)
    for k in range(12,24):
        if k%4!=0: b(44,4,k,44,5,k,GL)
    b(37,4,25,42,5,25,GL)
    b(33,2,16,36,4,18,AIR)
    b(44,2,20,44,4,22,AIR)
    b(44,1,20,46,1,22,P)
    a.consoles(37,2,11,6)
    b(38,2,19,40,2,20,PL)
    for k in (13,22): p(40,6,k,L)
    for k in (12,16):
        b(38,8,k,41,9,k+2,T)
        b(39,10,k,40,10,k+2,'iron_trapdoor[half=bottom]')
    a.marker(43,8,24,5)
    for k in (27,31):
        b(37,2,k,40,4,k+2,O)
        b(37,3,k,40,3,k+2,W)
        b(38,5,k,39,5,k+2,SH)
    a.pole(42,2,36,7)
    a.pole(3,2,38,7,1)
    a.pine(43,2,5,7)
    a.points=[('滑轨大门',19,2,35),('吊车工位',21,2,20),('西侧检修台',7,7,11),('值班室',39,2,17),('东侧出口',45,2,21)]
    a.anchor=[(19,2,42),(16,2,0)]
    return a.finish()


def shelter():
    a=Site('b02_shelter','覆土防空洞','CIVIL DEFENCE SHELTER',43,41,'恢复地下广播','从南口进入，在西机房恢复供电。沿横廊到东侧电台发送信号，再走北梯返回地表。',3,16)
    p,b=a.put,a.box
    a.ground()
    # Sculpted mound, with a solid envelope around the playable middle.
    for x in range(1,42):
        for z in range(1,39):
            dx,dz=max(0,abs(x-21)-13),max(0,abs(z-17)-10)
            v=hypot(dx,dz)
            y=max(1,round(9.4-v*1.14+a.rng.uniform(-.58,.58)))
            if 7<=x<=35 and 6<=z<=28: y=max(8,y)
            if y>1:
                b(x,1,z,x,y-1,z,'dirt' if y<=3 else 'stone')
                p(x,y-1,z,'dirt')
                p(x,y,z,a.rng.choice([GR]*12+['coarse_dirt','moss_block']))
            if a.rng.random()<.075: p(x,y+1,z,a.rng.choice(['grass','fern']))
    b(6,1,6,36,7,28,C)
    b(7,2,7,35,6,27,AIR)
    b(7,1,7,35,1,27,S)
    a.wall(7,2,7,35,2,27,T)
    a.wall(7,3,7,35,3,27,O)
    # Two side wings with a cross passage and a central operations gallery.
    for x in (16,26):
        b(x,2,7,x,6,27,C)
        b(x,2,7,x,3,27,T)
        for k in (10,16,23): b(x,2,k,x,5,k+1,AIR)
    for z in (14,19):
        for x in (7,27):
            b(x,2,z,x+8,6,z,P)
            b(x+3,2,z,x+5,4,z,AIR)
    for k in range(8,27,4):
        for x in (11,21,31): p(x,6,k,L)
        for x in (17,25): b(x,2,k,x,6,k,P)
        b(18,6,k,24,6,k,P)
        p(21,6,k,L)
    for k in (9,12):
        b(9,2,k,13,3,k,G)
        for i in range(9,14,2): p(i,3,k,'blast_furnace[facing=south]')
        b(9,4,k,13,4,k,'chain[axis=x]')
        b(8,2,k,8,6,k,'waxed_exposed_copper')
    b(19,2,15,23,2,18,PL)
    b(20,3,16,22,3,17,'cyan_carpet')
    for z in (15,18): p(18,2,z,'dark_oak_stairs[facing=west]')
    a.consoles(28,2,8,6)
    b(34,2,9,34,4,12,T)
    p(33,2,12,CR)
    for x in (8,12,28,32):
        for y in [2,4]:
            b(x,y,21,x+1,y,24,'spruce_slab[type=top]')
            b(x,y+1,21,x+1,y+1,23,'green_carpet')
            b(x,y+1,24,x+1,y+1,24,'white_carpet')
        for k in (21,24): b(x,2,k,x,4,k,F)
    a.crates(8,2,26,3,2,2)
    # Projecting splayed portal with diagonal hazard bands.
    b(14,1,28,28,9,35,AIR)
    b(14,1,28,28,7,34,P)
    b(18,2,27,24,5,35,AIR)
    b(14,6,34,28,7,35,C)
    b(14,8,33,28,8,35,SH)
    b(14,4,34,17,4,35,R)
    b(25,4,34,28,4,35,R)
    b(18,6,35,24,6,35,G)
    for x in [18,21,24]: p(x,6,35,L)
    for x in (17,25):
        a.stripes(x,2,35,x,5,35)
        b(x,2,30,x,5,32,O)
    for n in range(4):
        for x in (14-n,28+n):
            b(x,2,34+n,x,6-n,35+n,P)
            b(x,7-n,34+n,x,7-n,35+n,SL)
    b(14,1,29,28,1,40,P)
    b(18,1,28,24,1,40,C)
    for x in [18,24]: b(x,1,29,x,1,40,Y)
    for x in [15,27]: a.post(x,38)
    b(19,2,31,19,5,31,O)
    b(23,2,31,23,5,31,O)
    b(19,3,31,19,3,31,W)
    b(23,3,31,23,3,31,W)
    b(11,7,29,16,7,32,P)
    b(11,8,32,16,12,32,O)
    a.sign(12,8,32,'+',W)
    b(11,13,32,16,13,32,DS)
    # Walk up through a separate escape pavilion on the north slope.
    b(18,2,1,24,12,12,AIR)
    b(18,2,2,24,9,6,P)
    b(18,7,2,24,11,8,C)
    b(18,12,2,24,12,8,D)
    b(19,2,4,23,11,11,AIR)
    b(19,10,2,23,11,4,AIR)
    b(19,2,1,23,9,4,P)
    for n in range(8):
        if n: b(20,2,12-n,22,1+n,12-n,P)
        b(20,2+n,12-n,22,2+n,12-n,N)
    b(19,9,1,19,9,9,P)
    b(23,9,1,23,9,9,P)
    b(18,10,8,18,11,8,R)
    b(24,10,8,24,11,8,R)
    for k in (2,3): b(19,10,k,23,12,k,AIR)
    b(19,10,1,19,10,1,BAR)
    b(23,10,1,23,10,1,BAR)
    b(19,12,1,23,12,4,C)
    b(18,13,1,24,13,8,SH)
    # Roof exhausts, radiator housings and a tapering signal mast.
    for x,z in [(9,11),(9,18),(29,24),(33,24)]:
        b(x-1,8,z-1,x+1,10,z+1,P)
        b(x-1,11,z-1,x+1,11,z+1,D)
        b(x-1,12,z-1,x+1,12,z+1,SL)
        b(x,11,z+1,x,11,z+1,BAR)
    b(27,8,11,33,10,17,P)
    for x in (28,32):
        for z in (12,16):
            b(x,11,z,x,12,z,G)
            b(x,13,z,x,16,z,BAR)
            b((x+30)//2,17,(z+14)//2,(x+30)//2,20,(z+14)//2,BAR)
    for y in (13,16):
        a.wall(28,y,12,32,y,16,R if y==16 else W)
    for z in (13,15): b(28,16,z,32,16,z,R)
    a.wall(29,17,13,31,17,15,R)
    a.wall(29,20,13,31,20,15,W)
    a.marker(30,20,14,6)
    for y in (22,24): b(28,y,14,32,y,14,'iron_bars')
    for x,z,h in [(5,25,7),(9,30,7),(4,10,6),(36,31,7),(38,20,6),(12,5,6),(34,7,6)]:
        top=max(y for i,y,k in a.b if i==x and k==z and y<=10 and a.b[i,y,k] not in ('grass','fern'))
        a.pine(x,top+1,z,h)
    a.pole(29,2,39,6)
    a.points=[('南侧闸门',21,2,34),('西机房',11,2,11),('地图桌',21,2,19),('无线电室',31,2,11),('北侧楼梯',21,2,13)]
    a.anchor=[(21,2,40),(21,10,1)]
    return a.finish()


def range_site():
    a=Site('r03_range','野外训练靶场','TRAINING RANGE',39,48,'回收靶场成绩册','从器材棚沿东侧小路登上裁判塔。取得成绩册后，绕过最远处的靶板，走西侧缺口离场。',3,11)
    p,b=a.put,a.box
    a.ground()
    # Terraced earthworks, old sleepers, broken-up sand and footpaths.
    for x in range(39):
        for z in range(1,36):
            if 4<=x<=28:
                p(x,1,z,a.rng.choice(['dirt_path','coarse_dirt','dirt','dirt','gravel','dirt_path',GR,GR,GR]))
            if 31<=x<=34: p(x,1,z,a.rng.choice(['gravel','gravel','andesite','dirt_path']))
            if (11<=z<=15 and x<5) or z>33: continue
            h=max(0,6-abs(z-4)*2 if x<=29 else 0,4-abs(x-2)*2,4-abs(x-29)*2)
            if h:
                b(x,2,z,x,h+1,z,'dirt')
                p(x,h+1,z,GR)
                if h>=4 and (x==29 or x==2): p(x,h+2,z,'spruce_log[axis=z]')
            elif x>34 and a.rng.random()<.2: p(x,2,z,'fern')
    b(4,2,6,27,6,6,'stripped_spruce_log')
    for x in range(4,28,4): b(x,2,7,x,6,7,'dark_oak_log')
    b(4,7,6,27,7,6,'spruce_slab')
    for x in (6,11,16,21,26):
        b(x,1,9,x,1,34,'dirt_path')
        for z in range(11,34,4): p(x+2,1,z,W)
    for x,z in [(6,14),(11,21),(16,10),(21,17),(26,12)]:
        b(x-1,2,z,x+1,2,z,'spruce_slab')
        for i in [x-1,x+1]: b(i,2,z,i,3,z,F)
        b(x-1,4,z,x+1,6,z,W)
        b(x-1,6,z,x+1,6,z,R)
        p(x,5,z,'target')
        b(x-1,7,z,x+1,7,z,DS)
    for z in (20,26):
        for x in [6,16,26]:
            if z==20 and x==16: continue
            b(x-1,2,z,x+1,2,z,'mud_bricks')
            p(x+1,3,z,'mud_brick_slab')
    for z in (11,19,27):
        for x in (4,28):
            b(x,2,z,x,4,z,W)
            p(x,3,z,R)
    # Covered firing line and an attached equipment room.
    a.paving(2,34,36,46)
    for z in (34,40):
        b(3,1,z,28,1,z,Y)
        for x in [4,9,14,19,24,28]:
            b(x,2,z,x,6,z,T)
            p(x,2,z,P)
            p(x,5,z,W)
    for x in [4,9,14,19,24,28]:
        b(x,2,35,x,3,38,PL)
        b(x,4,35,x,4,38,'spruce_slab')
        b(x,6,34,x,6,40,T)
    for x in [6,11,16,21,26]:
        b(x-1,2,35,x+1,2,35,'spruce_slab[type=top]')
        p(x,6,37,L)
        p(x,1,38,W)
    for z in range(33,42):
        y=7+(1 if z<37 else 0)
        b(2,y,z,29,y,z,O if z%3 else M)
        for x in range(3,30,5): p(x,y+1,z,DS)
    b(2,7,41,29,7,41,T)
    for x in (6,11,16,21,26): p(x,7,41,Y)
    a.wall(2,2,40,11,5,46,C)
    b(2,3,46,11,3,46,O)
    b(5,2,46,7,4,46,AIR)
    b(8,2,40,10,4,40,AIR)
    b(11,2,42,11,4,44,AIR)
    b(1,6,40,12,6,47,D)
    a.crates(3,2,41,3,3,2)
    p(8,5,43,L)
    # Raised, fully walkable judge's box with an external flight of stairs.
    for x in (30,36):
        for z in (28,35):
            b(x,2,z,x,8,z,P)
            b(x,2,z,x,3,z,T)
    b(29,8,27,37,8,36,G)
    a.wall(30,9,28,36,12,35,GL)
    a.wall(30,9,28,36,9,35,W)
    for x in (30,33,36):
        for z in (28,35): b(x,9,z,x,12,z,O)
    b(29,13,27,37,13,36,O)
    b(29,14,27,37,14,36,DS)
    b(32,9,35,33,11,35,AIR)
    b(31,8,36,34,8,37,P)
    for n in range(7):
        b(32,2+n,44-n,33,2+n,44-n,N)
        for x in (31,34):
            p(x,2+n,44-n,T)
            p(x,3+n,44-n,BAR)
    a.consoles(31,9,29,5)
    p(35,9,33,CR)
    a.marker(35,14,29,6)
    b(36,18,29,38,19,29,R)
    for x,z in [(3,7),(29,7),(37,18),(37,24),(2,30)]: a.pole(x,7 if x in [2,29] else 4 if x==3 else 2,z,5,1 if x<10 else -1)
    for z in (5,14,27): a.pine(36,2,z,7)
    for x in [4,14,26]: a.post(x,45)
    a.points=[('器材棚',7,2,43),('五席射棚',17,2,38),('裁判塔',33,9,33),('远端靶板',16,2,12),('西侧缺口',2,2,13)]
    a.anchor=[(6,2,47),(0,2,13)]
    return a.finish()


def warehouse():
    a=Site('w04_depot','锯齿顶军需仓库','QUARTERMASTER DEPOT',46,39,'核对失踪的货箱','先上东侧夹层查找货单，再进西货架区核对封箱编号。带着货单从北侧收货门离开。',4,15)
    p,b=a.put,a.box
    a.ground()
    a.paving(0,1,45,38)
    b(0,1,30,45,1,38,'stone')
    for i in (4,13,17,26,30,39): b(i,1,28,i,1,36,W)
    for i in range(0,46,3): b(i,1,37,min(i+1,45),1,37,Y)
    a.wall(3,2,3,38,10,27,'bricks')
    a.wall(3,2,3,38,3,27,T)
    a.wall(3,9,3,38,9,27,S)
    # Three asymmetrical northlight roof bays, with steel ribs and toothed gables.
    for i in range(3):
        start=3+i*12
        for n in range(12):
            x=start+n
            y=15-n//2
            for z in [3,27]:
                b(x,10,z,x,y,z,'bricks')
                if 2<=n<=7: b(x,10,z,x,11,z,GL)
                if n in (4,7): b(x,10,z,x,11,z,T)
            if n==0:
                b(x,10,3,x,15,27,GL)
                for k in range(3,28,4): b(x,10,k,x,15,k,T)
            for z in range(2,29):
                p(x,y+1,z,DS if n%2 else T if (z-2)%6==0 or n==0 else D)
                if (z-3)%6==0: p(x,9,z,T)
            if n in (2,6,10):
                for z in (8,16,23):
                    b(x,10,z,x,y,z,'chain')
                    p(x,9,z,L)
        for z in (3,27):
            b(start,2,z,start,10,z,P)
            b(start+11,2,z,start+11,10,z,P)
        # Open loading doors with staggered steel shutters.
        b(start+2,2,27,start+9,7,27,AIR)
        b(start+2,8,27,start+9,8,27,CU)
        for x in (start+1,start+10):
            a.stripes(x,2,28,x,6,28)
            p(x,7,28,L)
        b(start+1,7,28,start+10,7,30,T)
        b(start+1,8,28,start+10,8,30,SH)
        b(start+4,7,30,start+6,7,30,[Y,W,R][i])
        b(start+2,1,26,start+9,1,26,Y)
        for x in [start+1,start+10]: a.post(x,31)
    for x in (3,38):
        for z in range(4,27):
            if z%6==3: b(x,2,z,x,10,z,P)
            elif z%6!=2: b(x,6,z,x,8,z,GL)
    b(17,2,3,24,7,3,AIR)
    b(17,1,0,24,1,3,P)
    b(16,7,2,25,7,2,T)
    b(38,2,20,38,5,22,AIR)
    # Racking with separate bays, cross aisle and a through lane.
    for x in (6,12,24):
        for z in (6,16):
            for i in (x,x+2):
                for k in (z,z+6): b(i,2,k,i,8,k,T)
            for j in (2,5,8):
                b(x,j,z,x+2,j,z+6,'cut_copper' if j!=8 else O)
                if j<8:
                    a.crates(x,j+1,z+1,3,2,2)
                    a.crates(x,j+1,z+4,3,2,1 if z==16 and j==5 else 2)
    for z in range(3,27):
        for x in (16,22):
            p(x,1,z,Y)
    b(29,6,4,37,6,17,P)
    a.wall(29,7,4,37,9,12,GL)
    a.wall(29,7,4,37,7,12,O)
    b(30,7,12,32,9,12,AIR)
    b(29,10,4,37,10,12,T)
    b(29,7,13,29,7,17,BAR)
    b(33,7,17,37,7,17,BAR)
    for n in range(5):
        b(30,2+n,22-n,32,2+n,22-n,N)
        p(33,2+n,22-n,T)
        p(33,3+n,22-n,BAR)
    for k in (4,12,17): b(29,2,k,29,5,k,T)
    a.consoles(31,7,5,5)
    p(36,7,10,CR)
    a.crates(31,2,6,5,3,3)
    a.crates(33,2,12,3,4,2)
    a.crates(2,2,32,3,3,2)
    a.crates(28,2,32,4,3,2)
    # Forklift with mast, forks, counterweight, roll cage and beacon.
    for x in (10,13):
        for z in (29,32): p(x,2,z,K)
    b(11,2,29,12,2,32,G)
    b(10,3,29,13,3,32,Y)
    b(10,4,29,13,4,29,Y)
    b(11,4,30,12,4,30,'polished_blackstone_stairs[facing=north]')
    for x in (10,13):
        b(x,4,30,x,5,30,BAR)
        b(x,4,32,x,7,32,G)
        p(x,6,31,Y)
        b(x,2,33,x,2,35,DS)
    b(10,6,30,13,6,32,Y)
    p(10,7,30,'lantern')
    # Boiler house, a banded flue, and outdoor pipe rack.
    a.wall(38,2,5,44,6,15,'bricks')
    b(38,7,4,45,7,16,T)
    b(39,8,5,44,8,15,SH)
    b(40,2,15,42,5,15,AIR)
    b(44,4,10,44,5,13,GL)
    for y in range(6,23):
        for x in range(40,45):
            for z in range(5,10):
                r=abs(x-42)+abs(z-7)
                if r<=(3 if y<12 else 2) and (y<12 or max(abs(x-42),abs(z-7))<=1):
                    p(x,y,z,D if y==22 else W if y in [13,14,18,19] else R if y>11 else 'bricks')
    p(42,23,7,'redstone_block')
    for z in (18,24,30):
        b(42,2,z,42,5,z,T)
    b(42,6,15,42,6,30,'waxed_exposed_copper')
    b(42,5,30,42,6,30,'waxed_exposed_copper')
    a.pole(39,2,35,7)
    a.pole(2,2,30,7,1)
    a.points=[('中央装卸门',20,2,29),('夹层办公室',33,7,10),('西货架区',10,2,14),('锅炉房',41,2,13),('北收货门',20,2,3)]
    a.anchor=[(20,2,38),(20,2,0),(38,2,21)]
    return a.finish()

def sites():
    from expansion import collection
    from desert import desert_collection
    return collection()+desert_collection()
