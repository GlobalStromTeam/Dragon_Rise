"""Print plates and catalogue derived from the same block coordinates as the exports."""
from pathlib import Path
from functools import lru_cache
from PIL import Image,ImageDraw,ImageFont,ImageFilter
from structures import *
from axon import RGB, key, tint

OUT=Path('art/cold_war_07')
TEMP=Path('build/cw_atlas')
BG='#102a3b'
INK='#e2efeb'
DIM='#93bfca'
FADE='#588394'
BORDER='#527789'
GRID='#153245'
MAJOR='#1b3b50'
GOLD='#fac064'
MINT='#76dccf'
YEL='#ffc562'
CN='msyh.ttc'
BD='msyhbd.ttc'
MONO='consola.ttf'
BOLD='consolab.ttf'
HEAD='bahnschrift.ttf'
TALL='ARIALNB.TTF'
BW,BH=3360,2376
cuts={'H01':19,'B02':16,'R03':35,'W04':10,'N05':18,'S03':34,'S04':14}
extras={'H01':'门洞 19 × 9 格，灯下净高 8 格','B02':'北口平台  Y +10','R03':'裁判塔地面  Y +9','W04':'办公室地面  Y +7'}
extras.update(N05='两排宿舍  /  北侧餐厅',S01='门洞 22 × 9 格，灯下净高 8 格',S02='双入口  /  中央指挥厅',S03='三个靶区  /  西侧裁判塔',
              S04='双仓库  /  两处平交道口',S05='二楼站位  Y +8',X01='南门净空  18 × 8 格')
extras.update(S06='钟楼门厅  /  三处登机口',N06='双廊道  /  调度室站位 Y +18',
              S07='两座主罐  /  连桥站位 Y +15',N07='两座立罐  /  两座卧罐',
              S08='三座车位  /  二楼站位 Y +8',S09='锅炉大厅  /  东侧配电间',
              N08='观测廊站位 Y +11',N09='三个维修工位  /  场外吊架')
extras.update(D01='南门净空 20 × 9 格',D02='折廊入口  /  北出口站位 Y +9',
              D03='四席射棚  /  裁判室站位 Y +8',D04='三处货台  /  调度室站位 Y +8',
              D05='两翼宿舍  /  棕榈内院',D06='双登机口  /  调度室站位 Y +18',
              D07='双罐围堰  /  独立装车位',D08='高架水塔  /  双沉淀池',D09='接收平台站位 Y +11')
@lru_cache(None)
def font(f,s):
    return ImageFont.truetype(str(Path('C:/Windows/Fonts')/f),s)
def txt(x,y,text,s,col=INK,f=CN,anchor='lm'):
    dr.text((round(x),round(y)),str(text),fill=col,font=font(f,s),anchor=anchor)
def line(x,y,u,v,c=BORDER,w=2):
    dr.line((round(x),round(y),round(u),round(v)),fill=c,width=w)
def rect(x,y,u,v,c=None,stroke=None,w=2):
    dr.rectangle((round(x),round(y),round(u),round(v)),fill=c,outline=stroke,width=w)
def hline(x,u,y,col=FADE):
    for i in range(int(x),int(u),22): line(i,y,min(u,i+12),y,col,2)
def cross(x,y,r=11,c=DIM):
    line(x-r,y,x+r,y,c)
    line(x,y-r,x,y+r,c)
def page():
    global im,dr
    im=Image.new('RGB',(BW,BH),BG)
    dr=ImageDraw.Draw(im)
    for i in range(48,BW-47,32): line(i,48,i,BH-48,MAJOR if (i-48)%160==0 else GRID,1)
    for j in range(48,BH-47,32): line(48,j,BW-48,j,MAJOR if (j-48)%160==0 else GRID,1)
    rect(48,48,BW-48,BH-48,None,DIM,3)
    for i in (48,BW-48):
        for j in (48,BH-48): cross(i,j,27,INK)
    for i in range(208,BW-48,160):
        for y,d in [(48,1),(BH-48,-1)]: line(i,y,i,y+d*13,DIM)
    for j in range(208,BH-48,160):
        for x,d in [(48,1),(BW-48,-1)]: line(x,j,x+d*13,j,DIM)

