"""Review geometry for three fictional Minecraft peace support bases. North = -Z."""
from structures import *
from airfield import disc,stair
from towns import palm,tree,bench
from pathlib import Path
from copy import deepcopy
from math import sin,cos,sqrt
import random,math
from PIL import Image,ImageDraw,ImageFilter
from draw import axon

TEMP=Path("build/peace_atlas")
OUT=Path("art/peace_atlas")
TEMP.mkdir(exist_ok=True,parents=True)
OUT.mkdir(exist_ok=True,parents=True)
AZ='light_blue_concrete'
SKY='light_blue_wool'
NAV='blue_terracotta'
SN='white_wool'
BR='bricks'
SS='smooth_sandstone'
WT='white_terracotta'
TC='terracotta'
SD='sandstone_slab'
STL='polished_diorite'
TE='cyan_concrete'
MG='light_gray_stained_glass'
PAN='blue_stained_glass'
DK='dark_prismarine'
OL='light_gray_terracotta'
AL='acacia_log'
HONEY='yellow_terracotta'
Q='quartz_block'
GRAVEL='gravel'
BP='black_concrete'
BEDS='cyan_carpet'
LOU='iron_trapdoor'
REGIONS='AME'
THEME={
'A':('非洲草原','赤土营','SAVANNA','红土车道沿营地斜向展开，树荫下布置接诊帐篷和等候棚。','coarse_dirt',WT,'waxed_weathered_cut_copper_slab',TC),
'M':('中东沙漠','风庭营','DESERT','厚墙围合出内院，连廊连接接待、医疗和供水设施。','sand',SS,SD,'cut_sandstone'),
'E':('欧洲平原','松桥营','LOWLANDS','南北大门以硬化车道相连，北侧公路转运厅设有货车泊位、装卸雨棚与回车场。',GR,BR,'deepslate_tile_slab','stone_bricks')}
NAMES=['大门与值班室','联络指挥楼','野战医疗站','宿舍与洗浴','食堂与厨房','登记与发放棚','物资仓库','车辆维修棚','净水与储水站','供电机房','医疗转运坪','外围哨塔','地区专用设施']
EN=['GATEHOUSE','OPERATIONS','FIELD CLINIC','QUARTERS','MESS HALL','RECEPTION','SUPPLY DEPOT','MOTOR POOL','WATER STATION','POWER HOUSE','HELIPAD','OBSERVATION','LOCAL FACILITY']
SPECIAL={'A':'巡诊帐篷院','M':'风塔会谈院','E':'公路转运厅'}
CUTS={'A':[3,4,9,13],'M':[2,5,6,13],'E':[7,8,10,13]}
# Dimensions include each building's apron or attached service pad.
SIZES=[(25,13),(27,22),(28,20),(28,23),(25,19),(22,15),(28,20),(29,20),(23,19),(24,17),(29,29),(13,15),(32,24)]
def unit(r,n):
    w,d=SIZES[n-1]
    a=Site(r+f'{n:02}',SPECIAL[r] if n==13 else NAMES[n-1],EN[n-1],w,d,'','',4,d//2)
    a.r=r;a.n=n;a.rooms=[];a.port=[];a.up=[]
    _,_,_,_,a.soil,a.local,a.trim,a.base=THEME[r]
    a.rng.seed(ord(r)*500+n)
    a.view=(26,32) if n!=11 else (24,51)
    return a

def mark(a,title,x,z,y=2):
    a.points.append((title,x,y,z))
def patch(a,x,z,u,w,m):
    a.box(x,1,z,u,1,w,m)
def path(a,x,z,u,w):patch(a,x,z,u,w,{'A':'packed_mud','M':'sandstone','E':'stone_bricks'}[a.r])
def pad(a,x,z,u,w):
    for i in range(x,u+1):
        for j in range(z,w+1):
            a.put(i,1,j,P if i%5==0 or j%5==0 else a.rng.choice([S]*11+[C]))
def ground(a):
    for i in range(a.w):
        for k in range(a.d):
            a.b.setdefault((i,1,k),a.soil)
            a.put(i,0,k,'sandstone' if a.r=='M' else 'dirt')
    return a

def glyph(a,x,y,z,s,flat=False,ink=BP):
    chars={'U':['10001','10001','10001','10001','01110'],
           'N':['10001','11001','10101','10011','10001'],
           'H':['10001','10001','11111','10001','10001'],
           '+':['00100','00100','11111','00100','00100']}
    for index,ch in enumerate(s):
        for row,line in enumerate(chars[ch]):
            for i,p in enumerate(line):
                if p=='1':a.put(x+index*6+i,y if flat else y+4-row,z+row if flat else z,ink)
def flag(a,x,z,h=12):
    a.box(x,2,z,x,3,z,P);a.box(x,4,z,x,h,z,BAR)
    a.put(x,h+1,z,'lightning_rod')
    a.box(x+1,h-3,z,x+6,h,z,SKY)
    for i in (3,4):a.box(x+i,h-2,z,x+i,h-1,z,SN)
    for i in (2,5):a.put(x+i,h-2,z,SN)
def mast(a,x,z,y,h):
    for j in range(y,y+h):
        a.put(x,j,z,C if j%4 else AZ)
        if (j-y)%4==1:
            a.box(x-1,j,z,x+1,j,z,BAR);a.box(x,j,z-1,x,j,z+1,BAR)
        if j>y+h-4:a.put(x,j,z,BAR)
    a.put(x,y+h,z,'redstone_block')
    a.put(x,y+h+1,z,'lightning_rod')
def door(a,x,z,width=3,y=2):
    a.box(x-width//2,y,z,x+(width-1)//2,y+2,z,AIR)
    a.box(x-width//2-1,y+3,z,x+(width-1)//2+1,y+3,z,AZ)
def shell(a,x,z,u,w,entry=None,y=2,h=5,mat=None,window=True):
    b=a.box
    mat=mat or (BR if a.r=='E' else W)
    a.rooms.append((x,z,u,w))
    b(x,y-1,z,u,y-1,w,S);a.wall(x,y,z,u,y+h-1,w,mat)
    a.wall(x,y,z,u,y,w,a.base)
    if window:
        for k in (z,w):
            for i in range(x+2,u-1,4):
                b(i,y+1,k,i+1,y+2,k,GL)
        for i in (x,u):
            for k in range(z+2,w-1,4):
                b(i,y+1,k,i,y+2,k,GL)
    for i in (x,u):
        for k in (z,w):b(i,y,k,i,y+h-1,k,C)
    a.wall(x,y+h-1,z,u,y+h-1,w,AZ)
    if entry is not None:door(a,entry,w,3,y)
    for i in range(x+3,u,6):
        for k in range(z+3,w,6):a.put(i,y+h-1,k,L)
def roof(a,x,z,u,w,y,force=None):
    # Regional ridge, roof terrace or ventilated double skin.
    b=a.box
    r=force or a.r
    b(x,y,z,u,y,w,STL if r!='E' else PL)
    if r=='M':
        a.wall(x-1,y,z-1,u+1,y,w+1,WT)
        a.wall(x-1,y+1,z-1,u+1,y+1,w+1,SD)
        for i in (x+1,u-2):
            b(i,y+1,z+1,i+1,y+1,z+2,C)
            b(i,y+2,z+1,i+1,y+2,z+2,LOU)
    elif r=='E':
        for k in range(z-1,w+2):
            d=min(k-(z-1),w+1-k)
            j=y+d//2
            if j>y:
                for edge in (x,u):b(edge,y+1,k,edge,j,k,BR)
            b(x-1,j,k,u+1,j,k,DS if d%2==0 else D)
        b(u-3,y+1,z+2,u-2,y+4,z+3,BR)
        b(u-3,y+5,z+2,u-2,y+5,z+3,SH)
    else:
        for i in (x,u):
            for k in (z,w):b(i,y+1,k,i,y+1,k,BAR)
        for k in range(z-1,w+2):
            h=y+2+min(k-z+1,w+1-k)//4
            b(x-1,h,k,u+1,h,k,'waxed_weathered_cut_copper_slab' if (k-z)%4 in (2,3) else CU)
        for k in (z-1,w+1):b(x-1,y+2,k,u+1,y+2,k,W)
def awning(a,x,z,u,w,y=6,cloth=None):
    b=a.box
    for i in (x,u):
        for k in (z,w):b(i,2,k,i,y-1,k,BAR if a.r!='M' else a.local)
    for i in range(x,u+1):
        mat=cloth or ([SN,SKY,SKY,SN][(i-x)//3%4] if a.r=='A' else SD if a.r=='M' else DS)
        b(i,y,z,i,y,w,mat)
    b(x,y-1,w,u,y-1,w,AZ)
def table(a,x,z,n):
    a.box(x,2,z,x+n-1,2,z,PL)
    for k in [-1,1]:
        for i in range(0,n,2):
            a.put(x+i,2,z+k,'spruce_stairs[facing='+('north' if k==-1 else 'south')+']')
def bed(a,x,z,col=BEDS):
    a.box(x,2,z,x+1,2,z+3,W)
    a.box(x,3,z+1,x+1,3,z+3,col)
    a.box(x,3,z,x+1,3,z,'white_carpet')
def rover(a,x,z,kind='truck'):
    # White relief vehicles all face south.
    b,p=a.box,a.put
    b(x+1,2,z,x+3,2,z+7,G)
    for i in (x,x+4):
        for k in (z+1,z+6):b(i,2,k,i,3,k+1,BP)
        b(i,3,z+3,i,3,z+5,W)
    b(x,4,z,x+4,4,z+8,W)
    b(x+1,5,z+5,x+3,5,z+7,MG);b(x,6,z+5,x+4,6,z+7,W)
    b(x,3,z+8,x+4,3,z+8,G)
    for i in (x,x+4):p(i,4,z+8,L);p(i,5,z+5,AZ)
    if kind=='truck':
        b(x,5,z,x+4,5,z+4,AZ);b(x+1,5,z+1,x+3,5,z+3,AIR)
        a.crates(x+1,5,z+1,2,2,1)
    else:
        b(x,5,z,x+4,6,z+4,W)
        b(x+2,7,z+1,x+2,7,z+3,AZ);b(x+1,7,z+2,x+3,7,z+2,AZ)
        for i in (x,x+4):b(i,5,z,i,5,z+4,AZ)
        p(x+2,7,z+6,AZ)
def boxcar(a,x,z,length,paint):
    b=a.box
    b(x,2,z,x+length-1,5,z+4,paint)
    for i in range(x,x+length,3):b(i,2,z+4,i,5,z+4,C)
    b(x,6,z,x+length-1,6,z+4,SH)
    for k in (z+1,z+3):b(x+length-1,2,k,x+length-1,5,k,BAR)
def gate(a):
    b,p=a.box,a.put
    pad(a,1,3,23,11);patch(a,8,0,16,12,G)
    for i in (8,16):patch(a,i,0,i,12,W)
    for j in (0,4,8):patch(a,12,j,12,j+1,Y)
    for x in [1,18]:
        shell(a,x,3,x+5,9,x+3)
        b(x-1,7,2,x+6,7,10,a.trim)
        b(x+1,8,5,x+3,8,6,STL)
        a.consoles(x+1,2,4,3)
        mark(a,'值班室',x+3,8)
    for i in (6,18):b(i,2,7,i,10,7,P)
    b(6,7,7,18,12,7,W)
    b(6,13,7,18,13,7,AZ)
    glyph(a,7,7,7,'UN')
    for i in [7,17]:
        for k in (2,10):a.post(i,k)
        p(i,6,7,L)
    # Two faces make the gate readable from the camp and from the approach.
    b(6,7,6,18,12,6,W)
    for i in range(7,18):
        for j in range(7,12):p(24-i,j,6,a.b[i,j,7])
    b(6,13,6,18,13,6,AZ)
    for i in (7,17):b(i,2,7,i,6,7,AZ);p(i,6,7,L)
    mark(a,'车道',12,7)
def hq(a):
    b,p=a.box,a.put
    pad(a,1,1,25,20)
    shell(a,2,3,23,16,12)
    shell(a,2,3,23,16,12,7,5,W if a.r!='M' else SS)
    # Two independent briefing rooms and a stairwell open to the gallery.
    for y in (2,7):
        b(9,y,4,9,y+3,11,C);b(9,y,8,9,y+2,9,AIR)
        a.consoles(4,y,4,4)
        b(4,y,10,7,y,10,PL)
        b(4,y+1,10,7,y+1,10,MG)
        b(14,y,4,18,y,4,'bookshelf')
        b(13,y,8,17,y,9,PL)
        for i in (13,15,17):
            p(i,y,7,'spruce_stairs[facing=north]');p(i,y,10,'spruce_stairs[facing=south]')
        mark(a,'联络室' if y==2 else '通信席',6,8,y)
        mark(a,'简报桌' if y==2 else '会谈室',15,12,y)
    b(20,6,7,21,6,11,AIR)
    stair(a,20,11,2,5)
    for y in (7,8):b(19,y,7,19,y,11,BAR)
    b(1,6,17,24,6,19,S);b(1,7,19,24,7,19,BAR)
    for i in [2,8,16,23]:b(i,2,19,i,6,19,C)
    roof(a,2,3,23,16,12,'M' if a.r!='E' else 'E')
    if a.r!='E':
        # Slim backing for the raised letters, including the diagonal of N.
        b(7,13,7,17,16,7,MG)
        glyph(a,7,13,8,'UN')
        b(7,13,7,7,13,8,BP);b(17,13,7,17,13,8,BP)
        b(2,12,16,23,12,16,AZ)
    else:
        b(6,12,16,18,17,16,W);glyph(a,7,12,16,'UN');b(6,18,16,18,18,16,DS)
    mast(a,21,6,13,10)
    flag(a,3,20,13)
    mark(a,'二层外廊',12,18,7)
    a.view=(28,31)
def clinic(a):
    b,p=a.box,a.put
    pad(a,0,1,26,18)
    shell(a,2,2,19,15,10)
    b(3,2,9,18,5,9,C);b(9,2,9,11,4,9,AIR)
    for i in (4,7,12,15):bed(a,i,4,'white_carpet' if i%2 else BEDS)
    for i in (4,14):b(i,2,11,i+2,2,11,W);b(i,3,11,i+2,3,11,AZ)
    for i in (3,18):b(i,2,6,i,3,7,STL)
    roof(a,2,2,19,15,7,'M')
    b(7,7,5,13,7,11,W)
    b(9,7,5,11,7,11,AZ);b(7,7,7,13,7,9,AZ)
    b(8,5,15,12,9,15,W);glyph(a,8,5,15,'+',ink=AZ)
    awning(a,6,16,14,18,5,SL)
    rover(a,21,8,'medical')
    if a.r=='A':awning(a,21,1,26,6,6,SN)
    if a.r=='E':b(3,2,15,5,2,15,BR)
    mark(a,'接诊',10,13);mark(a,'病房',10,6);mark(a,'救护车位',23,17)

def dorm(a):
    b,p=a.box,a.put
    path(a,1,1,26,21)
    for x in (2,15):
        shell(a,x,2,x+10,18,x+5)
        b(x+1,2,7,x+9,5,7,STL);b(x+4,2,7,x+6,4,7,AIR)
        for i in (x+2,x+7):
            for k in (8,13):bed(a,i,k,'green_carpet' if a.r=='A' else BEDS)
            b(i,2,3,i+1,2,4,STL);b(i,3,3,i+1,3,3,GL)
        for i in (x+1,x+9):
            b(i,2,9,i,3,12,CR)
        roof(a,x,2,x+10,18,7)
        b(x+2,5,19,x+8,5,20,SL)
        mark(a,'宿舍',x+5,13);mark(a,'洗浴间',x+5,5)
    patch(a,11,20,16,22,P)
    for i in (3,20):bench(a,i,20)
def mess(a):
    b,p=a.box,a.put
    pad(a,1,1,23,17)
    shell(a,2,2,22,13,12)
    b(3,2,6,21,4,6,C);b(6,2,6,8,4,6,AIR);b(11,3,6,19,4,6,AIR)
    b(11,2,6,19,2,6,STL)
    for i in [5,8,11,14,17]:
        p(i,2,3,'blast_furnace[facing=south]');p(i,4,3,LOU)
    for x in (4,15):table(a,x,10,6)
    roof(a,2,2,22,13,7)
    awning(a,3,14,21,17,6)
    for x in (4,15):table(a,x,16,5)
    mark(a,'取餐口',13,7);mark(a,'厨房',7,4);mark(a,'餐厅',12,10)
def welcome(a):
    b,p=a.box,a.put
    path(a,1,1,20,13)
    shell(a,1,1,19,6,10)
    for i in (3,12):
        b(i,2,6,i+4,4,6,AIR);b(i,2,6,i+4,2,6,W)
        b(i,3,6,i+4,4,6,AIR);b(i,2,2,i+4,2,2,CR)
        b(i,3,2,i+1,3,2,PL)
        bench(a,i,10,5);bench(a,i,12,5)
    roof(a,1,1,19,6,7)
    awning(a,1,7,20,13,6)
    for i in [2,7,13,18]:p(i,5,9,L)
    mark(a,'登记窗口',5,7);mark(a,'物资领取',14,7);mark(a,'后勤间',10,4)
def depot(a):
    b,p=a.box,a.put
    pad(a,0,1,26,19)
    shell(a,2,2,18,15,None,h=7,mat=BR if a.r=='E' else C,window=False)
    b(6,2,15,13,6,15,AIR)
    for x in [3,7,11,15]:
        b(x,6,2,x+2,7,2,GL)
        b(x,7,15,x+2,7,15,MG)
    for i in (2,18):b(i,6,4,i,7,12,GL)
    for i in (3,13):
        for z in (3,8):
            a.crates(i,2,z,4,3,3);b(i,5,z,i+3,5,z+2,SH)
    roof(a,2,2,18,15,9)
    b(4,7,16,15,7,18,SL)
    for i in (5,14):a.stripes(i,2,15,i,6,15)
    for i in (7,12):patch(a,i,15,i,19,Y)
    for k,m in ((1,AZ),(7,W),(13,{'A':HONEY,'M':TC,'E':NAV}[a.r])):boxcar(a,20,k,8,m)
    mark(a,'库房通道',10,7);mark(a,'装卸口',10,16)
def garage(a):
    b,p=a.box,a.put
    pad(a,0,1,28,19)
    for i in (2,14,26):
        for k in (2,8,14):
            b(i,2,k,i,8,k,C);a.stripes(i,2,k,i,4,k)
        b(i,8,2,i,8,14,P)
    b(2,2,2,26,7,2,a.local);b(3,5,2,25,6,2,GL)
    b(2,8,14,26,8,14,AZ)
    for i in (6,18):
        b(i,2,3,i+5,2,3,G);b(i,3,3,i+1,3,3,CR)
        b(i+2,3,3,i+4,3,3,'blast_furnace[facing=south]')
        for x in (i-2,i+6):patch(a,x,7,x,19,Y)
        b(i,7,9,i+3,7,9,L)
    roof(a,2,2,26,14,9)
    if a.r=='E':
        for x in (2,26):b(x,2,3,x,7,13,BR);b(x,5,5,x,6,11,GL)
    rover(a,6,9)
    b(18,2,6,18,3,8,G);b(22,2,6,22,3,8,G)
    b(18,4,6,22,4,6,Y)
    mark(a,'维修工位',20,11);mark(a,'零件台',8,5)
def water(a):
    b,p=a.box,a.put
    pad(a,1,1,21,16)
    x,z=6,6
    high={'A':10,'M':7,'E':5}[a.r]
    for i in (x-2,x+2):
        for k in (z-2,z+2):b(i,2,k,i,high,k,P)
    for j in range(3,high,3):a.wall(4,j,4,8,j,8,BAR)
    disc(a,x,high,z,5,P)
    for y in range(high+1,high+6):disc(a,x,y,z,4,AZ if y in (high+2,high+3) else W,True)
    disc(a,x,high+6,z,4,W);disc(a,x,high+7,z,2,STL);p(x,high+8,z,LOU)
    b(3,2,6,3,high,6,TE)
    b(3,2,7,3,2,13,TE);b(3,2,13,15,2,13,TE)
    shell(a,13,2,21,10,17);roof(a,13,2,21,10,7)
    a.consoles(14,2,3,5)
    for i in (6,10,14):
        b(i,2,14,i+1,2,15,STL);b(i,3,14,i+1,3,14,AZ)
        p(i,4,14,BAR)
    if a.r=='M':awning(a,5,12,16,17,6,SD)
    mark(a,'净水操作台',17,6);mark(a,'取水台',10,16)
def power(a):
    b,p=a.box,a.put
    pad(a,0,1,23,16);shell(a,1,2,10,12,6,mat=C)
    for i in (2,8):
        b(i,2,4,i+1,3,8,G)
        b(i,4,4,i+1,4,7,LOU)
        b(i,3,9,i+1,3,9,Y)
    roof(a,1,2,10,12,7,'M')
    for i in (2,8):b(i,7,3,i,10,3,G);p(i,11,3,DS)
    for k in (2,9):
        for i in (14,21):b(i,2,k+2,i,4,k+2,P)
        for j in range(5):
            y=5-j//2
            b(13,y,k+j,22,y,k+j,NAV)
            for i in [13,16,19,22]:p(i,y,k+j,DK)
            if j in (0,4):b(13,y,k+j,22,y,k+j,'polished_deepslate')
        for i in (14,17,20):p(i,5,k+1,PAN)
    mark(a,'发电机房',6,8);mark(a,'光伏阵列',17,14)
def heli(a):
    p,b=a.put,a.box
    if a.r=='M':
        for i in range(2,27):
            for k in range(2,27):
                if abs(i-14)+abs(k-14)<=20:p(i,1,k,SS)
    if a.r=='E':
        pad(a,1,1,27,27)
        for i in range(2,27,4):
            for k in (1,27):b(i,1,k,i+1,1,k,W)
    if a.r=='A':
        disc(a,14,1,14,14,'packed_mud')
        for i in (3,24):
            for k in (3,23):patch(a,i,k,i+1,k+2,'iron_block')
    disc(a,14,1,14,13,G);disc(a,14,1,14,13,P,True);disc(a,14,1,14,10,Y,True)
    for i in (9,17):patch(a,i,8,i+2,20,W)
    patch(a,12,13,16,15,W)
    for i,k in [(2,14),(26,14),(14,2),(14,26),(5,5),(23,5),(5,23),(23,23)]:p(i,1,k,L)
    for i in [2,26]:
        for k in (3,25):b(i,2,k,i,3,k,BAR);p(i,4,k,L)
    b(1,2,4,1,10,4,BAR)
    for i in range(2,8):
        j=10-(i-2)//3
        b(i,j,4,i,j+int(i<5),4,R if i%2==0 else W)
    mark(a,'转运坪中心',14,14)
def lookout(a):
    p,b=a.put,a.box
    pad(a,1,1,11,13)
    for x in (2,10):
        for k in (2,10):
            b(x,2,k,x,10,k,a.local if a.r!='A' else P)
            b(x,2,k,x,3,k,P)
    a.wall(2,6,2,10,6,10,P)
    b(4,6,10,5,6,10,AIR)
    # Switchback stair with a fully open landing.
    b(3,6,3,9,6,5,S)
    stair(a,4,10,2,5)
    b(1,11,1,11,11,11,S);b(7,11,5,8,11,9,AIR)
    stair(a,7,5,7,5,direction=1)
    a.wall(1,12,1,11,12,11,BAR)
    a.wall(2,12,2,10,12,10,W)
    a.wall(2,13,2,10,14,10,MG)
    for i in (2,10):
        for k in (2,10):b(i,12,k,i,15,k,C)
    a.wall(2,15,2,10,15,10,AZ);b(1,16,1,11,16,11,a.trim)
    b(3,12,3,6,12,3,PL);b(3,13,3,6,13,3,MG)
    b(5,16,5,5,19,5,BAR);p(5,20,5,'lightning_rod')
    mark(a,'折梯平台',6,4,7);mark(a,'观察室',5,6,12)
    a.view=(26,25)

def specialty(a):
    b,p=a.box,a.put
    if a.r=='A':
        path(a,0,1,31,21)
        for x in (1,18):
            b(x,1,2,x+12,1,16,PL)
            a.wall(x+1,2,2,x+11,5,16,SN)
            a.wall(x+1,2,2,x+11,2,16,AZ)
            for j in range(7):
                y=6+j//2
                for i in {x+j,x+12-j}:
                    for k in (2,16):b(i,6,k,i,y,k,SN)
                    b(i,y,1,i,y,17,SN if j not in (1,6) else SKY)
            for i in (x+1,x+11):
                for k in (4,9,14):
                    b(i,3,k-1,i,4,k,MG)
                    b(i,2,k+1,i,5,k+1,AL)
            b(x+4,2,16,x+8,5,16,AIR)
            for j in (4,10):
                for i in (x+2,x+9):bed(a,i,j)
            mark(a,'巡诊帐篷',x+6,9)
        awning(a,3,18,28,21,5,SN)
        for i in [9,19]:bench(a,i,20,4)
        tree(a,15,5,11,True)
        mark(a,'等候廊',15,20)
    elif a.r=='M':
        path(a,1,1,30,22)
        shell(a,2,2,29,10,15,mat=SS)
        for i in [4,20]:table(a,i,6,7)
        roof(a,2,2,29,10,7)
        for x in (2,23):
            b(x,7,11,x+6,7,20,SS)
            for i in (x,x+6):
                for k in [12,16,20]:b(i,2,k,i,6,k,WT)
            b(x,8,11,x+6,8,20,SD)
            b(x,6,20,x+6,6,20,AZ)
            for j in (8,12,16):a.wall(x+1,j,3,x+5,j,7,P)
            for j in (9,10,11,13,14,15):a.wall(x+1,j,3,x+5,j,7,SS)
            for i in (x+1,x+5):
                for k in (3,7):b(i,9,k,i,16,k,WT)
            for k in (3,7):
                for i in [x+2,x+4]:b(i,13,k,i,15,k,DK)
            b(x,17,2,x+6,17,8,SD)
            bench(a,x+2,14)
        for i in (10,21):palm(a,i,16,9)
        patch(a,13,14,18,17,STL);patch(a,14,15,17,16,'water')
        mark(a,'会谈室',15,6);mark(a,'西廊',5,18);mark(a,'东廊',26,18)
    else:
        # Road freight apron, two pull-in bays, an open delivery aisle and pallets.
        patch(a,0,0,31,9,G)
        for i in (1,8,16,23):patch(a,i,1,i,9,W)
        for i in (1,16):patch(a,i,9,i+7,9,Y)
        for k in (1,5):patch(a,12,k,12,k+1,Y)
        rover(a,2,0)
        for i in (17,21):a.post(i,8)
        pad(a,25,0,31,9)
        a.crates(26,2,2,4,3,2)
        a.crates(27,2,6,3,2,1)
        pad(a,0,8,30,21)
        shell(a,2,10,23,19,None,h=7,mat=BR)
        b(9,2,19,15,6,19,AIR);b(9,2,10,15,6,10,AIR)
        roof(a,2,10,23,19,9)
        for i in (3,18):
            a.crates(i,2,11,4,4,3)
            b(i,2,16,i+3,2,16,PL)
        awning(a,3,20,22,22,7,DS)
        boxcar(a,25,10,7,AZ)
        b(24,2,19,24,11,19,P)
        b(21,11,19,30,11,19,Y)
        b(29,6,19,29,10,19,'chain')
        p(29,5,19,Y)
        mark(a,'货车泊位',19,6);mark(a,'转运厅',12,15);mark(a,'吊装区',27,19)
def make(r,n):
    a=unit(r,n)
    [gate,hq,clinic,dorm,mess,welcome,depot,garage,water,power,heli,lookout,specialty][n-1](a)
    if n==11:
        for i,k in ((6,25),(21,3)):
            a.put(i,1,k,a.base)
    if n==1:
        for x in (1,18):a.box(x,2,9,x+1,4,9,a.local)
    if n==10:
        a.box(2,2,12,3,5,12,a.local);a.box(8,2,12,9,5,12,a.local)
    a.anchor=[(a.w//2,2,a.d-1)]
    return a
def finish(a):
    for (i,j,k),m in list(a.b.items()):
        if m==GR and (i,j+1,k) in a.b and a.b[i,j+1,k] not in ('grass','fern'):
            a.put(i,j,k,'dirt')
    return a.finish()

axon.RGB.update({AZ:(33,146,206),SKY:(77,167,211),PAN:(42,83,122),I:(201,207,205),
                 W:(227,232,231),SN:(229,229,214),GL:(89,141,156),NAV:(54,79,116)})

# Local layouts are hand composed. No candidate-site or world code is run.
# Origins are the north-west plot corners. Gates face outwards, towers face
# inward at the south edge so their ground-level access stays inside the wall.
TOWERS={
 'A':[(11,11),(139,11),(144,66),(146,103),(8,100),(9,54)],
 'M':[(9,12),(141,15),(146,46),(146,99),(7,96),(5,64)],
 'E':[(9,13),(139,14),(148,53),(147,98),(7,104),(6,53)]}
REAR={'A':(78,4),'M':(111,4),'E':(46,3)}
LOTS={
 'A':[(69,110),(72,49),(108,68),(49,12),(29,45),(46,88),(15,71),(99,21),(26,14),(22,97),(130,30),TOWERS['A'][0],(110,96)],
 'M':[(43,112),(48,40),(76,83),(110,36),(84,8),(24,90),(24,11),(53,9),(16,41),(130,65),(114,85),TOWERS['M'][0],(76,54)],
 'E':[(72,107),(63,45),(73,72),(23,55),(96,49),(37,87),(26,24),(107,24),(7,83),(121,50),(115,78),TOWERS['E'][0],(74,14)]}
# Follow each compound's own silhouette. Only the gatehouse cross-sections
# interrupt the masonry loop. Neither driveways nor trees can trim this wall.
LINES={
 'A':[(69,117),(49,122),(22,120),(6,119),(4,103),(9,83),(5,66),(7,46),(6,21),(9,8),(49,6),(78,9),(102,9),(127,7),(154,8),(161,24),(162,59),(160,91),(163,121),(113,126),(93,117)],
 'M':[(43,119),(31,115),(19,117),(4,114),(3,89),(2,63),(10,55),(6,31),(6,9),(21,6),(64,4),(108,4),(111,9),(135,9),(153,10),(160,31),(162,61),(157,76),(163,92),(162,117),(122,119),(95,115),(67,119)],
 'E':[(72,114),(52,111),(30,123),(5,123),(3,104),(4,75),(3,52),(9,39),(6,25),(6,8),(46,8),(70,8),(105,6),(153,8),(157,34),(164,51),(164,70),(149,76),(147,91),(163,96),(163,116),(134,115),(106,120),(96,114)]}
ROUTES={
 'A':[[(81,135),(81,89),(77,79),(63,70),(63,47),(68,41),(84,41),(90,35),(90,0)],
      [(15,94),(41,94),(55,79),(77,79),(106,92),(141,92)],[(44,77),(63,65)],[(84,41),(106,47),(127,56),(139,63)],[(63,47),(38,40),(19,43)]],
 'M':[[(55,135),(55,101),(51,89),(51,75),(43,66),(43,35),(58,34),(80,34),(98,31),(111,30),(123,22),(123,0)],
      [(21,65),(43,66),(69,69),(70,80),(109,80),(109,104),(142,104)],[(43,35),(24,35)],[(109,80),(115,62),(143,61)]],
 'E':[[(84,135),(84,103),(77,98),(66,98),(64,95),(64,79),(56,71),(56,49),(58,41),(58,0)],
      [(16,47),(40,48),(56,49)],[(13,79),(32,82),(64,81)],[(84,99),(108,97),(111,74),(139,72)],[(59,41),(92,41),(117,47),(142,47)],[(59,23),(71,20),(82,18)]]}
def instances(r):
    for n,(x,z) in enumerate(LOTS[r],1):
        yield n,x,z,False,'F' if n==1 else 'T1' if n==12 else str(n)
    yield 1,*REAR[r],True,'R'
    for i,(x,z) in enumerate(TOWERS[r][1:],2):
        yield 12,x,z,i in (4,5),'T'+str(i)
def locate(f,x,z,turn,i,k):
    return (x+f.w-1-i,z+f.d-1-k) if turn else (x+i,z+k)
def oriented(m,turn):
    if not turn or '[' not in m:return m
    name,attrs=state(m)
    reverse={'north':'south','south':'north','east':'west','west':'east'}
    return encode(name,{reverse.get(k,k):reverse.get(v,v) for k,v in attrs.items()})
def walltrace(r):
    trace=[]
    for start,end in zip(LINES[r],LINES[r][1:]):
        if start==REAR_LINE[r]:continue
        # Walk the grid orthogonally, including the elbow of every diagonal.
        prev=start
        for x,z in line(start,end):
            if x!=prev[0] and z!=prev[1]:trace.append((x,prev[1]))
            trace.append((x,z));prev=x,z
    return list(dict.fromkeys(trace))
REAR_LINE={r:(x,z+5) for r,(x,z) in REAR.items()}
def enclosure(a):
    a.boundary=walltrace(a.r)
    for i,(x,z) in enumerate(a.boundary):
        a.put(x,2,z,THEME[a.r][7])
        a.box(x,3,z,x,5,z,SS if a.r=='M' else C)
        a.put(x,5,z,AZ if i%12 in (0,1) else W)
        if i%6==0:
            a.box(x,2,z,x,5,z,P);a.put(x,6,z,SL)
            if i%42==0:
                a.box(x,6,z,x,8,z,BAR);a.put(x,9,z,L)
def wall_openings(r):
    return [(LOTS[r][0][0]+12,LOTS[r][0][1]+7),(REAR[r][0]+12,REAR[r][1]+5)]
TREES={
 'A':[(14,47),(28,53),(52,36),(85,19),(86,31),(71,84),(42,64),(61,61),(41,104),(91,89),(101,76),(103,96),(115,63),(136,74),(100,119),(49,15),(37,26),(72,105),(156,62),(24,124),(81,6),(151,85),(52,118)],
 'M':[(21,78),(26,76),(32,76),(15,67),(61,85),(69,84),(70,97),(71,108),(80,109),(90,109),(118,69),(124,69),(100,33),(99,45),(110,54),(92,48),(38,52),(37,40),(33,66),(116,118),(135,121)],
 'E':[(11,53),(14,49),(7,72),(36,79),(52,54),(55,60),(68,90),(65,95),(50,107),(23,109),(27,109),(98,104),(97,72),(125,62),(131,64),(139,74),(149,83),(151,87),(145,113),(103,35),(57,29),(56,25),(124,112),(149,44),(16,35),(13,32)]}
def line(pos,end):
    x,z=pos;u,v=end
    steps=max(abs(x-u),abs(z-v))
    for t in range(steps+1):
        f=t/max(1,steps)
        yield round(x+(u-x)*f),round(z+(v-z)*f)
def base(r):
    w,d=168,136
    a=Site(r+'00',THEME[r][1],'SITE',w,d,'','',4,60)
    a.view={'A':(29,39),'M':(25,40),'E':(23,38)}[r]
    a.r=r;a.rooms=[];a.rng.seed(272+ord(r))
    inside=Image.new('L',(w,d))
    g=ImageDraw.Draw(inside);g.polygon(LINES[r],fill=255)
    for road in ROUTES[r]:g.line(road,fill=255,width=9)
    margin=inside.filter(ImageFilter.MaxFilter(13))
    outer=margin.filter(ImageFilter.MaxFilter(9))
    for i in range(w):
        for k in range(d):
            far=not margin.getpixel((i,k))
            if not outer.getpixel((i,k)) or far and (sin(i*.24)+cos(k*.31)+a.rng.random())<.75:continue
            if not inside.getpixel((i,k)) and min(i,w-1-i,k,d-1-k)<1 and a.rng.random()<.42: continue
            f=sin(i*.14+k*.08)+cos(k*.21)+a.rng.random()*.8
            if r=='A':soil=GR if f>.88 else a.rng.choice(['coarse_dirt','coarse_dirt','packed_mud',TC])
            elif r=='M':soil='sand' if f<1.7 else a.rng.choice(['sand','sandstone','smooth_sandstone'])
            else:soil=GR if f>-.66 else a.rng.choice([GR,'moss_block','coarse_dirt'])
            a.put(i,0,k,'sandstone' if r=='M' else 'dirt')
            a.put(i,1,k,soil)
            if far and f>.4:a.put(i,2,k,soil)
            if far and f>1.75:a.put(i,3,k,soil)
            if not inside.getpixel((i,k)) and a.rng.random()<.035 and not far:
                if soil==GR:a.put(i,2,k,'grass')
                if soil=='sand':a.put(i,2,k,'dead_bush')
    for j,road in reversed(list(enumerate(ROUTES[r]))):
        raster=Image.new('L',(w,d))
        p=ImageDraw.Draw(raster)
        p.line(road,fill=1,width=9 if j==0 else 7,joint='curve')
        p.line(road,fill=2,width=7 if j==0 else 5,joint='curve')
        if j==0:trunk=raster
        for i in range(w):
            for k in range(d):
                t=raster.getpixel((i,k))
                if not t:continue
                edge={'A':'packed_mud','M':'sandstone','E':P}[r]
                m={'A':'dirt_path','M':'packed_mud','E':G}[r] if j==0 else {'A':'coarse_dirt','M':'gravel','E':'stone'}[r]
                a.put(i,1,k,edge if t==1 else m)
                a.put(i,2,k,AIR);a.put(i,3,k,AIR)
        if j==0:
            for u,v in zip(road,road[1:]):
                for p,(i,k) in enumerate(line(u,v)):
                    if p%8<3:a.put(i,1,k,W if r=='E' else SS if r=='A' else Y)
    enclosure(a)
    # One reusable door or tower plan may appear at several points in a camp.
    for n,x,z,turn,tag in instances(r):
        f=make(r,n)
        a.rooms.append((x,z,x+f.w-1,z+f.d-1))
        for (i,j,k),m in f.b.items():
            xx,zz=locate(f,x,z,turn,i,k)
            a.put(xx,j,zz,oriented(m,turn))
        for name,i,j,k in f.points:
            xx,zz=locate(f,x,z,turn,i,k)
            mark(a,f.id+' '+tag+' '+name,xx,zz,j)
        if n not in (1,11,12):
            xx=x+f.w//2;zz=z+f.d-1
            for t in range(1,5):
                for i in range(xx-1,xx+2):
                    if a.b.get((i,1,zz+t)) in (GR,'sand','coarse_dirt','moss_block',TC) and not trunk.getpixel((i,zz+t)):
                        a.put(i,1,zz+t,THEME[r][7])
    gx,gz=LOTS[r][0]
    front,rear=wall_openings(r)
    a.anchor=[(front[0],2,front[1]+8),(rear[0],2,rear[1]-8)]
    a.trunk=trunk
    for i,k in TREES[r]:
        if (i,1,k) not in a.b or (i,2,k) in a.b or trunk.getpixel((i,k)) or any(x<=i<=u and z<=k<=v for x,z,u,v in a.rooms):continue
        if r=='A':tree(a,i,k,a.rng.randint(8,12),True)
        elif r=='M':palm(a,i,k,a.rng.randint(8,12))
        else:a.pine(i,2,k,a.rng.randint(8,12))
    # A cutaway terrain edge can shed tiny disconnected fragments. Keep the
    # continuous landmass, including the full approach paths.
    seen={(gx,gz)};todo=list(seen)
    while todo:
        i,k=todo.pop()
        for dx,dz in DIR.values():
            near=(i+dx,k+dz)
            if near not in seen and (i+dx,1,k+dz) in a.b:
                seen.add(near);todo.append(near)
    a.b={pos:m for pos,m in a.b.items() if (pos[0],pos[2]) in seen}
    return finish(a)
