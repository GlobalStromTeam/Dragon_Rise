"""Airport, tank farms and support buildings for Site 07."""
from structures import *
from expansion import BR, CREAM, RED, ROOF, NAVY, STEEL, table

def site(code,cn,en,w,d,goal,brief,section):
    a=Site(code,cn,('USSR' if code.startswith('s') else 'NATO')+'   /   '+en,w,d,goal,brief,4,section)
    a.ground()
    a.paving(1,1,w-2,d-2)
    return a

def stair(a,x,z,y,n,width=2,direction=-1):
    for i in range(n):
        k=z+i*direction
        if i: a.box(x,y,k,x+width-1,y+i-1,k,P)
        a.box(x,y+i,k,x+width-1,y+i,k,N if direction==-1 else ST)

def road(a,k,x1,x2):
    a.box(0,1,k,a.w-1,1,k+5,G)
    for x in range(1,a.w-2,5): a.box(x,1,k+3,x+1,1,k+3,W)
    for x in range(x1,x2+1,2): a.box(x,1,k,x,1,k+5,W)

def lounge(a,x,z,n=3):
    for k in range(z,z+n*4,4):
        for i in (x,x+4):
            a.box(i,2,k,i+2,2,k,'spruce_stairs[facing=north]')
            a.box(i,2,k+1,i+2,2,k+1,'spruce_stairs[facing=south]')

def check_in(a,x,z,count):
    for i in range(count):
        u=x+4*i
        a.box(u,2,z,u+2,2,z,T)
        a.put(u+1,3,z,'observer[facing=south]')
        a.put(u,2,z-1,'dark_oak_stairs[facing=north]')
        a.put(u+1,1,z+1,Y)

def clock_face(a,x,y,z):
    for i in range(-4,5):
        for j in range(-4,5):
            if i*i+j*j<=20: a.put(x+i,y+j,z,W if i*i+j*j<13 else T)
    for dx,dy in [(0,0),(0,1),(0,2),(0,3),(1,0),(2,-1)]:
        a.put(x+dx,y+dy,z,K)

def brick_terminal():
    a=site('s06_ussr_terminal','钟楼航站楼','CLOCK TOWER TERMINAL',47,40,'追查末班航班','从钟楼下的门厅进入，在西侧柜台核对乘客名单。前往东翼候机室，在北面登机口交接。',15)
    b,p=a.box,a.put
    # Long symmetrical brick wings. A glazed double-height ticket hall links them.
    a.wall(2,2,7,44,9,26,BR)
    a.wall(2,2,7,44,3,26,P)
    b(1,10,6,45,10,27,CREAM)
    b(2,11,7,44,11,26,ROOF)
    for i in (3,39):
        for z in (10,18):
            b(i,12,z,i+3,12,z+3,T)
            b(i+1,13,z,i+2,13,z+3,SH)
    for z in (7,26):
        for i in (4,8,12,29,33,37,41):
            b(i,4,z,i+1,8,z,GL)
            b(i,9,z,i+1,9,z,CREAM)
        for x in (16,20,24,28):
            b(x,2,z,x,10,z,BR)
    for x in (2,44):
        for k in (9,13,17,21):
            b(x,4,k,x,8,k+2,GL)
            b(x,9,k,x,9,k+2,CREAM)
    b(15,9,8,31,11,25,AIR)
    a.wall(14,10,7,32,14,26,BR)
    for z in (7,26):
        for i in (16,20,24,28):
            b(i,7,z,i+2,12,z,GL)
        b(20,2,z,26,6,z,AIR)
    b(13,15,6,33,15,27,CREAM)
    b(14,16,7,32,16,26,T)
    b(13,7,27,33,7,31,CREAM)
    b(13,8,27,33,8,31,DS)
    for x in (14,18,28,32):
        b(x,2,30,x,6,30,CREAM)
        p(x,2,30,P)
        p(x,6,30,S)
    for x in (16,23,30):p(x,7,30,L)
    a.wall(18,16,14,28,26,24,BR)
    b(17,27,13,29,27,25,CREAM)
    b(18,28,14,28,28,24,CU)
    b(20,29,16,26,29,22,CU)
    b(22,30,18,24,30,20,T)
    b(23,31,19,23,34,19,BAR)
    p(23,35,19,'lightning_rod')
    clock_face(a,23,21,25)
    for i in (18,28):
        for k in (14,24): b(i,17,k,i,26,k,CREAM)
    for k in (16,19,22):
        for i in (18,28): b(i,19,k,i,24,k+1,GL)
    for x in [8,36]:
        b(x,2,7,x+2,5,7,AIR)
        b(x,1,0,x+2,1,7,Y)
    b(20,1,0,26,1,7,S)
    b(22,1,1,24,1,29,RED)
    check_in(a,5,18,3)
    lounge(a,33,10)
    a.wall(5,2,10,14,2,14,STEEL)
    for x in (6,9,13): p(x,3,14,CR)
    for x in (9,23,37):
        for k in (11,21):
            t=14 if x==23 else 9
            b(x,7,k,x,t,k,'chain')
            p(x,6,k,L)
    road(a,33,20,26)
    for x in (4,42): a.pole(x,2,30,8,1 if x==4 else -1)
    for x in (9,37): b(x-2,2,30,x+2,2,30,'spruce_stairs[facing=north]')
    a.points=[('钟楼门厅',23,2,25),('值机柜台',10,2,19),('行李转盘',12,2,15),('东翼候机室',37,2,21),('北登机口',23,2,7)]
    a.anchor=[(23,2,39),(23,2,0),(9,2,0),(37,2,0)]
    return a.finish()