def insignia(x,y):
    for k in range(3):
        u=x+32*k
        dr.polygon([(u,y+33),(u+28,y-33),(u+50,y-33),(u+22,y+33)],fill=GOLD if k<2 else INK)

def panel(x,y,tag,label,extra=''):
    txt(x,y,tag,32,GOLD,BOLD)
    line(x+59,y-16,x+59,y+16,FADE,3)
    txt(x+80,y-2,label,36,INK,BD)
    if extra: txt(x+375,y,extra,25,DIM,MONO)

def paste(a,x,y,w,h):
    img=Image.open(TEMP/(a.num+'.png'))
    img.thumbnail((w,h),Image.Resampling.LANCZOS)
    xx,yy=x+(w-img.width)//2,y+(h-img.height)//2
    alpha=img.getchannel('A')
    mask=Image.new('L',(img.width+90,img.height+90))
    mask.paste(alpha,(45,45))
    mask=mask.filter(ImageFilter.GaussianBlur(13)).point(lambda v:int(v*.48))
    im.paste('#020f19',(xx-38,yy-29,xx-38+mask.width,yy-29+mask.height),mask)
    im.paste(img,(xx,yy),alpha)

def chips(a,x,y):
    for i,(s,v) in enumerate([('占地',f'{a.w} × {a.d}'),('高度',str(a.h)),('非空气方块',f'{len(a.b):,}')]):
        u=x+[0,510,917][i]
        if i: line(u-58,y-23,u-58,y+23,FADE)
        txt(u,y,s,30,DIM,BD)
        off=111 if i<2 else 202
        txt(u+off,y+3,v,45,INK,BOLD)
        if i!=2: txt(u+off+[211,78][i],y+1,'格',28,DIM)
    txt(1795,y+2,'X / Z / Y',26,FADE,MONO,'rm')

def dim(x,y,x2,y2,n):
    line(x,y,x2,y2,DIM)
    for i,j in [(x,y),(x2,y2)]: line(i-8,j+9,i+8,j-9,INK,3)
    xx,yy=(x+x2)/2,(y+y2)/2
    rect(xx-38,yy-20,xx+38,yy+20,BG)
    txt(xx,yy+1,str(n),32,INK,BOLD,'mm')

