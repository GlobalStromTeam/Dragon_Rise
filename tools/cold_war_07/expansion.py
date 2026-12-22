"""Faction architecture and the turf-covered special. Java Edition 1.20.1."""
from structures import *
from math import sin,cos

BLUE='blue_terracotta'
NAVY='blue_concrete'
BR='bricks'
RED='red_terracotta'
CREAM='white_terracotta'
ROOF='deepslate_bricks'
STEEL='polished_deepslate'
DARK='dark_oak_planks'
BIRCH='birch_planks'
EAST='polished_andesite_stairs[facing=east]'
WEST='polished_andesite_stairs[facing=west]'

def flag(a,x,z,h=11,y=2):
    a.box(x,y,z,x,y+1,z,P)
    a.box(x,y+2,z,x,y+h,z,BAR)
    a.put(x,y+h+1,z,'lightning_rod')
    for i in range(7):
        for j in range(5):
            m=NAVY
            if i==3 or (j==2 and 1<=i<=5): m=W if (i,j)!=(3,2) else NAVY
            a.put(x+1+i,y+h-j,z,m)

def bunks(a,x,y,z,count,bedding='green_carpet'):
    p,b=a.put,a.box
    for j in range(count):
        k=z+j*4
        for i in [0,2]:
            b(x,y+i,k,x+1,y+i,k+2,'spruce_slab[type=top]')
            b(x,y+i+1,k,x+1,y+i+1,k+1,bedding)
            b(x,y+i+1,k+2,x+1,y+i+1,k+2,'white_carpet')
        for end in [k,k+2]: b(x,y,end,x,y+2,end,F)
        p(x,y,k+3,CR)

def table(a,x,y,z,n):
    a.box(x,y,z,x+n-1,y,z,PL)
    for i in range(0,n,2):
        a.put(x+i,y,z-1,'spruce_stairs[facing=north]')
        a.put(x+i,y,z+1,'spruce_stairs[facing=south]')

def cabins():
    a=Site('n05_nato_barracks','双列拱棚军营','NATO   /   BARRACKS',46,43,'寻找失联巡逻队','从门岗取走点名册，分别搜查两排宿舍。在北侧餐厅找到留下的便条，穿过后门归队。',4,18)
    p,b=a.put,a.box
    a.ground()
    a.paving(2,2,43,37)
    a.paving(18,36,27,42)
    for start in (3,30):
        for i,ht in enumerate([5,7,8,9,10,10,10,10,10,9,8,7,5]):
            x=start+i
            for z in (13,33):
                b(x,2,z,x,ht,z,O)
                b(x,2,z,x,2,z,T)
            for z in range(13,34):
                if i in [0,12]: b(x,2,z,x,5,z,O)
                rib=(z-13)%5==0
                b(x,ht-(1 if i in [1,11] else 0),z,x,ht,z,T if rib else O)
                if rib:p(x,ht+1,z,SH)
                if i in [0,12] and (z-13)%5 in (2,3): b(x,4,z,x,5,z,GL)
        for z in (13,33): b(start+5,2,z,start+7,5,z,AIR)
        b(start+4,6,34,start+8,6,34,DS)
        b(start+4,7,33,start+8,7,33,NAVY)
        p(start+6,7,33,W)
        for x in (start+2,start+9): b(x,4,33,x+1,5,33,GL)
        for x in (start+2,start+9): bunks(a,x,2,15,4)
        for z in (16,21,26,31):
            b(start+6,8,z,start+6,9,z,'chain')
            p(start+6,7,z,L)
        for z in (17,28):
            b(start+3,10,z,start+3,12,z,G)
            p(start+3,13,z,DS)
    a.wall(5,2,2,40,6,10,C)
    b(4,7,1,41,7,11,T)
    b(5,8,2,40,8,10,SH)
    for z in (2,10):
        b(6,5,z,39,5,z,GL)
        for x in range(6,40,4): b(x,2,z,x,6,z,P)
        b(21,2,z,24,5,z,AIR)
    for x in [8,15,25,32]: table(a,x,2,6,5)
    b(21,1,0,24,1,2,P)
    for z in (16,21,26,31):
        for x in (17,20,25,28): b(x,1,z,x+1,1,z,W)
    flag(a,19,12,13)
    a.wall(29,2,36,36,5,41,O)
    b(29,4,41,36,4,41,GL)
    b(29,2,38,29,4,39,AIR)
    b(28,6,35,37,6,42,T)
    b(30,6,42,35,6,42,NAVY)
    a.consoles(31,2,37,3)
    for x in [1,44]:
        b(x,2,3,x,3,40,BAR)
    for x,u in ((1,17),(37,44)): b(x,2,41,u,3,41,BAR)
    for x in (17,27): a.post(x,39)
    for x in (4,40): a.pine(x,2,38,7)
    a.pole(16,2,35,7,1)
    a.pole(28,2,26,7)
    a.points=[('门岗',30,2,39),('集合区',22,2,25),('西宿舍',9,2,25),('东宿舍',36,2,20),('餐厅',22,2,7)]
    a.anchor=[(22,2,42),(22,2,0)]
    return a.finish()