def disc(a,x,y,z,r,m,rim=False):
    def inside(i,k):return i*i+k*k<=(r+.32)**2
    for i in range(-r,r+1):
        for k in range(-r,r+1):
            if inside(i,k) and (not rim or not all(inside(i+u,k+v) for u,v in DIR.values())):
                a.put(x+i,y,z+k,m)

def tank(a,x,z,r,h,paint,band):
    b,p=a.box,a.put
    disc(a,x,2,z,r+1,P)
    for y in range(3,h):
        m=G if y==3 else band if y in (h-4,h-3) else paint
        disc(a,x,y,z,r,m,True)
    disc(a,x,h,z,r,T)
    disc(a,x,h+1,z,r-1,C)
    disc(a,x,h+2,z,r-3,S)
    disc(a,x,h+3,z,1,G)
    p(x,h+4,z,SH)
    for j in (-1,1):
        for i in range(-2,3):
            p(x+i,h+1,z+j*r,BAR)
            p(x+j*r,h+1,z+i,BAR)
        b(x+j*(r+1),3,z,x+j*(r+1),h,z,T)
        p(x+j*(r+1),h+1,z,SH)
    b(x-1,3,z+r+1,x-1,h,z+r+1,STEEL)
    b(x-1,h,z+r,x-1,h,z+r+1,G)

def pump_room(a,x,z,w,d,brick):
    b,p=a.box,a.put
    a.wall(x,2,z,x+w,7,z+d,BR if brick else C)
    a.wall(x,2,z,x+w,2,z+d,P if brick else T)
    for k in (z,z+d):
        for i in range(x+2,x+w-1,4):
            b(i,4,k,i+1,6,k,GL)
            b(i,7,k,i+1,7,k,CREAM if brick else NAVY)
    for i in (x,x+w):
        b(i,4,z+2,i,6,z+d-2,GL)
    b(x+2,2,z+d,x+4,5,z+d,AIR)
    b(x+1,6,z+d+1,x+5,6,z+d+1,DS)
    b(x-1,8,z-1,x+w+1,8,z+d+1,T)
    b(x,9,z,x+w,9,z+d,SH)
    b(x+w-5,9,z+2,x+w-2,10,z+4,G)
    b(x+w-4,11,z+2,x+w-3,11,z+4,'iron_trapdoor')
    p(x+4,7,z+4,L)
    a.consoles(x+2,2,z+1,6)
    for i in (x+w-5,x+w-2):
        b(i,2,z+4,i,3,z+6,O)
        p(i,4,z+5,'iron_trapdoor')