def plan(a):
    step=min(1128/a.w,1094/a.d)
    x0=2580-step*a.w/2
    y0=958-step*a.d/2
    x1=x0+step*a.w
    y1=y0+step*a.d
    cols={}
    for (x,y,z),v in a.b.items():
        if y<=a.cut and y>cols.get((x,z),(-1,None))[0]:
            cols[x,z]=(y,key(v)[0])
    def cell(x,z): return x0+step*x,y0+step*z
    for (x,z),(j,m) in cols.items():
        u,v=cell(x,z)
        c='#204154'
        if j>=2:
            if m in ['stone','dirt','coarse_dirt',GR,'moss_block']: c='#345361'
            elif m in ['barrel','spruce_planks','stripped_spruce_wood','spruce_slab','cut_copper','spruce_log','stripped_spruce_log']: c='#827664'
            elif m in [BAR,F,'chain','grass','fern','spruce_leaves']: c='#4c7380'
            elif m in [GL,'light_gray_stained_glass','water']: c='#5cabb9'
            elif m in ['sand','sandstone','sandstone_slab','dead_bush']: c='#625f55'
            elif m==Y: c='#c59750'
            elif m in [K,G,D,'dark_oak_log','black_concrete']: c='#526d7d'
            elif m in [O,M,'green_carpet']: c='#6b938c'
            elif m.endswith('_stairs'): c='#6995a6'
            else: c='#98b7be'
        elif m in ['sand','sandstone']: c='#434844'
        elif m in (GR,'dirt','dirt_path','coarse_dirt','gravel'): c='#24495a'
        elif m in (Y,W): c='#907950' if m==Y else '#648899'
        elif m==P: c='#26495f'
        rect(u,v,u+step,v+step,c)
    for i in range(a.w+1):
        u,v=cell(i,0)
        line(u,y0,u,y1,'#426579' if i%5==0 else '#315368',1)
    for i in range(a.d+1):
        u,v=cell(0,i)
        line(x0,v,x1,v,'#426579' if i%5==0 else '#315368',1)
    for (x,z),(j,m) in cols.items():
        u,v=cell(x,z)
        if j>1 and m not in ['grass','fern','chain','stone','dirt','coarse_dirt',GR,'sand','sandstone','sandstone_slab','dead_bush']:
            for dx,dz in DIR.values():
                if cols.get((x+dx,z+dz),(0,''))[0]<2:
                    ex,ez=u+max(dx,0)*step,v+max(dz,0)*step
                    line(ex,ez,ex+abs(dz)*step,ez+abs(dx)*step,INK,3)
        if m.endswith('_stairs'):
            line(u+3,v+step/2,u+step-3,v+step/2,INK,2)
        if m=='barrel':
            line(u+3,v+3,u+step-3,v+step-3,'#d7bd95',2)
            line(u+3,v+step-3,u+step-3,v+3,'#d7bd95',2)
        if m in ['stone','dirt'] and j>=2:
            line(u,v+step,u+step,v,'#436474',1)
    rect(x0,y0,x1,y1,None,DIM,3)
    dim(x0,y0-39,x1,y0-39,a.w)
    dim(x1+40,y0,x1+40,y1,a.d)
    zz=cell(0,cuts.get(a.num,a.section)+.5)[1]
    hline(x0-40,x1+40,zz,MINT)
    for xx in [x0-34,x1+34]:
        dr.ellipse((xx-20,zz-20,xx+20,zz+20),fill=BG,outline=MINT,width=2)
        txt(xx,zz+1,'A',26,MINT,BOLD,'mm')
    for i,(label,x,y,z) in enumerate(a.points):
        u,v=cell(x+.5,z+.5)
        r=27
        dr.ellipse((u-r,v-r,u+r,v+r),fill=GOLD,outline=BG,width=4)
        txt(u,v+2,str(i+1),31,BG,BOLD,'mm')
    xx,yy=x0+step*(a.anchor[0][0]+.5),y1
    dr.polygon([(xx,yy+3),(xx-16,yy+30),(xx+16,yy+30)],fill=GOLD)
    for i in range(10):
        rect(x0+i*step,1559,x0+(i+1)*step,1572,INK if i%2==0 else BG,INK,1)
    for i in (0,5,10): txt(x0+i*step,1594,i,22,INK,MONO,'mm')
    txt(x0+10*step+31,1568,'格',24,DIM)
    txt(3215,1575,'北向上   /   金色三角为主入口',27,DIM,CN,'rm')
    xx,yy=3213,341
    dr.polygon([(xx,yy-32),(xx-16,yy+17),(xx,yy+9),(xx+16,yy+17)],fill=INK)
    dr.polygon([(xx,yy-27),(xx,yy+8),(xx+13,yy+14)],fill=FADE)
    txt(xx,yy-54,'N',27,INK,BOLD,'mm')