def hills():
    a=Site('x01_grass_hangar','草坡伪装机库','SPECIAL   /   TURF-COVERED HANGAR',48,48,'转移封存机体','从草坡下的南门进入，沿侧廊到北端控制室。在西侧机位找到封存记录，再从东侧便门撤离。',4,23)
    b,p=a.box,a.put
    a.ground()
    # The soil seal follows a broad concrete vault. Every topmost cell above the
    # vault and the flanks is turf, foliage or a tuft of grass. No exposed roof.
    for x in range(48):
        for z in range(48):
            dx=abs(x-23.5)
            h=min(14.6+.72*sin(x*.44+z*.23)+.46*cos(z*.55-x*.16),
                  2+1.24*min(x,47-x)+.74*sin(z*.28+x*.19),
                  1+1.34*z+.68*cos(x*.36),1+1.54*(47-z)+.85*sin(x*.48))
            rr=hypot(max(0,dx-11),max(0,abs(z-23)-12))
            h=min(h,15-rr*.98+.55*sin(z*.5))
            j=max(1,round(h+a.rng.uniform(-.21,.21)))
            if 10<=x<=37 and 9<=z<=38: j=max(j,13 if dx<11 else 12)
            if 12<=x<=35 and z==39: j=max(j,12)
            if z>=40 and dx<10: j=1
            if j>2: b(x,1,z,x,j-2,z,'stone')
            if j>1: p(x,j-1,z,'dirt')
            p(x,j,z,GR if a.rng.random()>.12 else 'moss_block')
            if a.rng.random()<.145: p(x,j+1,z,a.rng.choice(['grass','grass','fern']))
    b(10,1,9,37,10,38,P)
    b(11,2,10,36,9,37,AIR)
    b(12,10,11,35,10,37,AIR)
    b(13,11,11,34,11,37,S)
    b(11,1,10,36,1,37,C)
    for k in (12,18,24,30,36):
        for i in (11,36): b(i,2,k,i,9,k,T)
        for i in (12,35):
            b(i,8,k,i,10,k,P)
            p(i,7,k,L)
        b(13,10,k,34,10,k,P)
        for i in (17,23,30): p(i,10,k,L)
    for x in (15,32):
        for z in range(11,38):
            if z%4<2:p(x,1,z,W)
    for z in range(13,48):
        p(23,1,z,Y)
    # South apron and heavily recessed sliding portal.
    b(12,1,38,35,10,39,T)
    b(14,2,38,33,9,39,AIR)
    b(14,1,38,33,1,47,C)
    for x in (14,33): a.stripes(x,2,39,x,9,39)
    for x in (12,13,34,35):
        b(x,2,39,x,9,39,O)
        b(x,4,39,x,4,39,W)
    for x in (16,20,27,31): p(x,10,39,L)
    for z in range(40,48):
        for x in range(14,34):
            if a.b.get((x,2,z)) in ('fern','grass'): p(x,2,z,AIR)
            if x in (15,32):p(x,1,z,W)
    b(23,1,38,23,1,47,Y)
    for n in range(7):
        for x in (13,34):
            b(x,2,40+n,x,8-n,40+n,P)
            p(x,9-n,40+n,GR)
            p(x,10-n,40+n,AIR)
    # Recessed control booth at the back, plus a pedestrian passage under the east bank.
    a.wall(13,2,10,22,5,15,T)
    b(13,6,10,22,6,15,S)
    b(15,4,15,21,5,15,GL)
    b(20,2,15,21,4,15,AIR)
    a.consoles(14,2,11,5)
    p(18,5,13,L)
    a.crates(12,2,19,2,4,2)
    a.crates(33,2,26,3,3,2)
    b(36,1,19,45,5,23,P)
    b(36,2,20,47,4,22,AIR)
    b(36,1,20,47,1,22,C)
    for x in range(38,46):
        for z in range(19,24):
            high=max(y for i,y,k in a.b if i==x and k==z and a.b[i,y,k] not in ['grass','fern'])
            if high<=5:
                p(x,high+1,z,GR)
    for x in [38,43]:p(x,5,21,L)
    b(46,2,20,47,6,22,AIR)
    a.points=[('南侧滑门',23,2,39),('主机位',23,2,26),('北端控制室',19,2,13),('西侧机位',15,2,22),('东侧便门',42,2,21)]
    a.anchor=[(23,2,47),(47,2,21)]
    return a.finish()