def viaduct(a,x,z1,z2):
    for k in range(z1,z2+1,6):a.box(x,2,k,x,4,k,T)
    a.box(x,5,z1,x,5,z2,'waxed_exposed_copper')
    a.box(x+1,5,z1,x+1,5,z2,G)

def soviet_fuel():
    a=site('s07_ussr_oil','三罐油库与泵房','FUEL STORAGE',47,43,'抄录油料台账','从南门进入红砖泵房，核对油料台账。绕过西罐再登上连桥，经两座主罐之间的北门离开。',11)
    b,p=a.box,a.put
    tank(a,10,11,7,14,S,RED)
    tank(a,34,11,7,14,S,RED)
    tank(a,10,29,5,10,O,CREAM)
    b(16,14,10,28,14,12,T)
    b(17,15,10,27,15,10,BAR)
    for x in [17,26]:b(x,15,12,x+1,15,12,BAR)
    stair(a,21,25,2,13,3)
    for n in range(13):
        for x in [20,24]:
            p(x,2+n,25-n,T)
            p(x,3+n,25-n,BAR)
    pump_room(a,27,26,16,11,True)
    viaduct(a,16,18,35)
    b(9,5,18,16,5,18,'waxed_exposed_copper')
    b(16,5,32,27,5,32,'waxed_exposed_copper')
    b(36,5,18,36,5,26,T)
    b(35,2,22,37,4,22,G)
    for i in range(3,44):
        if not 18<=i<=26: b(i,2,1,i,3,1,BAR)
    for x in (2,44):b(x,2,1,x,3,40,BAR)
    for x in (18,26):a.post(x,39)
    for x in [5,40]:a.pole(x,2,39,7,1 if x<10 else -1)
    b(21,1,27,23,1,42,P)
    a.points=[('南门',22,2,39),('泵房',32,2,32),('西侧副罐',13,2,36),('罐顶连桥',22,15,11),('北门',20,2,2)]
    a.anchor=[(22,2,42),(20,2,0)]
    return a.finish()

def nato_fuel():
    a=site('n07_nato_oil','航空油料转运站','FUEL TRANSFER STATION',48,43,'找回运输凭证','经过装卸雨棚，在西侧调度室找出发货单。核对两座卧式储罐的编号，再沿中间通道前往北门。',12)
    b,p=a.box,a.put
    for x in (11,36):tank(a,x,12,8,15,W,NAVY)
    pump_room(a,3,26,13,10,False)
    for z in (28,36):
        for x in (30,40):b(x,2,z-2,x+1,4,z+2,T)
        for x in range(28,44):
            for dy in range(-3,4):
                for dz in range(-3,4):
                    if dy*dy+dz*dz<=11:
                        m=G if x in (30,41) else Y if x in (31,40) else S
                        p(x,6+dy,z+dz,m)
        b(34,10,z,36,10,z,T)
        b(27,4,z,27,7,z,T)
    b(27,4,20,27,4,36,'waxed_exposed_copper')
    b(27,4,20,36,4,20,'waxed_exposed_copper')
    for x in (18,26):
        for z in (25,37):
            b(x,2,z,x,9,z,T)
            a.stripes(x,2,z,x,4,z)
    b(17,10,24,27,10,38,NAVY)
    b(17,11,24,27,11,38,SL)
    b(21,10,38,23,10,38,Y)
    for z in [26,31,36]:b(20,9,z,24,9,z,L)
    for x in [19,25]: b(x,1,22,x,1,42,Y)
    for z in range(1,43,4):b(22,1,z,22,1,z+1,W)
    for x in [2,45]:a.pole(x,2,22,8,1 if x<10 else -1)
    b(7,4,20,7,4,26,G)
    a.points=[('装卸雨棚',22,2,35),('调度室',8,2,32),('卧式储罐',33,2,32),('主罐间通道',24,2,13),('北门',22,2,2)]
    a.anchor=[(22,2,42),(22,2,0)]
    return a.finish()

