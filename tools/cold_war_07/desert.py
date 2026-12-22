"""Site 07 desert group. Cast concrete, shaded galleries and sand drifts."""
from math import sqrt, sin
from structures import *
from airfield import disc, stair, lounge, check_in
from expansion import bunks, table

SAND='sand'
BED='sandstone'
TAN='sandstone_slab'
OX='orange_terracotta'
WIN='light_gray_stained_glass'
TRIM='polished_diorite'
AQUA='cyan_stained_glass'
RUST='waxed_exposed_copper'

def base(code,cn,en,w,d,goal,story,section,apron):
    a=Site(code,cn,'DESERT   /   '+en,w,d,goal,story,4,section)
    a.rng.seed(7000+int(a.num[1:]))
    a.box(0,0,0,w-1,0,d-1,BED)
    a.box(0,1,0,w-1,1,d-1,SAND)
    a.paving(*apron)
    return a

def finish(a,points,access):
    a.points=points
    a.anchor=access
    # Keep exit routes level. Low blown sand accumulates along exposed margins.
    rng=a.rng
    for x in range(a.w):
        for z in range(a.d):
            if a.b.get((x,1,z))!=SAND or (x,2,z) in a.b: continue
            if any(abs(x-i)+abs(z-k)<3 for i,_,k in access): continue
            if any((x+dx,2,z+dz) in a.b and a.b[x+dx,2,z+dz] not in [TAN,'dead_bush'] for dx,dz in DIR.values()): continue
            if min(x,z,a.w-x-1,a.d-z-1)<3 and sin(.39*x+z*.24)+sin(z*.46-x*.17)>1.03:
                a.put(x,2,z,TAN)
            elif rng.random()<.036: a.put(x,2,z,'dead_bush')
            elif rng.random()<.12: a.put(x,1,z,BED)
    # Export the same leaf distances a block update will compute in the game.
    frontier={pos for pos,m in a.b.items() if m=='jungle_log'}
    for d in range(1,7):
        nxt=set()
        for x,y,z in frontier:
            for q in [(x+1,y,z),(x-1,y,z),(x,y+1,z),(x,y-1,z),(x,y,z+1),(x,y,z-1)]:
                if a.b.get(q)=='jungle_leaves[persistent=true]':
                    a.b[q]=f'jungle_leaves[distance={d},persistent=true]'
                    nxt.add(q)
        frontier=nxt
    return a.finish()

def slab_roof(a,x,z,u,w,y):
    b=a.box
    b(x,y,z,u,y,w,C)
    a.wall(x,y,z,u,y,w,P)
    for i in range(x+4,u,5): b(i,y,z+1,i,y,w-1,S)
    a.wall(x,y+1,z,u,y+1,w,SL)