def red_hangar():
    a=Site('s01_ussr_hangar','红砖重型机库','USSR   /   HEAVY HANGAR',47,43,'寻找试飞胶卷','穿过高窗下的滑轨门，沿机位东侧进入塔楼。上楼取出胶卷，从机库后面的牵引门撤离。',4,17)
    p,b=a.put,a.box
    a.ground()
    a.paving(1,2,45,42)
    a.wall(2,2,3,35,13,33,BR)
    for x in (2,35):
        for k in range(3,34):
            b(x,2,k,x,4,k,RED)
            if (k-3)%5==0:
                b(x,2,k,x,14,k,P)
                b(x-1 if x==2 else x+1,2,k,x-1 if x==2 else x+1,7,k,P)
            else: b(x,9,k,x,11,k,GL)
    for x in range(2,36):
        y=14+min(x-2,35-x)//5
        for k in (3,33): b(x,11,k,x,y,k,BR)
        b(x,y,2,x,y,34,ROOF)
        for k in (3,9,15,21,27,33):
            p(x,y+1,k,T)
            b(x,12,k,x,12,k,STEEL)
        if x in [13,14,22,23]:
            for k in range(5,32):
                if k%6!=3: p(x,y,k,GL)
    for x in (7,30):
        b(x,10,5,x,10,31,T)
        for z in (7,15,23,31):
            b(x,2,z,x,9,z,P)
            p(x,8,z+1,L)
    b(7,11,16,30,11,17,Y)
    b(18,10,17,20,10,17,K)
    b(19,7,17,19,9,17,'chain')
    b(8,2,33,29,10,33,AIR)
    b(8,11,34,29,11,34,RED)
    for x in [2,30]:
        b(x,2,34,x+5,10,34,M)
        for i in range(x,x+6,2): b(i,2,34,i,10,34,O)
        b(x,4,34,x+5,4,34,W)
        b(x,8,34,x+5,8,34,GL)
    b(2,11,34,35,11,34,CREAM)
    for x in (3,8,13,18,23,28,33):
        h=13+min(x-2,35-x)//5
        b(x,12,34,x+1,h,34,BR)
        b(x,h+1,34,x+1,h+1,34,SL)
        if x<33:
            b(x+2,12,33,x+4,13,33,GL)
            b(x+2,14,33,x+4,14,33,CREAM)
    for x in [9,12,25,28]: p(x,10,34,L)
    b(16,2,3,21,6,3,AIR)
    b(16,1,0,21,1,2,C)
    for x in (11,26): b(x,1,6,x,1,42,W)
    for z in range(9,42,4): b(18,1,z,19,1,z+1,Y)
    a.crates(3,2,6,3,5,3)
    a.crates(31,2,25,3,4,2)
    a.wall(35,2,8,44,12,22,BR)
    b(35,7,8,44,7,22,P)
    b(35,2,17,36,5,19,AIR)
    b(44,2,16,44,5,18,AIR)
    for i in range(6):
        if i: b(40,2,19-i,41,1+i,19-i,P)
        b(40,2+i,19-i,41,2+i,19-i,N)
    b(40,7,14,41,7,19,AIR)
    b(40,7,14,41,7,14,N)
    for z in [8,22]:
        for y in (4,10): b(37,y,z,42,y+1,z,GL)
    b(44,10,10,44,11,20,GL)
    for k in (10,14,18): b(44,4,k,44,5,k+1,GL)
    b(35,13,7,45,13,23,T)
    a.wall(36,14,9,44,17,19,GL)
    a.wall(36,14,9,44,14,19,RED)
    b(35,18,8,45,18,20,T)
    b(36,19,9,44,19,19,SH)
    a.marker(42,19,12,6)
    a.consoles(37,8,9,6)
    for z in (25,29):
        b(38,2,z,42,4,z+2,T)
        b(38,3,z,42,3,z+2,RED)
        b(39,5,z,41,5,z+2,SL)
    a.crates(36,2,35,3,2,2)
    for x in [5,32]:
        a.post(x,37)
        a.pole(x,2,40,7,1 if x==5 else -1)
    a.points=[('滑轨大门',19,2,34),('起吊区',19,2,17),('塔楼入口',36,2,18),('二楼档案室',39,8,11),('牵引门',19,2,3)]
    a.anchor=[(19,2,42),(19,2,0)]
    return a.finish()

