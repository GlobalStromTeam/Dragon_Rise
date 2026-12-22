"""Shared infrastructure, two climates. Coordinates use the atlas ground at y=1."""
from random import Random
from structures import Site, AIR, GR, G, W, Y, R, P, C, S, T, K, O, BAR, SH, PL, L, B
from expansion import table
from desert import office, OX, WIN

LOTS = [(x,z) for z in (27,84,141) for x in (27,84,141) if x!=84 or z==27]


def clinic(sand):
    a = Site('clinic','野战医院','',48,48,'','',4,15)
    a.ground('sand' if sand else GR)
    a.paving(3,4,44,42)
    b,p = a.box,a.put
    office(a,13,5,34,16,8,22)
    for x in (5,31):
        # Twin canvas wards with collapsed eaves and stretcher aisles.
        for i in range(12):
            h = 5 + min(i,11-i)//2
            b(x+i,h,19,x+i,h,37,'white_terracotta' if sand else O)
            for z in (20,28,36):
                p(x+i,h,z,T)
            for z in (19,37):
                b(x+i,2,z,x+i,h-1,z,C)
        for k in (x,x+11):
            b(k,2,19,k,5,37,C)
            for z in range(21,36,4):
                b(k,4,z,k,4,z+1,WIN)
        for z in (19,37):
            b(x+4,2,z,x+7,4,z,AIR)
        for z in (21,26,31):
            for k in (x+1,x+8):
                b(k,2,z,k+1,2,z+2,'spruce_slab[type=top]')
                b(k,3,z,k+1,3,z+2,'white_carpet')
                p(k,2,z+3,PL)
        b(x+3,2,38,x+3,5,38,BAR)
        b(x+3,6,38,x+8,6,38,SH)
    b(20,8,16,26,14,16,W)
    a.sign(22,9,16,'+',R)
    b(21,12,16,25,12,16,R)
    b(21,11,16,25,11,16,R)
    table(a,17,2,10,4)
    a.anchor = [(23,2,47),(23,2,12)]
    a.points = [('病房',10,2,28),('药房',26,2,9)]
    return a.finish()


def tower(a,x,z,broken):
    b,p = a.box,a.put
    for i in (x-2,x+2):
        for k in (z-2,z+2):
            h = (i+k)%5+3 if broken else 12
            b(i,2,k,i,h,k,P)
            p(i,2,k,T)
    if broken:
        b(x-2,2,z-2,x+2,2,z-1,'cracked_stone_bricks')
        b(x-1,3,z-2,x+2,3,z-2,SH)
        return
    a.wall(x-2,6,z-2,x+2,6,z+2,T)
    b(x-3,9,z-3,x+3,9,z+3,P)
    a.wall(x-3,10,z-3,x+3,10,z+3,BAR)
    b(x-3,13,z-3,x+3,13,z+3,T)
    b(x-2,14,z-2,x+2,14,z+2,SH)
    b(x,2,z,x,9,z,C)
    b(x,2,z+1,x,9,z+1,'ladder[facing=south]')
    p(x,12,z,L)


def wreck(a,x,z):
    # Burnt-out utility truck. The cab roof has caved in on the passenger side.
    b,p = a.box,a.put
    for i in (x,x+4):
        for k in (z+1,z+6,z+8):
            b(i,2,k,i,3,k,'black_concrete')
        b(i,4,z,i,4,z+9,B)
        b(i,5,z+4,i,5,z+9,T)
        b(i,5,z+1,i,6,z+1,T)
        b(i,5,z+3,i,6,z+3,G)
    b(x+1,3,z,x+3,3,z+9,G)
    b(x+1,4,z,x+3,4,z+3,O)
    b(x+1,4,z+4,x+3,4,z+9,PL)
    b(x+1,4,z,x+3,4,z,K)
    b(x,7,z+1,x+2,7,z+3,T)
    b(x+3,6,z+2,x+4,6,z+3,SH)
    b(x,4,z+9,x+4,5,z+9,O)
    p(x,4,z+9,'red_terracotta')
    p(x+4,4,z+9,'red_terracotta')
    p(x+1,5,z+1,WIN)
    p(x+1,5,z+7,'stripped_spruce_wood')
    p(x+2,5,z+4,'cobweb')