def section(a):
    z=cuts.get(a.num,a.section)
    sec={(x,y):key(m)[0] for (x,y,k),m in a.b.items() if k==z}
    h=max(y for x,y in sec)+1
    scale=min(1220/a.w,358/h)
    xx=787-a.w*scale/2
    base=2122
    for y in range(0,h+1,5):
        v=base-y*scale
        hline(xx-35,xx+a.w*scale+34,v,BORDER)
        txt(xx-45,v+2,'+'+str(y),23,DIM,MONO,'rm')
    for (x,y),m in sec.items():
        l,t=xx+x*scale,base-(y+1)*scale
        r,b=l+scale,t+scale
        c='#8db6c5'
        if m in ('dirt','stone','grass_block','gravel','coarse_dirt'): c='#496c7d'
        if m in ('spruce_planks','spruce_log','barrel','cut_copper','stripped_spruce_wood'): c='#a48960'
        if m in (T,G,O,M,K,D): c='#557785'
        if m in (GL,'light_gray_stained_glass','water'): c='#62abb9'
        if m in ('sand','sandstone','sandstone_slab'): c='#b09a71'
        if m==Y or m==L: c=GOLD
        if m in [BAR,'chain',F,'grass','fern']: l+=scale*.36; r-=scale*.36
        if m.endswith('_slab'): t+=scale*.5
        if m.endswith('_carpet'): t+=scale*.84
        rect(l,t,r,b,c,BG,1)
        if m in ['stone','dirt']: line(l,b,r,t,'#7a99a8',1)
        for dx,dy in DIR.values():
            if (x+dx,y-dy) not in sec:
                ex,ey=(r if dx==1 else l),(b if dy==1 else t)
                line(ex,ey,ex+abs(dy)*(r-l),ey+abs(dx)*(b-t),INK,2)
    line(xx-23,base,xx+a.w*scale+23,base,INK,3)
    dim(xx,base+40,xx+a.w*scale,base+40,a.w)

def wrap(x,y,s,limit,sz=32,lead=56):
    row=''
    for ch in s:
        if dr.textlength(row+ch,font=font(CN,sz))>limit and ch not in '。，、':
            txt(x,y,row,sz)
            y+=lead
            row=''
        row+=ch
    txt(x,y,row,sz)

def save(name):
    path=OUT/name
    im.save(path,dpi=(203,203))
    im.resize((1440,1018),Image.Resampling.LANCZOS).save(TEMP/(path.stem+'_proof.png'))

def sheet(a,index):
    page()
    line(48,228,3312,228,DIM,3)
    rect(91,85,289,192,GOLD)
    txt(190,144,a.num,75,BG,BOLD,'mm')
    txt(337,118,a.cn,73,INK,BD)
    txt(340,186,a.en+'   /   SITE 07',29,DIM,MONO)
    insignia(2604,139)
    txt(2762,115,'DRAGON RISE',53,INK,HEAD)
    faction={'S':'苏联','D':'沙漠','X':'特辑'}.get(a.num[0],'北约')
    txt(2764,176,'07 号基地   /   '+faction+'设施蓝图',30,DIM,BD)
    line(1880,228,1880,1630,BORDER,3)
    panel(103,300,'01','外观轴测','AXONOMETRIC')
    txt(1800,301,'SW' if a.num in ('R03','W04','S02','N06','N07','N09','S09','D02','D04','D07') else 'SE',30,DIM,BOLD,'rm')
    for u in (130,1785):
        for v in (390,1462): cross(u,v,13,FADE)
    paste(a,117,352,1690,1146)
    chips(a,123,1553)
    panel(1943,300,'02','首层平面',f'PLAN   /   Y +{a.cut:02d}')
    plan(a)
    line(48,1630,3312,1630,DIM,3)
    line(1540,1630,1540,2220,BORDER)
    line(2350,1630,2350,2220,BORDER)
    panel(103,1691,'03','横剖面 A–A',f'SECTION   /   Z {cuts.get(a.num,a.section):02d}')
    section(a)
    panel(1599,1691,'04','定位索引')
    txt(2291,1692,'X    Y    Z',27,DIM,BOLD,'rm')
    for i,(label,x,y,z) in enumerate(a.points):
        yy=1784+i*85
        line(1605,yy-40,2290,yy-40,'#34576a')
        txt(1605,yy+1,f'0{i+1}',32,GOLD,BOLD)
        txt(1680,yy-1,label,32,INK,BD)
        txt(2290,yy+1,f'{x:02}   {y:02}   {z:02}',32,DIM,MONO,'rm')
    txt(1603,2178,'坐标从西北底角起算，Y 为脚下站位高度。',26,DIM)
    panel(2404,1691,'05','副本构想')
    txt(2410,1795,a.tag,45,GOLD,BD)
    wrap(2412,1881,a.brief,805,34,59)
    line(2410,2070,3245,2070,BORDER)
    txt(2410,2130,extras[a.num],33,MINT,BD)
    line(48,2220,3312,2220,DIM,3)
    txt(105,2274,'DR07  /  '+a.id.upper(),33,INK,BOLD)
    txt(1430,2273,'原版方块     /     结构模板  NBT     +     投影蓝图  LITEMATIC',28,DIM,BD,'mm')
    txt(2634,2273,'JAVA  1.20.1',30,DIM,MONO,'rm')
    txt(3240,2274,f'DR–07     {index:02}   /   28',34,GOLD,BOLD,'rm')
    save('plates/'+a.id+'.png')


