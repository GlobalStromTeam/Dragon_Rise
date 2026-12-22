"""Pixel patterns for webbing, cylinder light bands and two-sided alpha grilles."""
from math import hypot
from PIL import ImageDraw

def decorate(im,mat,detail,rgb):
    w,h=im.size
    d=ImageDraw.Draw(im)
    def rect(x,y,X,Y,c,t=0):d.rectangle((x,y,X,Y),rgb(c,t))
    def seg(x,y,X,Y,c,t=0):d.line((x,y,X,Y),rgb(c,t))
    clear=(0,0,0,0)
    if detail in ('harness','diagonal','diagonal_r','pilot_high','pilot_low'):
        mid=w//2
        for y in range(3,h-1,4):
            seg(1,y,w-2,y,mat,-12)
            seg(2,y+1,w-3,y+1,mat,6)
        for x in (1,w-2):seg(x,1,x,h-2,mat,-12)
        if detail.startswith('diagonal'):
            a,b=3,w-5
            if detail.endswith('_r'):a,b=b,a
            for dx,k in enumerate((-8,9,-6,-10)):
                seg(a+dx,0,b+dx,h-1,'web',k)
            x=round(.68*b+.32*a)
            y=h-4
            rect(x-1,y,x+3,y+2,'ash')
            rect(x,y,x+2,y+1,'steel')
            seg(x+1,y,x+1,y+1,'brick')
        else:
            for side in (-1,1):
                x=mid+side*5-(side==1)
                u=mid+side*2-(side==1)
                a=x if detail!='pilot_low' else mid+side*4-(side==1)
                b=mid+side*4-(side==1) if detail=='pilot_high' else u
                for off,k in enumerate((-10,8,-10)):
                    seg(a+off-1,0,b+off-1,h-1,'web',k)
                if detail!='pilot_low':
                    X=round(a*.7+b*.3)
                    y=4
                    rect(X-2,y,X+1,y+2,'iron')
                    seg(X-2,y,X+1,y,'steel',17)
                    seg(X-1,y+1,X,y+1,'ink')
            if detail!='pilot_high':
                for i,c in enumerate(('web','ink','web')):
                    seg(0,h-5+i,mid,h-3+i,c)
                    seg(w-1,h-5+i,mid-1,h-3+i,c)
                rect(mid-3,h-5,mid+2,h-1,'ash')
                rect(mid-3,h-5,mid+2,h-4,'steel')
                rect(mid-2,h-4,mid+1,h-2,'brick')
                seg(mid-2,h-4,mid+1,h-4,'red')
    if detail in ('round','bottle','filter','motor'):
        for x in range(w):
            u=(x+.5)/w
            shade=-44 if u<.09 or u>.88 else -21 if u<.2 or u>.78 else 16 if u<.38 else 0
            seg(x,0,x,h-1,mat,shade)
            for y in (0,h-1):
                seg(x,y,x,y,mat,shade+(16 if y==0 else -18))
        if detail in ('bottle','filter','motor'):
            for y in (h//5,h-h//5-1):
                for x in range(w):
                    v=0 if x in range(2,w-2) else -32
                    belt='steel' if detail=='bottle' else 'iron' if detail=='filter' else 'ash'
                    seg(x,y-1,x,y-1,belt,v+22)
                    seg(x,y,x,y,belt,v)
                    seg(x,y+1,x,y+1,mat,v-35)
            if detail=='bottle':
                for y in (h//5,h-h//5-1):
                    rect(w//2-1,y-1,w//2+1,y,'ash')
                    seg(w//2-1,y-1,w//2,y-1,'iron')
        if w>5:seg(2,1,2,2,mat,33)
    if detail in ('roundcap','lens','plug','lid','selector'):
        cx,cy=(w-1)/2,(h-1)/2
        r=min(w,h)/2
        for y in range(h):
            for x in range(w):
                rr=hypot(x-cx,y-cy)/r
                c,t=mat,0
                if rr>.99:c,t=mat,-34
                elif rr>.73:t=24 if x+y<=cx+cy else -19
                elif rr>.59:t=-21
                elif detail=='lens':
                    c,t='glass',(-16 if y<cy else 9)
                    if x<cx and y<cy:t=50
                elif detail=='plug':
                    c,t='tan',(-19 if x>cx else 0)
                elif detail=='lid':c,t='ash',-24
                else:t=6
                d.point((x,y),rgb(c,t))
        if detail=='selector':seg(w//2,1,w//2,h//2,'hi')
        if detail=='plug':rect(3,h//2-1,w-4,h//2,'ink')
    if detail in ('mesh','slots','guard','louver'):
        d.rectangle((0,0,w-1,h-1),clear)
        if detail=='mesh':
            for x in range(0,w,4):
                seg(x,0,x,h-1,'iron')
            for y in range(0,h,4):
                seg(0,y,w-1,y,'rim')
                seg(0,y+1,w-1,y+1,'iron')
            for x in range(0,w,4):
                for y in range(0,h,4):d.point((x,y),rgb('iv'))
        if detail=='slots':
            for x in (0,11,22):
                rect(x,0,x+1,h-1,'iv')
                seg(x,1,x,h-2,'rim')
            for y in range(0,h,7):
                rect(0,y,w-1,y+3,'iv')
                seg(0,y+2,w-1,y+2,'lip')
                seg(0,y,w-1,y,'hi')
        if detail=='guard':
            for radius in (5,8,10):
                d.ellipse((10-radius,10-radius,10+radius,10+radius),outline=rgb('lip'))
            for a,b in ((10,0),(0,10),(3,3),(17,3)):
                seg(a,b,20-a,20-b,'steel')
            rect(8,8,12,12,'iron')
            rect(9,9,11,11,'rim')
        if detail=='louver':
            for y in range(0,h,3):
                seg(0,y,w-1,y,'lip')
                seg(0,y+1,w-1,y+1,'gun')
            seg(w//2,0,w//2,h-1,'steel')
    if detail=='blades':
        d.rectangle((0,0,w-1,h-1),rgb('ink'))
        d.ellipse((1,1,19,19),fill=rgb('boot'))
        for pts in [[(9,9),(6,3),(11,2),(11,9)],[(9,11),(3,14),(2,9),(9,9)]]:
            for i in range(2):
                d.polygon(pts,fill=rgb('gun'))
                pts=[(20-x,20-y) for x,y in pts]
        d.ellipse((7,7,13,13),fill=rgb('ash'))
    if detail=='treads':
        for i in range(1,7):
            y=i*7-4
            rect(1,y,w-2,y+1,'iron')
            seg(1,y,w-2,y,'rim')
    if detail=='void':
        d.rectangle((0,0,w-1,h-1),clear)
    elif detail=='wheel':
        d.rectangle((0,0,14,14),clear)
        d.ellipse((0,0,14,14),outline=rgb('ash'),width=2)
        d.ellipse((0,0,14,14),outline=rgb('iron'))
        for a,b in ((2,2),(12,2)):
            seg(a,b,14-a,14-b,'gun')
        rect(6,6,8,8,'iron')
        d.point((7,7),rgb('boot'))
    elif detail=='inset':
        d.rectangle((1,1,w-2,h-2),outline=rgb(mat,-43))
        seg(2,h-2,w-3,h-2,mat,21)
        for x in (2,w-3):
            d.point((x,2),rgb('ash'))
            d.point((x,3),rgb('rim'))
        seg(3,h//2,w-4,h//2,mat,-22)
    elif detail=='recess':
        for x in range(15):
            for y in range(15):
                r=hypot(x-7,y-7)
                c='ash' if r>=7 else 'gun' if r>5.9 else 'iron' if r>5.1 else 'boot' if r>4 else 'ink'
                d.point((x,y),rgb(c,int((y-7)*3) if r>4 else -9))
        seg(4,12,10,12,'steel')
        seg(3,11,4,11,'lip')
    elif detail=='stamp':
        rect(0,0,w-1,h-1,'ash')
        seg(1,1,w-2,1,'hi')
        seg(1,2,w-3,2,'iron')
    elif detail=='ports':
        for x in (1,5,9):rect(x,1,x+1,3,'ash')
    elif detail=='seat':
        for x in range(2,7):seg(x,0,x,h-1,'ash' if 2<x<6 else 'gun')