def red_shelter():
    a=Site('s02_ussr_shelter','双门指挥掩体','USSR   /   COMMAND SHELTER',43,38,'取回值勤密电','由西门沿折廊进入，先到北侧机房，再穿过指挥厅，到东侧译电室取件并从东门离开。',4,16)
    p,b=a.put,a.box
    a.ground()
    a.paving(5,25,37,37)
    for x in range(1,42):
        for z in range(1,32):
            j=max(1,round(min(8,1.4*min(x,42-x,z,32-z))+a.rng.random()*.7))
            if j>1:
                b(x,1,z,x,j-1,z,'dirt')
                p(x,j,z,GR)
    b(5,1,6,37,8,27,P)
    b(6,2,7,36,6,26,AIR)
    b(6,1,7,36,1,26,S)
    a.wall(6,2,7,36,3,26,O)
    b(5,8,6,37,8,27,C)
    b(5,9,6,37,9,31,AIR)
    for x in (8,13,18,23,28,33):
        b(x,9,7,x,9,26,SH)
    for x in (14,28):
        b(x,2,7,x,6,26,C)
        b(x,2,10,x,5,11,AIR)
        b(x,2,16,x,5,18,AIR)
        b(x,4,21,x,5,24,GL)
    for x in (6,29):
        b(x,2,13,x+7,6,13,T)
        b(x+2,2,13,x+4,4,13,AIR)
    b(15,2,13,27,6,13,P)
    b(19,2,13,23,5,13,AIR)
    for x in (7,29):
        b(x,1,25,x+6,7,33,P)
        b(x+1,2,25,x+5,5,33,AIR)
        b(x,6,33,x+6,7,33,BR)
        b(x,8,28,x+6,8,33,SL)
        for i in [x,x+6]: a.stripes(i,2,33,i,5,33)
        for i in [x+1,x+5]: b(i,2,31,i,5,31,M)
        p(x+3,6,33,L)
        b(x+1,1,34,x+5,1,37,C)
        b(x,2,21,x+4,6,21,P)
        b(x+5,2,21,x+6,6,21,AIR)
    b(14,1,28,28,8,31,BR)
    b(14,2,31,28,3,31,P)
    for x in (14,19,24,28):
        b(x,2,32,x,8,32,BR)
        if x<28:
            b(x+1,5,31,x+3,6,31,T)
            b(x+1,7,31,x+3,7,31,CREAM)
            for i in (x+1,x+3): b(i,5,32,i,6,32,BAR)
    b(14,9,31,28,9,32,SL)
    for z in (10,17,24):
        for x in (10,18,24,32): p(x,6,z,L)
    for x in (8,10,12):
        b(x,2,8,x,4,9,T)
        p(x,3,10,'blast_furnace[facing=south]')
    table(a,17,2,19,9)
    a.consoles(17,2,8,9)
    a.consoles(30,2,8,5)
    a.crates(30,2,23,3,2,2)
    for x in (8,29):
        b(x,9,10,x+5,11,14,BR)
        b(x,11,10,x+5,11,14,T)
        for i in (x+1,x+4):
            b(i,12,11,i,14,13,P)
            b(i,15,11,i,15,13,D)
            b(i,16,11,i,16,13,SL)
        b(x+2,10,15,x+2,10,23,'waxed_exposed_copper')
        b(x+2,9,23,x+2,10,23,'waxed_exposed_copper')
    b(16,9,16,26,12,23,BR)
    a.wall(16,11,16,26,11,23,GL)
    b(15,13,15,27,13,24,T)
    b(16,14,16,26,14,23,SH)
    a.marker(18,14,18,7)
    for x,z in [(3,8),(4,20),(39,12),(38,24)]:
        y=max(y for i,y,k in a.b if i==x and k==z)
        a.pine(x,y+1,z,7)
    a.points=[('西闸门',10,2,32),('柴油机房',10,2,11),('指挥厅',21,2,17),('译电室',32,2,11),('东闸门',32,2,32)]
    a.anchor=[(10,2,37),(32,2,37)]
    return a.finish()