def titlebar(title,en,caption):
    page()
    insignia(106,146)
    txt(264,140,'07 号基地',78,INK,BD)
    line(675,94,675,191,BORDER,3)
    txt(743,138,title,64,INK,BD)
    txt(3240,119,'DRAGON RISE    /    '+en,35,GOLD,BOLD,'rm')
    txt(3240,179,'JAVA 1.20.1    /    NBT    +    LITEMATIC',28,DIM,MONO,'rm')
    line(48,234,3312,234,DIM,3)
    line(48,2252,3312,2252,DIM,3)
    txt(105,2290,'DR–07   /   COLD WAR COLLECTION',25,INK,BOLD)
    txt(3247,2290,caption,26,DIM,CN,'rm')

def badge(a,x,y,r,small=False):
    color='#ff9579' if a.num.startswith('S') else MINT if a.num=='X01' else GOLD
    rect(x,y,x+127,y+66,color)
    txt(x+64,y+36,a.num,45,BG,BOLD,'mm')
    txt(x+155,y+31,a.cn,40 if small else 48,INK,BD)
    txt(r,y+34,f'{a.w} × {a.d} × {a.h}',30 if small else 35,DIM,MONO,'rm')

def overview(group,name):
    label={'USSR':'苏联','NATO':'北约','DESERT':'沙漠'}[name]
    titlebar(label+'设施蓝图',name+'   /   09 SITES','宽 × 深 × 高，单位为方块。各建筑均可独立放置。')
    for x in [1136,2224]:line(x,234,x,2252,BORDER,3)
    for y in [907,1580]:line(48,y,3312,y,BORDER,3)
    for i,a in enumerate(group):
        left=48+i%3*1088
        top=234+i//3*673
        badge(a,left+38,top+29,left+1042,True)
        paste(a,left+37,top+114,1014,523)
        cross(left+1047,top+626,11,FADE)
    save(name+'.png')