def office(a,x,z,u,w,y=7,entry=None):
    b,p=a.box,a.put
    a.wall(x,2,z,u,y-1,w,C)
    a.wall(x,2,z,u,2,w,P)
    for k in (z,w):
        b(x+1,4,k,u-1,5,k,WIN)
        for i in range(x+1,u,4):b(i,3,k,i,y-1,k,P)
    for i in (x,u):
        b(i,4,z+2,i,5,w-2,WIN)
        for k in range(z+1,w,4):b(i,3,k,i,y-1,k,P)
    if entry is None:entry=x+2
    b(entry,2,w,entry+2,5,w,AIR)
    slab_roof(a,x-1,z-1,u+1,w+1,y)
    b(x,6,w+1,u,6,w+2,SL)
    b(entry,6,w+2,entry+2,6,w+2,OX)
    a.consoles(x+2,2,z+1,min(u-x-3,6))
    p((x+u)//2,y-1,(z+w)//2,L)

def vent(a,x,y,z):
    a.box(x,y,z,x+3,y+1,z+2,P)
    a.box(x,y+1,z+2,x+3,y+1,z+2,G)
    a.box(x,y+2,z,x+3,y+2,z+2,SL)
    for i in (x+1,x+2):a.put(i,y+1,z+2,'observer[facing=south]')

def light_mast(a,x,z,h):
    b=a.box
    b(x,2,z,x,3,z,P)
    b(x,4,z,x,h,z,BAR)
    b(x-1,h,z,x+1,h,z,G)
    b(x-1,h-1,z,x+1,h-1,z,L)
    b(x-1,h+1,z,x+1,h+1,z,SH)

def hangar_desert():
    a=base('d01_desert_hangar','折板加固机库','FOLDED PLATE HANGAR',48,43,'回收飞行航图','沿引导线穿过南侧门洞，到西检修位找到工具箱。穿过机库进入东值班室，带着航图从北门撤离。',18,(4,3,43,35))
    b,p=a.box,a.put
    b(8,1,35,31,1,42,'stone')
    for x in (10,29):b(x,1,8,x,1,42,W)
    for k in range(8,43):
        p(19,1,k,Y)
        if k%4<2:p(20,1,k,Y)
    # Sloped abutments, deep precast rings and a continuous centre span.
    for x in range(3,37):
        dist=min(x-3,36-x)
        h=min(15,5+dist*2)
        for k in range(4,35):
            rib=(k-4)%5==0
            if dist<=3 or k in (4,34):
                b(x,2,k,x,h,k,P if rib else C)
            else:
                b(x,h-1,k,x,h,k,C if k%5 else P)
            if rib:b(x,h+1,k,x,h+1,k,S)
            if dist==4:b(x,10,k,x,12,k,P)
            if dist==5:b(x,12,k,x,14,k,P)
        if 6<=dist<=8:b(x,12,34,x,13,34,G)
    b(10,2,34,29,10,34,AIR)
    b(8,11,35,31,11,36,P)
    b(8,12,35,31,12,36,SL)
    b(12,12,34,27,13,34,WIN)
    for x in (13,18,23,28):b(x,12,34,x,13,34,C)
    for x in (6,30):
        b(x,2,35,x+3,10,35,T)
        b(x,4,35,x+3,4,35,OX)
        b(x,8,35,x+3,8,35,WIN)
    for x in (9,30):
        a.stripes(x,2,35,x,10,35)
        a.post(x,38)
        b(x,5,7,x,5,31,P)
        for k in (7,16,25,31): b(x,2,k,x,4,k,T)
    for k in (9,19,29):
        for x in (12,27):
            b(x,12,k,x,13,k,'chain')
            p(x,11,k,L)
    b(16,2,4,22,6,4,AIR)
    b(16,1,0,22,1,4,P)
    for k in (10,21):
        a.crates(7,2,k,2,4,2)
    a.crates(28,2,6,4,3,2)
    office(a,35,13,45,26,7,39)
    b(32,2,17,35,5,20,AIR)
    b(38,1,26,42,1,30,P)
    vent(a,38,8,16)
    a.marker(43,8,23,5)
    for k in (8,25):vent(a,18,16,k)
    light_mast(a,5,38,9)
    return finish(a,[('南侧门洞',19,2,35),('西检修位',9,2,14),('中央机位',20,2,19),('东值班室',40,2,21),('北牵引门',19,2,5)],[(19,2,42),(19,2,0),(40,2,29)])

def refuge():
    a=base('d02_desert_refuge','半埋式防空洞','BURIED SHELTER',42,40,'接通应急广播','从折廊下到避难区，取出西侧机房的备用电池。到东侧广播室发出集合通知，再沿北梯离开。',16,(11,24,32,36))
    b,p=a.box,a.put
    for x in range(1,41):
        for z in range(1,34):
            j=min(8,round(min(x,41-x,z,34-z)*1.15+.5*sin(x*.58+z*.3)))
            if j>1:
                b(x,1,z,x,j-1,z,BED)
                p(x,j,z,SAND)
    b(6,1,6,35,7,27,C)
    b(8,2,8,33,6,25,AIR)
    b(8,1,8,33,1,25,S)
    slab_roof(a,6,6,35,27,8)
    for x in [9,16,23,30]:
        b(x,9,7,x+1,9,26,SH)
    for x in (16,25):
        b(x,2,8,x,6,25,P)
        for z in [11,17,22]:b(x,2,z,x,5,z+1,AIR)
    for x in (8,26):
        b(x,2,15,x+7,6,15,C)
        b(x+2,2,15,x+4,5,15,AIR)
        bunks(a,x+1,2,17,2)
        bunks(a,x+5,2,17,2)
    b(10,2,10,13,3,11,G)
    for i in (10,12):p(i,3,12,'blast_furnace[facing=south]')
    a.consoles(27,2,9,5)
    for x in (12,20,30):
        for z in (12,20):p(x,6,z,L)
    b(14,1,26,27,7,33,P)
    b(14,1,33,27,1,39,C)
    b(16,2,28,20,5,33,AIR)
    b(18,2,28,24,5,30,AIR)
    b(21,2,25,24,5,29,AIR)
    b(14,6,33,27,7,35,C)
    b(14,8,33,27,8,35,SL)
    b(22,4,33,26,4,33,OX)
    for x in (15,21):
        a.stripes(x,2,34,x,5,34)
        p(x,6,34,L)
    for x in (13,28):
        b(x,2,30,x,5,34,P)
        b(x,6,30,x,6,34,SL)
    # North egress climbs up through its own low concrete headhouse.
    b(18,2,2,23,12,14,AIR)
    b(18,2,1,23,8,5,C)
    b(18,8,2,23,12,10,C)
    b(19,9,1,22,11,10,AIR)
    b(19,2,6,22,11,13,AIR)
    stair(a,19,12,2,7,4)
    b(19,8,2,22,8,5,P)
    b(17,12,1,24,12,11,S)
    b(18,10,10,23,11,10,WIN)
    b(18,9,10,23,9,10,P)
    b(18,7,11,23,8,14,C)
    for x in (18,23): b(x,2,6,x,7,10,P)
    b(17,9,11,17,9,14,BAR)
    b(24,9,11,24,9,14,BAR)
    for x in (10,28):
        for z in (10,20):vent(a,x,9,z)
    b(25,9,16,32,11,18,C)
    b(25,10,18,32,10,18,G)
    a.marker(30,12,17,5)
    return finish(a,[('防沙折廊',18,2,31),('西机房',11,2,13),('避难大厅',21,2,18),('应急广播室',29,2,12),('北侧楼梯',20,2,13)],[(18,2,39),(20,9,1)])

def desert_range():
    a=base('d03_desert_range','遮阳训练靶场','BAFFLED RANGE',41,48,'回收计分牌','从南门到东侧裁判室登记，穿过遮阳射棚。到远端收集计分牌，沿西侧检修道返回。',33,(4,32,37,44))
    b,p=a.box,a.put
    for x in (5,31):
        b(x,2,3,x+1,5,35,C)
        b(x,6,3,x+1,6,35,SH)
        for k in (5,12,19,26,33):
            b(x,2,k,x+1,6,k,P)
    b(6,2,4,31,8,5,P)
    b(6,5,5,31,5,5,OX)
    b(5,9,4,32,9,5,SL)
    for z in (13,24):
        for x in (7,18,30):b(x,2,z,x,8,z,P)
        b(6,7,z,31,8,z,C)
        b(6,9,z,31,9,z,SL)
    b(5,2,8,6,5,10,AIR)
    b(5,2,36,6,4,38,AIR)
    for x,z in [(9,11),(15,19),(21,9),(27,17),(24,26),(12,27)]:
        b(x,2,z,x,3,z,F)
        b(x-1,4,z,x+1,6,z,T)
        p(x,5,z,'target')
        b(x-1,7,z,x+1,7,z,SH)
    for x in [10,16,22,28]:
        for k in range(9,33,4):p(x,1,k,TRIM)
        b(x-1,2,33,x+1,2,33,P)
        b(x-1,3,33,x+1,3,33,'spruce_slab')
    for x in [7,13,19,25,31]:
        b(x,2,32,x,4,37,P)
        b(x,2,38,x,7,38,C)
        b(x,5,32,x,7,32,C)
        b(x,7,31,x,7,39,P)
    for x in (6,12,18,24):
        b(x,8,31,x+6,8,39,C)
        b(x,9,31,x+1,9,39,SL)
        b(x+2,8,39,x+4,8,39,OX)
        p(x+3,7,35,L)
    b(30,8,31,32,8,39,P)
    office(a,32,22,39,39,7,34)
    b(31,2,35,32,4,37,AIR)
    b(31,7,21,40,7,33,P)
    a.wall(32,8,22,39,11,32,C)
    a.wall(32,9,22,39,10,32,WIN)
    slab_roof(a,31,21,40,33,12)
    b(34,7,25,35,7,30,AIR)
    p(35,6,30,AIR)
    p(37,6,30,L)
    stair(a,34,30,2,6)
    a.marker(37,13,24,5)
    for x in (9,29):light_mast(a,x,42,8)
    b(16,1,40,21,1,47,P)
    return finish(a,[('南门',19,2,44),('裁判室',36,8,28),('四席射棚',16,2,36),('远端靶板',21,2,11),('西检修道',3,2,9)],[(19,2,47),(3,2,47),(35,2,42)])


def freight():
    a=base('d04_desert_freight','悬挑雨棚转运库','CANTILEVER DEPOT',47,40,'查验密封货箱','沿橙色卸货标记进库，从西边的货架取出清单。核对东堆场的封条，再到二层调度室盖章。',14,(3,4,43,36))
    b,p=a.box,a.put
    a.wall(5,2,5,34,11,24,C)
    a.wall(5,2,5,34,3,24,P)
    slab_roof(a,4,4,35,25,12)
    for x in (5,14,23,33):
        for z in (5,24): b(x,2,z,x+1,11,z,P)
    for z in (8,14,20):
        for x in (5,34):b(x,7,z,x,9,z+2,WIN)
    for x in (8,17,26):
        b(x,2,24,x+4,7,24,AIR)
        b(x,9,24,x+4,10,24,WIN)
        b(x,1,24,x+4,1,24,OX)
        b(x,8,30,x+4,8,30,OX)
        for i in (x-1,x+5): b(i,1,25,i,1,34,W)
        for k in (9,17):b(x,11,k,x+4,11,k,L)
        b(x,13,8,x+4,13,19,WIN)
        for z in (8,14,19):b(x,14,z,x+4,14,z,SL)
    for k in range(25,31):
        for x in range(5,35):
            if (x,8,k) not in a.b:p(x,8,k,P)
    b(5,9,25,34,9,30,SL)
    for x in (6,15,24,33):
        b(x,2,26,x,8,26,C)
        b(x,6,27,x,7,27,C)
        b(x,7,28,x,7,29,C)
        a.post(x,31)
    b(17,2,5,21,6,5,AIR)
    b(17,1,0,21,1,4,P)
    for x in (7,13,23):
        for k in (8,15):
            for j in [2,5]:
                b(x,j,k,x+2,j,k+4,T)
                a.crates(x,j+1,k+1,3,3,2)
            for z in (k,k+4):b(x,2,z,x,7,z,G)
    b(27,7,6,33,7,16,P)
    a.wall(27,8,6,33,11,16,WIN)
    a.wall(27,8,6,33,8,16,C)
    b(29,8,16,31,10,16,AIR)
    stair(a,29,22,2,6,3)
    a.consoles(28,8,7,5)
    b(34,2,17,34,5,20,AIR)
    for k,m in [(6,T),(13,OX),(23,'light_gray_terracotta')]:
        b(38,2,k,42,5,k+4,m)
        for x in (38,42):b(x,2,k,x,5,k+4,G)
        b(40,2,k+4,40,5,k+4,P)
        b(38,6,k,42,6,k+4,SH)
    a.crates(5,2,33,4,3,2)
    a.crates(36,2,31,4,3,2)
    b(16,1,36,22,1,39,P)
    light_mast(a,42,33,9)
    return finish(a,[('中间货台',19,2,27),('西货架',11,2,13),('东堆场',37,2,19),('调度室',30,8,12),('北收货门',19,2,5)],[(19,2,39),(19,2,0)])

def palm(a,x,z,h):
    # Isolated, compact date palms mark the sheltered courtyards.
    a.box(x,2,z,x,h,z,'jungle_log')
    for dx,dz in DIR.values():
        for t in range(1,4):
            j=h if t<=2 else h-1
            a.put(x+dx*t,j,z+dz*t,'jungle_leaves[persistent=true]')
        a.put(x+dx*2,h-1,z+dz*2,'jungle_leaves[persistent=true]')
        a.put(x+dx,h+1,z+dz,'jungle_leaves[persistent=true]')
    for i in (-1,1):
        for k in (-1,1):a.put(x+i,h,z+k,'jungle_leaves[persistent=true]')
    a.put(x,h+1,z,'jungle_leaves[persistent=true]')
    a.put(x,h+2,z,'jungle_leaves[persistent=true]')

def court():
    a=base('d05_desert_barracks','内院式军营','COURTYARD BARRACKS',47,44,'搜集巡逻日志','从南门抵达内院，分别检查两翼的宿舍。沿遮阳廊到北侧餐厅，向值班员交还巡逻日志。',21,(4,4,42,38))
    b,p=a.box,a.put
    office(a,7,4,39,13,8,22)
    b(22,2,4,24,5,4,AIR)
    b(22,1,0,24,1,4,C)
    for x in [10,17,26,32]:table(a,x,2,10,5)
    for x in (5,32):
        a.wall(x,2,15,x+9,7,35,C)
        a.wall(x,2,15,x+9,2,35,P)
        slab_roof(a,x-1,14,x+10,36,8)
        for i in (x,x+9):
            for k in (17,22,27,32):
                b(i,4,k,i,5,k+1,WIN)
                b(i-1,6,k,i+1,6,k+2,SH)
        for i in (x+1,x+6):bunks(a,i,2,17,4)
        b(x+3,2,35,x+5,5,35,AIR)
        b(x+3,2,15,x+5,5,15,AIR)
        b(x+2,6,36,x+6,6,36,OX)
        for k in (18,24,30):p(x+4,7,k,L)
        vent(a,x+3,9,18)
        vent(a,x+3,9,29)
        # Raised windcatchers above the two sleeping wings.
        b(x+1,9,23,x+5,13,26,C)
        a.wall(x+1,12,23,x+5,13,26,G)
        for i in (x+1,x+3,x+5):
            for k in (23,26): b(i,12,k,i,13,k,P)
        b(x,14,22,x+6,14,27,SL)
    for x in (14,32):
        b(x,2,24,x,5,26,AIR)
    for x in (17,29):
        for z in (15,20,25,30,35):b(x,2,z,x,6,z,P)
        b(min(x,14 if x==17 else 32),7,14,max(x,14 if x==17 else 32),7,36,C)
        b(x,8,14,x,8,36,SL)
    for x in [20,26]:
        b(x-1,1,23,x+1,1,25,SAND)
        palm(a,x,24,9 if x==20 else 8)
        b(x-1,2,28,x+1,2,28,'spruce_stairs[facing=north]')
    for x in range(20,28,2):p(x,1,33,TRIM)
    b(20,1,37,26,1,43,C)
    for x,u in ((4,19),(27,42)):
        b(x,2,39,u,3,39,P)
        b(x,4,39,u,4,39,SL)
    for x in (19,27):b(x,2,39,x,6,39,C)
    b(18,7,38,28,7,40,SH)
    b(21,6,39,25,6,39,OX)
    for x in (20,26):p(x,6,39,L)
    return finish(a,[('南门',23,2,40),('棕榈内院',23,2,25),('西宿舍',9,2,24),('东宿舍',36,2,24),('北侧餐厅',23,2,10)],[(23,2,43),(23,2,0)])

def terminal():
    a=base('d06_desert_terminal','折檐航站楼','DESERT AIR TERMINAL',48,41,'找回转机凭证','从站前长廊进入候机厅，核对行李标签。上东塔调度室取回转机凭证，再返回北侧登机口。',15,(3,5,43,33))
    b,p=a.box,a.put
    a.wall(4,2,8,32,10,26,C)
    for z in (8,26):
        b(5,4,z,31,9,z,WIN)
        for x in range(4,33,4):
            b(x,2,z,x,10,z,P)
            if z==26:b(x,2,27,x,10,28,C)
    b(13,2,26,19,6,28,AIR)
    for x in (8,23):
        b(x,2,8,x+4,6,8,AIR)
        b(x,1,0,x+4,1,8,Y)
        b(x+1,1,0,x+3,1,8,C)
    b(4,5,10,4,8,23,WIN)
    for k in (11,15,19,23):b(3,2,k,4,11,k,P)
    # Repeating tilted precast shell panels and deep cantilevered eaves.
    for i in range(5):
        x=3+6*i
        for n in range(6):
            j=11+min(n,5-n)
            b(x+n,j-1,7,x+n,j,29,C)
            b(x+n,j,29,x+n,j,30,S)
            if j>11:
                for z in (8,26):b(x+n,10,z,x+n,j-1,z,P)
        for z in (12,22):
            b(x+2,9,z,x+3,11,z,'chain')
            b(x+2,8,z,x+3,8,z,L)
    b(5,6,27,31,6,32,P)
    b(5,7,29,31,7,32,SL)
    b(14,6,32,18,6,32,OX)
    for x in (6,12,20,26,31):
        b(x,2,31,x,5,31,C)
        b(x-1,5,31,x+1,5,31,C)
    # Wide tower cap above two continuous stair flights.
    a.wall(32,2,9,42,18,22,C)
    b(32,2,17,32,6,20,AIR)
    b(33,9,10,41,9,21,P)
    b(34,9,12,35,9,19,AIR)
    stair(a,34,19,2,8)
    for k in (12,17): b(42,5,k,42,15,k+1,WIN)
    for i in (34,38):b(i,5,22,i+1,15,22,WIN)
    for y in (7,12,16):b(32,y,23,42,y,23,SL)
    b(30,17,7,44,17,24,P)
    b(39,17,12,40,17,19,AIR)
    stair(a,39,12,10,8,2,1)
    a.wall(31,18,8,43,22,23,WIN)
    a.wall(31,18,8,43,18,23,OX)
    for i in (31,35,39,43):
        for z in (8,23):b(i,19,z,i,22,z,T)
    slab_roof(a,29,6,45,25,23)
    vent(a,32,24,12)
    a.marker(41,24,10,6)
    a.consoles(33,18,10,5)
    lounge(a,6,11,3)
    check_in(a,20,18,3)
    a.wall(19,2,11,28,2,14,G)
    for i in (21,25):p(i,3,14,CR)
    b(0,1,34,47,1,38,'stone')
    for i in range(2,46,5):b(i,1,36,i+1,1,36,W)
    for i in (13,15,17,19):b(i,1,34,i,1,38,W)
    palm(a,39,30,9)
    palm(a,4,33,10)
    return finish(a,[('站前长廊',16,2,30),('候机厅',15,2,18),('行李转盘',23,2,15),('调度室',36,18,16),('北登机口',10,2,8)],[(16,2,40),(10,2,0),(25,2,0)])


def fuel():
    a=base('d07_desert_fuel','围堰式储油站','BUNDED FUEL DEPOT',48,43,'核对补给批次','进入西南侧泵房，找到补给台账。经过两座油罐之间的通道，核对东侧装车位的批次后离开。',13,(3,3,44,38))
    b,p=a.box,a.put
    for x in (12,35):
        a.wall(x-10,2,3,x+10,4,23,C)
        a.wall(x-10,5,3,x+10,5,23,SH)
        b(x-2,2,23,x+2,5,23,AIR)
        for i in (x-10,x+10):
            for k in (4,10,16,22): b(i,2,k,i,5,k,P)
        disc(a,x,2,13,9,P)
        for y in range(3,14):
            m=P if y in (3,12) else OX if y in (9,10) else C
            disc(a,x,y,13,8,m,True)
        disc(a,x,14,13,8,G)
        disc(a,x,15,13,7,S)
        disc(a,x,16,13,5,TRIM)
        disc(a,x,17,13,2,P)
        p(x,18,13,L)
        for i in (-1,1):
            b(x-2,15,13+i*8,x+2,15,13+i*8,BAR)
            b(x+i*8,15,11,x+i*8,15,15,BAR)
            b(x+2*i,3,21,x+2*i,13,21,P)
            b(x+i*8,3,11,x+i*8,13,11,P)
            b(x+i*8,3,15,x+i*8,13,15,P)
        b(x,4,21,x,5,22,T)
        b(x,5,22,x,5,27,RUST)
        b(x,2,27,x,4,27,P)
    b(12,5,27,35,5,27,T)
    b(12,6,27,35,6,27,RUST)
    for i in (18,29): b(i,2,27,i,4,27,P)
    office(a,4,29,19,38,7,13)
    b(12,5,27,12,5,29,RUST)
    vent(a,7,8,31)
    for x in (29,41):
        for k in (30,37):
            b(x,2,k,x,7,k,P)
            a.stripes(x,2,k,x,4,k)
    slab_roof(a,28,29,42,38,8)
    b(29,7,38,41,7,38,OX)
    for x in (31,39):
        b(x,1,29,x,1,40,Y)
        b(x,7,32,x,7,35,L)
    b(35,5,27,35,7,27,T)
    b(35,7,27,35,7,33,G)
    b(13,1,38,24,1,40,C)
    b(23,1,0,24,1,42,P)
    for i in (21,26):a.post(i,39)
    light_mast(a,44,26,9)
    return finish(a,[('入口岗柱',23,2,39),('西南泵房',14,2,34),('管廊下方',23,2,27),('罐间通道',23,2,14),('装车位',35,2,34)],[(23,2,42),(23,2,0)])

def waterworks():
    a=base('d08_desert_water','高架水塔与净水站','WATER TOWER',44,41,'恢复营区供水','从水塔下的阀门间出发，沿两座沉淀池旁的检修道前往泵房。取回滤芯记录，走东门返回。',13,(3,4,40,36))
    b,p=a.box,a.put
    # Flared concrete tank on a cross-braced shaft. The water surfaces below
    # are sealed on all sides by a full-height ring.
    for y in range(2,30):
        if y<5:r=6
        elif y<16:r=3
        elif y<21:r=y-12
        elif y<27:r=9
        else:r=8-(y-27)*2
        m=P if y in (4,15,20,26) else T if y in (23,24) else C
        disc(a,13,y,13,r,m)
    for x,z in [(8,13),(18,13),(13,8),(13,18)]:
        b(x,3,z,x,17,z,P)
        for y in (6,11,15):
            b(min(x,13),y,min(z,13),max(x,13),y,max(z,13),P)
    disc(a,13,30,13,2,P)
    b(13,31,13,13,33,13,BAR)
    p(13,34,13,'lightning_rod')
    b(10,2,15,16,6,21,C)
    b(11,2,15,15,5,20,AIR)
    b(12,2,21,14,4,21,AIR)
    b(10,6,21,16,6,22,SH)
    p(13,5,18,L)
    b(15,2,16,15,4,16,T)
    b(18,4,13,23,4,13,T)
    b(23,2,13,23,4,23,T)
    for z in [5,17]:
        b(26,1,z,39,1,z+8,P)
        a.wall(26,2,z,39,3,z+8,C)
        a.wall(26,4,z,39,4,z+8,SH)
        b(27,2,z+1,38,2,z+7,'water')
        for i in [30,35]:
            b(i,4,z,i,4,z+8,P)
            b(i,5,z,i,5,z+8,BAR)
        b(23,4,z+3,26,4,z+3,T)
        b(23,2,z+3,23,3,z+3,P)
    office(a,23,28,39,36,7,25)
    vent(a,33,8,30)
    b(39,2,31,39,5,33,AIR)
    b(40,1,31,43,1,33,P)
    b(24,1,36,29,1,38,P)
    b(12,1,36,14,1,40,C)
    for x in (5,19):palm(a,x,30,8)
    for k in (29,33):b(8,2,k,10,2,k,'spruce_stairs[facing=north]')
    return finish(a,[('塔下阀门间',13,2,19),('水塔南坪',13,2,27),('池间检修道',32,2,15),('净水泵房',30,2,32),('东侧出口',41,2,32)],[(13,2,40),(43,2,32)])

def relay():
    a=base('d09_desert_relay','碟形天线通信站','DISH RELAY STATION',47,41,'接收沙暴预警','在南侧门厅取走频段表，经西侧机柜区登上接收平台。记录沙暴预警后，从东侧维修口撤离。',15,(4,4,42,36))
    b,p=a.box,a.put
    a.wall(5,2,4,31,9,26,C)
    a.wall(5,2,4,31,3,26,P)
    for z in (4,26):
        for x in range(7,30,5):
            b(x,5,z,x+2,7,z,WIN)
            b(x,8,z,x+2,8,z,T)
    for x in (5,31):
        for k in (7,12,17,22):
            b(x,5,k,x,7,k+2,WIN)
            b(x,8,k,x,8,k+2,P)
    slab_roof(a,4,3,32,27,10)
    a.wall(5,11,4,31,11,26,BAR)
    for x in [7,12,17]:
        for k in [8,15]:
            b(x,2,k,x+1,5,k+4,G)
            for i in (k,k+2,k+4):
                p(x+1,4,i,'observer[facing=east]')
        p(x,9,19,L)
    b(26,10,10,28,11,18,AIR)
    stair(a,26,18,2,9,3)
    b(31,2,21,31,5,23,AIR)
    b(31,1,21,46,1,23,S)
    office(a,10,26,27,33,7,18)
    b(18,2,26,20,5,26,AIR)
    b(18,1,34,20,1,40,S)
    # Parabolic receiving dish, sampled in its own inclined frame.
    disc(a,16,11,14,6,P)
    disc(a,16,12,14,5,T)
    for x in (12,19):
        b(x,13,11,x+1,20,16,P)
        b(x,19,10,x+1,21,17,G)
    b(12,20,12,20,22,15,T)
    for i in range(-11,12):
        for j in range(-11,14):
            for k in range(-9,12):
                v=.82*j-.572*k
                n=.572*j+.82*k
                r2=i*i+v*v
                if r2<=119 and abs(n-r2/28)<.94:
                    m=G if r2>=103 else C if n<r2/28 else TRIM
                    p(16+i,22+j,14+k,m)
    # Central feed and lateral support trusses.
    for k in range(9):
        j=22+round(.67*k)
        b(16,j,14+k,16,j+1,14+k,G)
    b(15,27,21,17,29,23,OX)
    for sign in [-1,1]:
        for i in range(8):
            x=16+sign*i
            y=28-round(i*.67)
            k=22-round(i*.98)
            b(x,y,k,x,y+1,k+1,T)
    for x in (36,40):
        for z in (8,12):b(x,2,z,x,13,z,P)
    for y in (6,10,14): a.wall(36,y,8,40,y,12,OX if y==10 else T)
    b(36,14,8,40,14,12,P)
    a.marker(38,15,10,10)
    for y in (19,22): b(35,y,10,41,y,10,BAR)
    for k in (27,33):
        b(35,2,k,40,4,k+3,P)
        b(35,4,k,40,4,k+3,G)
        b(36,5,k+1,39,5,k+2,'iron_trapdoor')
    light_mast(a,6,34,7)
    return finish(a,[('接待门厅',19,2,30),('机柜通道',15,2,12),('楼梯口',27,2,19),('接收平台',25,11,9),('维修出口',33,2,22)],[(19,2,40),(46,2,22)])

def desert_collection():
    return [hangar_desert(),refuge(),desert_range(),freight(),court(),terminal(),fuel(),waterworks(),relay()]