def red_range():
    a=Site('s03_ussr_range','砖墙分区靶场','USSR   /   TRAINING GROUND',44,47,'收集三组靶纸','从西侧登记处出发，沿南侧长廊进入三个靶区。找齐靶纸后，在北墙通道会合。',4,17)
    p,b=a.put,a.box
    a.ground()
    a.paving(1,32,42,45)
    for x in (1,11,21,31,41):
        b(x,2,3,x,4,32,BR)
        b(x,5,3,x,5,32,SL)
        for z in (3,10,17,24,31):
            b(x,2,z,x,5,z,P)
            p(x,6,z,SH)
        b(x,2,6,x,5,8,AIR)
    for x in (11,21,31):
        for i in range(x+1,x+10):
            for z in range(4,32):
                p(i,1,z,a.rng.choice(['coarse_dirt','dirt_path','dirt_path','dirt_path','gravel','dirt_path','dirt']))
        for z in [11,19,27]:
            b(x+1,1,z,x+9,1,z,W)
    b(1,2,2,41,7,3,BR)
    b(1,7,2,41,7,3,P)
    for x in range(1,42,5):
        b(x,2,4,x,7,4,C)
        p(x,8,4,SL)
    b(24,2,2,28,5,3,AIR)
    b(24,1,0,28,1,3,P)
    for x,z in [(14,14),(18,20),(26,12),(34,22),(38,15)]:
        b(x,2,z,x,3,z,F)
        b(x-1,4,z,x+1,6,z,T)
        p(x,5,z,'target')
        b(x-1,7,z,x+1,7,z,'red_terracotta')
        b(x-1,7,z,x+1,7,z,'brick_slab')
    for x in (14,24,34):
        for z in [25,29]:
            b(x-1,2,z,x+1,2,z,'mud_bricks')
            b(x+3,2,z,x+5,2,z,'mud_bricks')
    # Three brick firing cells under a shallow common concrete canopy.
    for x in (11,21,31,41):
        b(x,2,32,x,7,38,P)
        b(x,4,33,x,5,36,BR)
        b(x,2,39,x,3,39,RED)
    b(10,7,31,42,7,39,T)
    b(10,8,31,42,8,39,SL)
    b(10,7,39,42,7,39,RED)
    for x in (16,26,36):
        b(x-2,2,33,x+2,2,33,PL)
        p(x,6,35,L)
        b(x-1,7,39,x+1,7,39,W)
        b(x-2,1,37,x+2,1,37,Y)
    # Concrete judges' tower above check-in, linked by an external staircase.
    a.wall(2,2,25,10,8,38,BR)
    a.wall(2,3,25,10,3,38,P)
    for z in (27,31,35): b(2,5,z,2,6,z+1,GL)
    b(4,2,38,7,5,38,AIR)
    b(10,2,33,10,5,35,AIR)
    b(1,9,24,11,9,39,P)
    a.wall(2,10,25,10,13,38,GL)
    a.wall(2,10,25,10,10,38,RED)
    for x in [2,6,10]:
        for z in [25,38]: b(x,10,z,x,13,z,P)
    b(1,14,24,11,14,39,D)
    b(2,15,25,10,15,38,SH)
    b(5,10,25,7,12,25,AIR)
    for n in range(8):
        if n: b(5,2,16+n,7,1+n,16+n,P)
        b(5,2+n,16+n,7,2+n,16+n,ST)
    a.consoles(3,10,27,6)
    a.crates(3,2,26,3,3)
    b(3,6,38,9,6,38,CREAM)
    b(3,15,29,4,17,30,T)
    b(3,18,29,4,18,30,SL)
    b(9,15,27,9,19,27,BAR)
    p(9,20,27,'lightning_rod')
    for z in (9,16,23): a.pine(3,2,z,6)
    for i in [13,23,33]: a.post(i,42)
    for x in (9,41): a.pole(x,2,44,7,1 if x==9 else -1)
    a.points=[('登记处',6,2,35),('西靶区',16,2,17),('中靶区',26,2,15),('东靶区',36,2,18),('北墙通道',26,2,6)]
    a.anchor=[(6,2,46),(26,2,0),(7,10,32)]
    return a.finish()