def front(all_sites,airfield=False):
    if airfield:
        titlebar('航站楼与油库','AIRFIELD   /   04 SITES','左列为苏联，右列为北约。各建筑均可独立放置。')
    else:
        titlebar('冷战设施蓝图','COLD WAR   /   28 SITES','苏联、北约和沙漠系列各有九座独立建筑，另附草坡伪装机库。')
    line(1680,234,1680,2252,BORDER,3)
    line(48,1243,3312,1243,BORDER,3)
    for i,idx in enumerate((14,5,15,6) if airfield else (14,4,27,18)):
        a=all_sites[idx]
        left=48+(i%2)*1632
        top=234+(i//2)*1009
        badge(a,left+57,top+47,left+1576)
        paste(a,left+67,top+138,1498,811)
        txt(left+55,top+962,a.en,24,DIM,MONO)
        cross(left+1576,top+959,14,FADE)
    save('Airfield.png' if airfield else 'DR07.png')

def turf(a):
    titlebar('伪装机库 · 覆土详图','X01   /   GRASS COVER','正俯视图按最高方块绘制。A–A 横剖面切过机库中部，Z = 23。')
    line(1860,234,1860,2252,BORDER,3)
    panel(112,327,'01','正俯视图','ROOF PLAN   /   NORTH UP')
    top={}
    tufts=set()
    for (x,y,z),m in a.b.items():
        if m in ('grass','fern'): tufts.add((x,z))
        elif y>top.get((x,z),(-1,None))[0]: top[x,z]=y,key(m)[0]
    assert all(m in (GR,'moss_block') for (x,z),(y,m) in top.items() if z<=39 and not (x>=46 and 20<=z<=22))
    step=32
    x0,y0=160,495
    rng=Random(221)
    for (x,z),(y,m) in top.items():
        u=x0+x*step
        v=y0+z*step
        shade=(.91+y*.015+.045*(y-top.get((x-1,z),(y,None))[0])+.048*(y-top.get((x,z-1),(y,None))[0]))
        col=tint(RGB[m],shade*rng.uniform(.96,1.04))
        rect(u,v,u+step,v+step,col)
        for _ in range(8):
            i=u+rng.randint(1,26)
            j=v+rng.randint(1,26)
            rect(i,j,i+4,j+3,tint(col,rng.uniform(.84,1.13)))
        if (x,z) in tufts:
            for i in [5,13,21]:rect(u+i,v+13,u+i+4,v+21,tint(col,.77))
    rect(x0,y0,x0+1536,y0+1536,None,INK,3)
    dim(x0,y0-40,x0+1536,y0-40,48)
    dim(x0+1576,y0,x0+1576,y0+1536,48)
    txt(925,2095,'南侧前坪   /   主入口',32,GOLD,BD,'mm')
    txt(925,2165,'正北朝上     ·     顶面与侧坡由草方块、苔藓块和草丛覆盖',28,DIM,CN,'mm')
    panel(1920,327,'02','东南视角','SOUTH-EAST')
    paste(a,1920,406,1320,890)
    line(1860,1352,3312,1352,BORDER)
    panel(1920,1430,'03','横剖面 A–A','SECTION   /   Z 23')
    for (x,y,z),m in a.b.items():
        if z!=23: continue
        x1,y1=1940+x*27,2010-(y+1)*27
        c=RGB[key(m)[0]]
        if m=='stone': c=(83,98,104)
        rect(x1,y1,x1+27,y1+27,c,BG,1)
    dim(1940,2053,1940+48*27,2053,48)
    txt(2588,2157,'中部保留连续净空，照明嵌在拱顶内侧。',31,INK,BD,'mm')
    save('X01_roof.png')

def pdf(all_sites,desert=False):
    from reportlab.pdfgen import canvas
    from reportlab.lib.pagesizes import A3,landscape
    size=landscape(A3)
    c=canvas.Canvas(str(OUT/('DR07_Desert.pdf' if desert else 'DR07.pdf')),pagesize=size)
    c.setTitle('07 号基地 · 沙漠设施蓝图' if desert else '07 号基地 · 冷战设施蓝图')
    c.setAuthor('Dragon Rise')
    pages=[] if desert else [('07 号基地','DR07')]
    for i,a in enumerate(all_sites):
        if desert and not a.num.startswith('D'):continue
        if i==0: pages.append(('北约设施总览','NATO'))
        if i==9: pages.append(('苏联设施总览','USSR'))
        if i==18: pages.append(('草坡机库覆土详图','X01_roof'))
        if a.num=='D01': pages.append(('沙漠设施总览','DESERT'))
        pages.append((a.num+'  '+a.cn,'plates/'+a.id))
    for i,(name,path) in enumerate(pages):
        c.bookmarkPage(str(i))
        c.addOutlineEntry(name,str(i))
        c.drawImage(str(OUT/(path+'.png')),0,0,*size)
        c.showPage()
    c.save()

if __name__=='__main__':
    all_sites=sites()
    overview(all_sites[19:],'DESERT')
    for i,a in enumerate(all_sites[19:],20):
        sheet(a,i)
        print(a.id)
    pdf(all_sites,desert=True)
    front(all_sites)
    front(all_sites,airfield=True)
    overview(all_sites[:9],'NATO')
    overview(all_sites[9:18],'USSR')
    turf(all_sites[18])
    for i,a in enumerate(all_sites[:19]):
        sheet(a,i+1)
        print(a.id)
    pdf(all_sites)