def glass_terminal():
    a=site('n06_nato_terminal','玻璃幕墙航站楼','APRON TERMINAL',48,40,'接应地勤人员','在到达厅找到地勤人员，穿过行李区到东侧调度室。带上航班记录，沿西北廊道离开。',16)
    b,p=a.box,a.put
    a.wall(3,2,9,43,8,26,GL)
    a.wall(3,2,9,43,2,26,C)
    for x in range(3,44,5):
        for z in (9,26):b(x,2,z,x,8,z,T)
    for z in (12,17,22):
        for x in (3,43): b(x,2,z,x,8,z,T)
    b(1,9,7,45,9,28,W)
    b(1,10,7,45,10,28,T)
    b(2,11,8,44,11,27,SH)
    for i in [6,14,22]:
        b(i,11,12,i+4,11,22,T)
        b(i+1,12,13,i+3,12,21,GL)
    b(5,6,27,32,6,32,NAVY)
    b(5,7,27,32,7,32,SL)
    for x in (6,13,24,31):
        b(x,2,31,x,5,31,S)
        p(x,6,30,L)
    b(15,2,26,22,5,26,AIR)
    for x in [6,23]:
        b(x,2,9,x+4,6,9,AIR)
        for i in (x,x+4):
            b(i,2,1,i,5,8,GL)
            b(i,2,1,i,2,8,T)
        b(x,6,1,x+4,6,9,NAVY)
        b(x+1,1,0,x+3,1,9,S)
    # Stair flights go up to a glass-roofed dispatch room beneath the beacon.
    b(31,2,10,42,17,22,AIR)
    a.wall(31,2,10,42,17,22,C)
    b(31,2,18,31,5,20,AIR)
    for x in (31,42): b(x,7,12,x,15,14,GL)
    for x in (33,36,39): b(x,5,22,x+1,15,22,GL)
    b(32,9,11,41,9,21,P)
    b(33,9,13,35,9,20,AIR)
    stair(a,33,20,2,8,3)
    b(30,17,9,43,17,23,T)
    b(38,17,12,40,17,19,AIR)
    stair(a,38,12,10,8,3,1)
    a.wall(30,18,9,43,22,23,GL)
    a.wall(30,18,9,43,18,23,NAVY)
    for x in [30,34,39,43]:
        for z in [9,23]:b(x,19,z,x,22,z,T)
    b(29,23,8,44,23,24,W)
    b(30,24,9,43,24,23,DS)
    a.marker(39,24,13,6)
    b(32,24,18,35,25,20,G)
    a.consoles(32,18,10,5)
    lounge(a,7,12)
    check_in(a,17,17,3)
    a.wall(18,2,11,28,2,14,G)
    p(26,3,14,CR)
    for x in (8,17,25):
        for z in (12,23): b(x,8,z,x+1,8,z,L)
    b(12,1,29,24,1,29,W)
    road(a,33,16,21)
    for i in (4,30,44):a.post(i,32)
    for k in (29,31): a.crates(38,2,k,4,2,2)
    a.points=[('到达厅',18,2,24),('行李区',25,2,15),('东侧楼梯',33,2,21),('塔台调度室',36,18,16),('西北廊道',8,2,5)]
    a.anchor=[(18,2,39),(8,2,0),(25,2,0)]
    return a.finish()