def red_depot():
    a=Site('s04_ussr_depot','铁路转运仓库','USSR   /   RAIL DEPOT',47,43,'截取货运清单','沿货轨找到平板车，进入东仓比对货签。穿过龙门吊下方，在西仓取走清单，从北门撤离。',4,15)
    p,b=a.put,a.box
    a.ground()
    a.paving(1,1,45,41)
    for start in (2,29):
        a.wall(start,2,4,start+15,9,28,BR)
        a.wall(start,2,4,start+15,3,28,P)
        for n in range(16):
            x=start+n
            y=10+min(n,15-n)//2
            for z in (4,28):
                b(x,9,z,x,y,z,BR)
                if 6<=n<=9: b(x,9,z,x,10,z,GL)
            b(x,y,3,x,y,29,RED)
            b(x,y+1,3,x,y+1,29,'brick_slab')
            for z in (4,10,16,22,28):
                p(x,y+1,z,T)
                p(x,8,z,T)
        for x in [start,start+15]:
            for z in range(4,29):
                if (z-4)%6==0:b(x,2,z,x,9,z,C)
                elif z%6!=3:b(x,6,z,x,7,z,GL)
        for z in (4,28):
            b(start+5,2,z,start+10,7,z,AIR)
            b(start+4,8,z,start+11,8,z,T)
        b(start+4,7,29,start+11,7,30,DS)
        for x in [start+4,start+11]:
            a.stripes(x,2,29,x,6,29)
            p(x,7,29,L)
        for z in (7,14,21):
            for x in (start+2,start+11):
                a.crates(x,2,z,3,4,3 if z!=14 else 4)
            b(start+7,8,z,start+7,12,z,'chain')
            p(start+7,7,z,L)
        b(start+5,1,0,start+10,1,3,P)
    for x in (17,29): b(x,2,18,x,6,21,AIR)
    # Longitudinal rail spur, timber ties and a parked flatcar.
    b(20,1,0,26,1,42,'gravel')
    for z in range(43):
        if z%2==0:b(20,1,z,26,1,z,'spruce_log[axis=x]')
        for x in (21,25):
            if z in (19,20,32,33,34): p(x,1,z,STEEL)
            else: p(x,2,z,'polished_deepslate_slab')
    for z in [7,9,14,16]:
        for x in [21,25]: p(x,3,z,K)
    b(20,4,6,26,4,17,T)
    b(20,5,6,26,5,17,PL)
    a.crates(21,6,7,4,3,3)
    a.crates(21,6,12,5,4,2)
    for x in (18,28):
        for z in (21,29):
            b(x,2,z,x,12,z,'yellow_terracotta')
            a.stripes(x,2,z,x,4,z)
        b(x,12,21,x,12,29,Y)
    for z in (21,29):
        b(17,13,z,29,13,z,Y)
        for x in range(18,29,3): p(x,13,z,K)
    b(22,13,21,23,13,29,T)
    b(22,8,25,22,12,25,'chain')
    p(22,7,25,Y)
    a.pole(31,2,34,7,1)
    a.crates(2,2,32,4,5,2)
    a.crates(39,2,34,5,3,3)
    a.pole(15,2,37,7)
    for z in (31,39): b(6,1,z,17,1,z,W)
    a.points=[('货轨入口',23,2,40),('平板车',23,2,18),('东仓',36,2,16),('龙门吊',23,2,25),('西仓',10,2,15)]
    a.anchor=[(23,2,42),(10,2,0),(36,2,0)]
    return a.finish()

