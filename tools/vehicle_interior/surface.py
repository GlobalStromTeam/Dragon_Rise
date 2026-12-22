"""Small, deterministic pixel materials. Atlas coordinates are shared by all instances."""
from PIL import Image, ImageDraw
from patterns import decorate
from math import cos, sin, pi

# Liner, shadow, hinge, upholstery and webbing samples from the supplied Mk 4M.
palette = dict(sage='626d58',iv='d0d0c8', hi='e3e3df', rim='b0b0a9', lip='95958f', iron='7f7f7a',
               gun='535353', ash='424242', boot='222523', rubber='2c312e', ink='171c1b',
               pad='37413e', web='202624', tan='b07a4f', belt='785637', steel='a2a6a1',
               brick='a54135', red='cf5841', green='83b978', gold='e7af53', glass='31484c',
               slate='485358', bag='656447', drab='494e3b', paper='ededea', lamp='e2f7f2')
palette = {k:bytes.fromhex(v) for k,v in palette.items()}
tiles = {}
SIDE = 512

def rgb(c,delta=0):
    return tuple(min(255,max(0,i+delta)) for i in palette[c])

def tile(mat,w,h,detail='',tone=0):
    w,h = max(1,round(w)),max(1,round(h))
    key=mat,w,h,detail,tone
    if key in tiles:
        return key
    im=Image.new('RGBA',(w,h),rgb(mat,tone))
    tiles[key]=im
    d=ImageDraw.Draw(im)
    def line(x,y,X,Y,c=mat,t=0):
        d.line((x,y,X,Y),rgb(c,t))
    def rect(x,y,X,Y,c=mat,t=0):
        if x<=X and y<=Y:
            d.rectangle((x,y,X,Y),rgb(c,t))
    def dot(x,y,c,t=0):
        d.point((x,y),rgb(c,t))
    def bolt(x,y):
        dot(x,y+1,mat,tone-46)
        dot(x,y,mat,tone+29)
    def cham(x,y,r,c):
        d.polygon([(x-r,y-1),(x-r+1,y-r),(x+r-1,y-r),(x+r,y-1),
                   (x+r,y+1),(x+r-1,y+r),(x-r+1,y+r),(x-r,y+1)],rgb(c))
    if min(w,h)>1 and max(w,h)>=4 and mat not in ('lamp','ink','glass','web'):
        lift=10 if mat in ('boot','pad','bag','rubber') else 23
        line(0,h-1,w-1,h-1,mat,tone-lift)
        if w>=4:
            line(0,0,w//3,0,mat,tone+lift)
            line(w*2//3,0,w-2,0,mat,tone+lift//2)
        if h>=7:
            line(0,1,0,h//3,mat,tone+lift//2)
            line(w-1,h//2,w-1,h-2,mat,tone-lift//2)
        if min(w,h)>=7:
            line(1,1,2,1,mat,tone+6)
            line(w-4,h-3,w-3,h-3,mat,tone-6)
    if detail in ('cover','liner','deck','slit','step','gate','vents','sink'):
        for x in {1,w-2}:
            for y in {1,h-3}: bolt(x,y)
    if detail=='liner':
        line(2,h-5,w-3,h-5,'rim')
        line(2,h-4,w-3,h-4,'hi')
        rect(2,3,4,4,'lip')
        line(2,3,3,3,'iron')
        for x in range(2,w-1,3):
            dot(x,h//2,'lip')
            dot(x,h//2+1,'hi')
    elif detail=='gate':
        for y in range(3,h-2,5):
            line(2,y,w-3,y,mat,-21)
            line(2,y+1,w-3,y+1,mat,14)
    elif detail in ('deck','step','slit'):
        for y in range(2,h-2,3 if detail=='deck' else 2):
            for x in range(2+y%2,w-2,4 if detail=='deck' else 2):
                if detail=='slit':
                    dot(x,y,'ash')
                else:
                    line(x,y,x+1,y,mat,-19)
                    line(x,y-1,x+1,y-1,mat,14)
    elif detail=='mat':
        for x in range(1,w-1,3):
            line(x,1,x,h-2,mat,-14)
            line(x+1,2,x+1,h-3,mat,9)
    elif detail=='cushion':
        for x in (1,w-2):
            line(x,1,x,h-2,mat,-13)
        for y in range(3,h-2,4):
            line(2,y,w-3,y,mat,-12)
            line(3,y+1,w-4,y+1,mat,7)
    elif detail=='vents':
        for y in range(2,h-1,2):
            line(2,y,w-3,y,'ink')
            line(2,y+1,w-3,y+1,mat,12)
    elif detail=='sink':
        for x in range(2,w-2,2):
            line(x,2,x,h-3,'boot')
    elif detail=='stripes':
        for x in range(-h,w,4):
            line(x,0,x+h,h,'gold')
            line(x+1,0,x+h+1,h,'gold')
    elif detail=='glass':
        line(0,h-1,w-1,h-1,'slate',19)
        for x in (2,3,w-3):
            line(x,0,x-h,h,'glass',17)
        line(0,0,w-1,0,'ink')
    elif detail in ('display','nav'):
        rect(0,0,w-1,h-1,'ink')
        rect(1,1,w-2,h-2,'ink',4)
        for x in range(1,w-1,3): dot(x,h-2,'glass',11)
        for y in range(2,h-2,2): dot(1,y,'green',-29)
        if detail=='nav':
            for y in range(1,h-2,3):
                line(3,y,w-3,y,'glass',-20)
            for x in range(4,w-1,4):line(x,1,x,h-2,'glass',-18)
            line(3,h-3,8,4,'green',-29)
            line(8,4,w-4,4,'green',-29)
            rect(w-5,3,w-4,4,'gold')
        else:
            x,y=w//2,h//2
            for a in (1,-1):
                line(x+a*2,y,x+a*4,y,'green',-16)
                line(x,y+a*2,x,y+a*3,'green',-16)
            dot(x,y,'green')
        line(3,1,5,1,'green',-12)
    elif detail=='dial':
        cx,cy=w//2,h//2
        cham(cx,cy,min(cx,cy),'iron')
        cham(cx,cy,min(cx,cy)-1,'ink')
        for i in range(8):
            a=pi*(.8+i*.2)
            dot(cx+round((cx-1)*cos(a)),cy+round((cy-1)*sin(a)),'paper' if i<6 else 'red')
        line(cx,cy,cx+2,cy-2,'gold')
        dot(cx,cy,'paper')
    elif detail in ('radio','power','switch','keypad'):
        rect(0,0,w-1,h-1,'boot')
        if detail=='radio':
            rect(1,1,w//2,4,'ink')
            for x in range(2,w//2,2):
                line(x,2,x,3,'green',-12)
            for x in range(w//2+2,w-1,3):
                rect(x,1,x+1,2,'iron')
                dot(x,1,'paper')
        for y in range(5 if detail=='radio' else 1,h-1,3 if detail!='keypad' else 2):
            for x in range(1,w-1,2 if detail=='keypad' else 3):
                c='iron' if detail=='keypad' else ('red' if x==1 else 'steel')
                dot(x,y,c)
                if detail!='keypad':
                    dot(x,y+1,'slate')
                    dot(x+1,y,'ash')
    elif detail=='tag':
        rect(0,0,w-1,h-1,'paper')
        for y in range(1,h,2):line(1,y,w-2-(y%3),y,'iron')
    elif detail=='aid':
        rect(0,0,w-1,h-1,'paper')
        rect(w//2-1,1,w//2+1,h-2,'brick')
        rect(1,h//2-1,w-2,h//2+1,'brick')
    elif detail=='bag':
        for x in range(1,w,3):dot(x,1,'bag',27)
        line(1,h-3,w-2,h-3,'bag',-19)
    decorate(im,mat,detail,rgb)
    return key

def pack(out):
    atlas=Image.new('RGBA',(SIDE,SIDE))
    uv={}
    shelves=[]
    for key in sorted(tiles,key=lambda k:(-k[2],-k[1],k)):
        img=tiles[key]
        w,h=img.size
        for row in shelves:
            if row[0]+w+2<=SIDE:
                break
        else:
            y=sum(r[2] for r in shelves)
            assert y+h+2<=SIDE
            row=[0,y,h+2]
            shelves.append(row)
        x,y=row[0]+1,row[1]+1
        row[0]+=w+2
        # Extend colour one texel on all sides, including the four corners.
        for dx in (-1,1,0):
            for dy in (-1,1,0):
                atlas.paste(img,(x+dx,y+dy))
        uv[key]=(x,y,x+w,y+h)
    atlas.save(out)
    print(len(tiles),'tiles, used height',sum(r[2] for r in shelves))
    return uv