def firehall():
    a=site('s08_ussr_fire_station','机场消防站','AIRFIELD FIRE STATION',43,37,'寻找出车记录','从敞开的车库进入，检查消防车，再到西塔二楼取出出车记录。经器材室穿过北门。',14)
    b,p=a.box,a.put
    a.wall(3,2,5,39,10,24,BR)
    a.wall(3,2,5,39,3,24,P)
    b(2,11,4,40,11,25,CREAM)
    b(3,12,5,39,12,24,ROOF)
    for x in (13,22,31):
        b(x,2,24,x+6,8,24,AIR)
        b(x-1,9,25,x+7,9,25,CREAM)
        b(x,10,24,x+6,10,24,GL)
        for i in (x-1,x+7):b(i,2,25,i,8,25,BR)
        b(x,8,24,x+6,8,24,R)
        b(x+1,1,25,x+1,1,35,W)
        b(x+5,1,25,x+5,1,35,W)
        for k in (11,17):
            b(x+2,10,k,x+4,10,k,L)
        b(x+2,4,5,x+4,7,5,GL)
    b(31,2,24,37,7,24,RED)
    b(31,5,24,37,5,24,GL)
    b(31,4,24,37,4,24,W)
    b(23,2,5,26,6,5,AIR)
    b(23,1,0,26,1,5,C)
    # Five-storey training facade above the west-side watch room.
    a.wall(3,2,12,11,22,24,BR)
    for y in [4,10,16,20]:
        for x in (4,7,9):
            b(x,y,24,x+1,y+1,24,GL)
            b(x,y-1,24,x+1,y-1,24,CREAM)
        for z in (14,18,21): b(3,y,z,3,y+1,z+1,GL)
    b(3,7,12,11,7,24,S)
    b(4,7,15,5,20,21,AIR)
    b(4,7,13,10,7,14,S)
    stair(a,4,20,2,6)
    b(4,7,21,5,7,21,S)
    b(4,11,13,10,12,23,AIR)
    b(11,2,18,11,5,20,AIR)
    b(6,2,12,8,5,12,AIR)
    a.consoles(6,8,13,4)
    b(2,23,11,12,23,25,CREAM)
    b(3,24,12,11,24,24,T)
    a.wall(3,25,12,11,25,24,BAR)
    a.marker(5,25,14,5)
    for x in (14,18,32):a.crates(x,2,7,3,3,2)
    for z in (9,14,19):b(39,5,z,39,8,z+2,GL)
    # Parked engine, with a hose reel, ladder, cab and beacon.
    for x in (14,18):
        for z in (19,20,26):p(x,2,z,K)
    b(15,2,18,17,2,27,G)
    b(14,3,18,18,4,27,R)
    b(14,5,18,18,5,22,S)
    b(14,5,24,18,6,26,GL)
    b(14,7,24,18,7,26,R)
    for x in (14,18):
        b(x,5,24,x,6,24,R)
        p(x,8,25,NAVY)
        p(x,3,27,L)
    b(15,3,27,17,3,27,T)
    for x in (15,17):b(x,6,18,x,6,23,SH)
    for z in (18,20,22):p(16,6,z,SH)
    for x in [11,29,38]:a.post(x,28)
    a.pole(3,2,31,7,1)
    a.pole(39,2,31,7)
    a.points=[('中间车道',25,2,26),('消防车',16,2,28),('西塔楼梯',5,2,21),('二楼值班室',8,8,17),('器材区',19,2,11)]
    a.anchor=[(25,2,36),(25,2,0)]
    return a.finish()