def red_barracks():
    a=Site('s05_ussr_barracks','红砖营房与操场','USSR   /   GARRISON',47,43,'核对点名册','从南门穿过队列区，搜查一楼宿舍。到二楼值班室找到点名册，再回到操场集合台交接。',4,11)
    p,b=a.put,a.box
    a.ground()
    a.paving(4,1,42,39)
    a.paving(19,39,27,42)
    a.wall(3,2,3,43,13,19,BR)
    b(3,7,3,43,7,19,C)
    b(3,13,3,43,13,19,CREAM)
    b(2,14,2,44,14,20,T)
    for z in range(2,21):
        y=15+min(z-2,20-z)//3
        b(2,y,z,44,y,z,ROOF)
        for x in range(3,44,5):p(x,y,z,T)
        for x in [3,43]: b(x,14,z,x,y-1,z,BR)
    for x in (8,35):
        b(x,16,9,x+2,20,11,BR)
        b(x,21,9,x+2,21,11,DS)
    for z in [3,19]:
        for x in (5,9,13,17,27,31,35,39):
            for y in (4,10):
                b(x,y,z,x+2,y+1,z,GL)
                b(x,y-1,z,x+2,y-1,z,CREAM)
        b(21,2,z,25,6,z,AIR)
    b(21,1,0,25,1,3,P)
    for x in (3,43):
        for z in (5,10,15):
            for y in (4,10): b(x,y,z,x,y+1,z+2,GL)
    for x in (18,28):
        for y in (2,8):
            b(x,y,4,x,y+4,18,CREAM)
            b(x,y,11,x,y+3,13,AIR)
    for x in (5,14,30,39):
        bunks(a,x,2,5,3,'red_carpet')
        bunks(a,x,8,5,3)
    for y in (2,8):
        for z in (6,11,16):
            for x in (10,23,35): p(x,y+4,z,L)
    b(21,7,6,25,7,11,AIR)
    for n in range(6):
        if n: b(21,2,11-n,25,1+n,11-n,P)
        b(21,2+n,11-n,25,2+n,11-n,N)
    p(23,6,11,AIR)
    a.consoles(20,8,15,7)
    b(18,7,20,28,7,23,CREAM)
    b(18,8,20,28,8,23,DS)
    for x in (19,27): b(x,2,22,x,6,22,P)
    b(18,8,20,28,16,20,BR)
    for x in (19,22,25):
        b(x,9,19,x+1,13,20,GL)
        b(x,14,20,x+1,14,20,CREAM)
    for x in (18,21,24,27): b(x,9,21,x,15,21,BR)
    b(18,16,21,28,16,21,CREAM)
    b(17,17,20,29,17,21,DS)
    for x in (3,8,13,32,37,42):
        b(x,2,20,x,12,20,BR)
        p(x,13,20,SL)
    for x in range(11,36,4):
        for z in (27,30,33,36): b(x,1,z,x+1,1,z,W)
    b(6,2,23,10,2,27,P)
    b(7,3,24,9,3,24,BR)
    b(7,4,24,9,4,24,SL)
    for x in (1,45): b(x,2,4,x,3,40,BAR)
    for x,u in [(1,17),(29,45)]: b(x,2,40,u,3,40,BAR)
    for x in (18,28):
        b(x,2,39,x,5,40,BR)
        b(x,6,39,x,6,40,SL)
    for x,z in [(4,28),(4,36),(42,24),(42,33),(38,37)]: a.pine(x,2,z,8)
    a.points=[('南门',23,2,40),('队列区',23,2,31),('一楼宿舍',10,2,11),('二楼值班室',23,8,14),('集合台前',10,2,28)]
    a.anchor=[(23,2,42),(23,2,0)]
    return a.finish()

def collection():
    nato=[hangar(),shelter(),range_site(),warehouse(),cabins()]
    ussr=[red_hangar(),red_shelter(),red_range(),red_depot(),red_barracks()]
    for s in nato[:4]:
        s.en='NATO   /   '+s.en
        if s.num=='H01':
            flag(s,36,36,10)
            s.box(14,12,34,24,16,34,NAVY)
            s.sign(16,12,34,'0')
            s.sign(20,12,34,'7')
        elif s.num=='B02':
            s.box(11,8,32,16,12,32,NAVY)
            s.sign(12,8,32,'+',W)
        elif s.num=='R03':
            s.box(35,14,29,38,21,29,AIR)
            flag(s,30,30,8,14)
        elif s.num=='W04':
            s.box(4,7,30,13,7,30,NAVY)
            s.box(8,7,30,9,7,30,W)
            flag(s,35,33,10)
        s.finish()
    from airfield import glass_terminal,nato_fuel,radar_station,motorpool,brick_terminal,soviet_fuel,firehall,heatplant
    nato.extend([glass_terminal(),nato_fuel(),radar_station(),motorpool()])
    ussr.extend([brick_terminal(),soviet_fuel(),firehall(),heatplant()])
    return nato+ussr+[hills()]