def roads(sand):
    a = Site('roads','警戒线','',216,216,'','',4,15)
    r = Random(721 if sand else 530)
    b,p = a.box,a.put
    turf = 'sand' if sand else GR
    accent = OX if sand else O
    b(16,1,16,199,1,199,turf)
    for i in (79,136):
        for j in range(20,196):
            for k in range(-4,5):
                m = P if abs(k)==4 else 'yellow_terracotta' if not k and j%7<4 else G
                p(i+k,1,j,m)
                p(j,1,i+k,m)
    for i in (79,136):
        for j in (79,136):
            b(i-3,1,j-3,i+3,1,j+3,G)
    # The service roads end on the inner patrol track. Keep the old wheel
    # ruts even where the concrete has given way to dirt or drifted sand.
    for edge in (23,192):
        for j in range(21,195):
            for offset in range(-2,3):
                surface = ('sandstone' if sand else 'coarse_dirt') if abs(offset)==1 else 'gravel'
                if abs(offset)==2 and (edge+j*3)%7<3: surface = turf
                for x,z in ((j,edge+offset),(edge+offset,j)):
                    if min(abs(j-79),abs(j-136))<=4:
                        surface = G if abs(offset)<2 else P
                    p(x,1,z,surface)
    # Hardstand with faded concentric markings and a broken H.
    a.paving(85,85,130,130)
    for x in range(87,129):
        for z in range(87,129):
            dx,dz = x-107,z-107
            radius = (dx*dx+dz*dz)**.5
            if radius<=18:
                m = Y if radius>=16.8 else T
                if (5<=abs(dx)<=7 and abs(dz)<=10) or (abs(dz)<=1 and abs(dx)<=6): m=W
                p(x,1,z,m)
    for i in (87,128):
        for j in (87,128):
            a.pole(i,2,j,10,-1 if i>100 else 1)
            for k in (i-2,i+2): a.post(k,j)
    b(90,2,90,93,2,93,P)
    b(91,3,91,91,18,91,BAR)
    for i in range(5):
        b(92+i,15+i%2,91,92+i,18,91,accent)
    # Gate avenue, ambulance bays, inspection booth and a cracked gate beam.
    b(101,1,131,114,1,199,G)
    for i in (101,114): b(i,1,141,i,1,199,W)
    for z in range(141,200):
        if z%7<4: p(107,1,z,Y)
    for z in (148,153,158,163,168):
        for i in (88,115): b(i,1,z,i+12,1,z,W)
    for x in (88,115):
        for z in range(149,168):
            if z%5!=3: b(x,1,z,x+12,1,z,P)
    wreck(a,92,154)
    wreck(a,120,147)
    b(87,1,175,98,1,186,S)
    office(a,87,175,98,186,7,91)
    b(98,2,180,98,4,182,AIR)
    b(116,2,174,129,2,175,P)
    for i in (116,129):
        for z in (175,186): b(i,2,z,i,7,z,T)
    b(115,8,174,130,8,187,accent)
    b(121,8,174,126,8,180,AIR)
    b(119,2,182,124,3,183,PL)
    for i in (99,115):
        b(i,2,188,i+1,9,189,P)
        a.stripes(i,2,188,i+1,3,189)
    b(99,10,188,116,11,189,T)
    b(103,9,190,111,15,190,accent)
    a.sign(104,10,190,'0')
    a.sign(108,10,190,'7')
    for i in (101,102,103,104,110,111,112,113,114):
        p(i,2,184,W if i%2 else 'red_terracotta')
    for z in (144,170):
        a.pole(100,2,z,7,1)
        a.pole(115,2,z,7,-1)
    # Interrupted precast perimeter with three traversable secondary breaches.
    for side in range(4):
        for k in range(18,198):
            if side==3 and 100<=k<=115: continue
            x,z = [(18,k),(197,k),(k,18),(k,197)][side]
            d = abs(k-(57,155,114,42)[side])
            h = min(5,max(1,d-2+r.randint(-1,1)))
            if h>1:
                b(x,2,z,x,h,z,P if k%6==0 else C)
                if h==5 and r.random()>.19: p(x,6,z,BAR)
    for x in (22,193):
        for z in (22,193): tower(a,x,z,x==193 and z==22)
    for x,z in ((79,156),(32,79),(136,111),(179,136),(52,136),(156,79)):
        for k in range(-3,4):
            if k==1: continue
            i,j = (x+k,z) if x in (79,136) else (x,z+k)
            p(i,2,j,P if k%2 else 'cracked_stone_bricks')
            if k in (-3,-2,3): p(i,3,j,SH)
    a.anchor = [(107,2,199),(18,2,57),(197,2,155),(114,2,18)]
    a.points = [('检查站',94,2,181),('集结场',107,2,107)]
    for x,z in LOTS: b(x,1,z,x+47,20,z+47,AIR)
    return a.finish()