def heatplant():
    a=site('s09_ussr_heat_plant','双烟囱锅炉房','DISTRICT HEATING PLANT',45,38,'重启营区供暖','从南侧门房进入，沿锅炉列找到压力表。前往东侧配电间，再从北面的运煤通道撤出。',15)
    b,p=a.box,a.put
    a.wall(4,2,7,31,13,27,BR)
    a.wall(4,2,7,31,3,27,P)
    b(3,14,6,32,14,28,CREAM)
    b(4,15,7,31,15,27,T)
    b(6,16,14,29,17,20,GL)
    b(5,18,13,30,18,21,ROOF)
    for x in range(7,31,5): b(x,16,14,x,17,20,T)
    for x in (6,11,16,21,26):
        for z in (7,27):
            b(x,5,z,x+2,11,z,GL)
            b(x,8,z,x+2,8,z,T)
            b(x,12,z,x+2,12,z,CREAM)
    for z in (9,14,19,24):
        b(4,5,z,4,11,z+1,GL)
        b(4,12,z,4,12,z+1,CREAM)
    for x in (10,25):
        for y in range(2,34):
            r=3 if y<14 else 2
            mat=CREAM if y in (23,24,29,30) else G if y==33 else BR
            disc(a,x,y,4,r,mat)
        disc(a,x,33,4,1,K)
    for x in (10,18,26):
        b(x-2,2,12,x+2,7,17,T)
        b(x-2,4,12,x+2,4,17,G)
        for i in (x-1,x+1):
            p(i,3,18,'blast_furnace[facing=south]')
            p(i,5,18,'observer[facing=south]')
            b(i,8,15,i,11,15,'waxed_exposed_copper')
            b(i,11,7,i,11,14,'waxed_exposed_copper')
        b(x-1,13,22,x+1,13,22,L)
    b(13,2,7,15,6,7,AIR)
    b(13,1,0,15,1,7,P)
    a.wall(11,2,27,23,6,33,BR)
    b(10,7,27,24,7,34,CREAM)
    b(11,8,27,23,8,33,D)
    b(15,2,27,19,6,27,AIR)
    b(15,2,33,19,5,33,AIR)
    b(15,1,33,19,1,37,P)
    for x in (12,21):b(x,4,33,x+1,5,33,GL)
    pump_room(a,31,13,11,13,True)
    b(31,2,20,31,5,22,AIR)
    viaduct(a,6,26,35)
    b(6,2,35,7,5,35,T)
    a.crates(26,2,30,4,4,3)
    a.pole(36,2,33,8)
    a.points=[('南门房',17,2,31),('西锅炉',10,2,20),('压力表',19,2,19),('配电间',35,2,22),('运煤通道',14,2,7)]
    a.anchor=[(17,2,37),(14,2,0)]
    return a.finish()


def radar_station():
    a=site('n08_nato_radar','雷达通信站','RADAR STATION',43,39,'找回气象磁带','从南侧接待室进入，穿过机柜区上楼。到雷达罩下的观测廊核对日志，再从东侧维护口离开。',14)
    b,p=a.box,a.put
    # Concrete equipment base, railed observation deck and faceted radome.
    a.wall(4,2,4,26,9,24,T)
    a.wall(4,3,4,26,4,24,O)
    b(3,10,3,27,10,25,C)
    a.wall(3,11,3,27,11,25,BAR)
    for x in (7,12,17,22):
        for z in (4,24):b(x,6,z,x+2,7,z,GL)
    for k in (6,12,18):
        b(4,5,k,4,7,k+2,GL)
        b(26,5,k,26,7,k+2,GL)
    disc(a,15,11,14,9,NAVY)
    disc(a,15,12,14,9,S)
    for j in range(-5,10):
        r=round((9.4**2-j**2)**.5)
        disc(a,15,18+j,14,r,W)
    for x in (8,12,16,20):
        for z in (8,14):
            b(x,2,z,x+1,5,z+3,G)
            for k in (z,z+2):p(x,4,k,'observer[facing=west]')
        p(x,9,18,L)
    b(23,10,8,24,11,16,AIR)
    stair(a,23,16,2,9)
    b(26,2,20,26,4,22,AIR)
    b(26,1,20,42,1,22,S)
    a.wall(8,2,24,28,6,32,C)
    b(7,7,23,29,7,33,NAVY)
    b(8,8,24,28,8,32,SH)
    for z in [24,32]:
        b(10,4,z,26,5,z,GL)
        b(16,2,z,19,5,z,AIR)
    a.consoles(10,2,26,5)
    table(a,21,2,28,5)
    b(16,1,32,19,1,38,P)
    # Open lattice radio mast on the east pad, with stepped crossarms.
    b(31,2,6,39,3,14,P)
    for x in (32,38):
        for z in (7,13): b(x,4,z,x,12,z,T)
    for y in (5,9,13):
        a.wall(32,y,7,38,y,13,W if y==9 else R)
        if y==13:b(32,y,7,38,y,13,R)
    for x in (34,36):
        for z in (9,11): b(x,14,z,x,22,z,BAR)
    for y in (15,19,22): b(34,y,9,36,y,11,W if y!=19 else R)
    a.marker(35,23,10,6)
    for y in (17,20):b(31,y,10,39,y,10,BAR)
    for x,z in [(4,29),(8,35),(32,31),(37,26),(39,34)]: a.pine(x,2,z,7)
    a.pole(25,2,36,6)
    a.points=[('接待室',17,2,28),('机柜区',14,2,12),('楼梯口',23,2,17),('观测廊',24,11,6),('维护出口',28,2,21)]
    a.anchor=[(17,2,38),(42,2,21)]
    return a.finish()

