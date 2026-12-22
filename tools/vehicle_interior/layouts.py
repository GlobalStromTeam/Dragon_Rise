from math import sin,cos,radians

def block(name):
    return dict(group=name,items=[])

def put(section,code,x,y,z,rot=0,pose=None):
    spec=[code,[round(i,5) for i in (x,y,z)],rot]
    if pose:spec.append(pose)
    section['items'].append(spec)

def cabin():
    deck,left,right,front,seats,roof,ramp=[block('apc_'+s) for s in
        ('deck','port','starboard','stations','troops','overhead','rear')]
    for z in range(-30,36,12):
        for x in (-12,0,12):put(deck,'S01',x,0,z)
        for s,b in [(1,left),(-1,right)]:
            put(b,'S02',s*18,0,z,-s*90)
            if -6<=z<30:put(b,'S04',s*13.86,24,z+.72)
            if z==30:put(b,'E06',s*14,24,z+.55,90)
        if z in (-6,18):
            put(roof,'E06',0,24,z)
    for x in (-12,0,12):put(deck,'S02',x,0,-36)
    for s,b in [(1,left),(-1,right)]:
        for z in (-6,6,18,30):
            folded=s==-1 and z in (18,30)
            put(seats,'A02',s*17.62,0,z+1.68 if z==-6 else z,-s*90,{'pan':[-80,0,0]} if folded else None)
        for z in (0,12,24):
            put(roof,'A06',s*7,24,z,90)
        put(front,'A01',s*8.81,0,-19.22)
        put(front,'S05',s*11.66,0,-12)
    put(front,'D01',8.81,0,-29.68)
    put(front,'D05',8.81,11.63,-35.96)
    put(front,'D03',8.81,0,-33.21)
    put(front,'D04',1.26,0,-23.66)
    put(front,'D08',-8.81,10.06,-35.96)
    put(front,'D10',-8.81,0,-26.63)
    for x in (-8.81,0,8.81):put(front,'D06',x,24,-32.94)
    put(right,'E01',-17.93,13.15,-22.66,90)
    put(right,'E02',-17.99,.87,-15.66,90)
    put(left,'E03',17.94,8.9,-27.21,-90)
    put(left,'E07',17.93,11.78,-18.07,-90)
    put(front,'E08',-10.17,14.02,-10.98)
    put(front,'E05',10,10,-10.98)
    put(ramp,'S08',0,0,36.98)
    put(ramp,'S06',0,.08,37,0,{'leaf':[90,0,0]})
    return [deck,left,right,front,seats,roof,ramp]

def basket():
    frame,screen,stations,drive,gun=[block('basket_'+s) for s in ('frame','guards','stations','drive','gun')]
    for b in (frame,screen,stations,drive,gun):
        b['at']=[0,18,0]
    put(frame,'T01',0,0,0)
    put(frame,'T02',0,-18,0)
    for i in range(8):
        a=22.5+45*i
        put(frame,'T03',16.39*sin(radians(a)),-18,16.39*cos(radians(a)),a)
        if i not in (0,4):
            a=i*45
            put(screen,('T04' if i in (1,2,6,7) else 'T05'),
                15.25*sin(radians(a)),-18,15.25*cos(radians(a)),a)
    for s in (-1,1):
        put(stations,'A04',s*7.53,-17.83,2.62)
        put(stations,'T10',s*7.75,-17.82,-6.78)
        put(stations,('D09' if s<0 else 'D07'),s*7.75,-5.82,-7.47)
        put(stations,'A05',s*7.54,-17.84,-1.74)
    put(drive,'T07',0,-17.82,0)
    put(drive,'T06',0,-17.82,10.98)
    put(gun,'T08',0,3.8,-12)
    return [frame,screen,stations,drive,gun]

def bay():
    b=block('radio_bay')
    for i in (-1,0,1):
        put(b,'S02',i*12,0,0)
        put(b,'E12',i*12,7,.06)
        put(b,'S01',i*12,0,6)
    put(b,'E15',-12,10,.26)
    put(b,'E01',0,10,.12)
    put(b,'E04',0,18,.26)
    put(b,'E02',8.57,10,.12)
    put(b,'E07',14.37,10,.12)
    put(b,'E16',0,.15,.34)
    put(b,'E08',-12,.15,.34)
    put(b,'E10',12,.15,1.82)
    return [b]

def breeches():
    b=block('towed_breeches')
    for i in range(5):
        put(b,'B0'+str(i+1),(i-2)*17,0,-7)
    return [b]