def motorpool():
    a=site('n09_nato_motor_pool','装甲车辆维修站','MOTOR POOL',48,41,'寻找备用变速箱','从场坪进入西侧维修工位，查阅工单。到东侧备件房取回零件，沿北侧通道交付。',13)
    b,p=a.box,a.put
    a.wall(3,2,4,35,10,24,O)
    a.wall(3,2,4,35,3,24,T)
    for x in (3,35):
        for z in (6,11,16,21):
            b(x,6,z,x,8,z+2,GL)
    for x in (3,14,25):
        b(x+2,2,24,x+8,8,24,AIR)
        b(x+1,9,25,x+9,9,25,NAVY)
        b(x+3,9,25,x+6,9,25,Y)
        b(x+1,9,26,x+9,9,26,DS)
        for i in (x+1,x+9):
            a.stripes(i,2,25,i,6,25)
            p(i,7,25,L)
            b(i,1,12,i,1,34,W)
        b(x+2,11,3,x+8,12,25,T)
        b(x,11,3,x+10,11,25,O)
        for z in (6,13,20):
            b(x+3,12,z,x+7,12,z+2,GL)
            b(x+3,10,z,x+7,10,z,L)
        b(x+2,2,7,x+4,3,8,RED)
        b(x+5,2,7,x+6,3,8,CR)
        for u in (x+2,x+8):
            b(u,2,15,u,6,16,Y)
            b(u,3,14,u,3,17,K)
        b(x+3,1,12,x+7,1,20,G)
    b(16,2,4,22,7,4,AIR)
    b(16,1,0,22,1,4,S)
    pump_room(a,35,8,11,14,False)
    b(35,2,12,35,5,15,AIR)
    a.crates(43,2,17,2,4,2)
    for x in (6,30):
        a.post(x,29)
        a.pole(x,2,34,7)
    # Service yard with a mobile gantry and a suspended hoist.
    for x in (35,44):
        for z in (28,33):
            b(x,2,z,x,8,z,Y)
            p(x,2,z,K)
        b(x,9,28,x,9,33,Y)
    b(35,10,30,44,10,31,Y)
    b(39,9,30,40,9,31,G)
    b(39,5,31,39,8,31,'chain')
    p(39,4,31,K)
    b(36,1,36,45,1,36,Y)
    a.crates(35,2,34,3,2,2)
    for z in (36,39): b(3,1,z,30,1,z,P)
    a.points=[('维修场坪',19,2,32),('西侧工位',8,2,16),('工单柜',19,2,9),('备件房',39,2,16),('北侧通道',19,2,5)]
    a.anchor=[(19,2,40),(19,2,0)]
    return a.finish()
