"""Clickable review folio. Geometry, dimensions and plans share the same block data."""
from camps import *
import json,sys,io,zipfile
from reportlab.pdfgen import canvas
from reportlab.lib.colors import HexColor
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.lib.utils import ImageReader
from PIL import Image,ImageDraw,ImageFont
from functools import lru_cache
import pypdfium2 as pdfium
from pypdf import PdfReader
from collections import Counter
PW,PH=1600,1100
FOLIO=OUT/'Peacekeeping_Review.pdf'
NAVY='#102c40';DEEP='#0d273a';INK='#132f40';IVORY='#f5f4ee';WHITE='#fffefa';ICE='#dcedf2';SLATE='#55707f'
FAINT='#c6d4d4';MIST='#96b9c7';CYAN='#79d8f5';GOLD='#ffca72';BLUE='#026da8'
ACC={'A':'#a9562c','M':'#997028','E':'#286961'}
LIGHT={'A':'#ffb384','M':'#f2d478','E':'#83d9be'}
FONTS={'R':'msyh.ttc','B':'msyhbd.ttc','T':'consola.ttf','X':'consolab.ttf'}
for name,file in FONTS.items():pdfmetrics.registerFont(TTFont(name,'C:/Windows/Fonts/'+file))
N=23
doc=None
@lru_cache(None)
def color(c):return HexColor(c)
def box(x,y,w,h,c):
    doc.setFillColor(color(c));doc.rect(x,PH-y-h,w,h,stroke=0,fill=1)
def ln(x,y,x2,y2,c=FAINT,w=1,dot=None):
    doc.setStrokeColor(color(c));doc.setLineWidth(w)
    if dot:doc.setDash(dot)
    doc.line(x,PH-y,x2,PH-y2)
    if dot:doc.setDash([])
def label(x,y,s,size=18,ink=INK,font='R',align='l',cap=None):
    s=str(s);width=pdfmetrics.stringWidth(s,font,size)
    if cap and width>cap:
        size=size*cap/width;width=cap
    xx=x-width*dict(l=0,c=.5,r=1)[align]
    assert xx>-1 and xx+width<PW+1,(s,xx,width)
    doc.setFillColor(color(ink));doc.setFont(font,size)
    doc.drawString(xx,PH-y-size*(.315 if font in ('T','X') else .36),s)
    return width
def pin(x,y,legend,bg=BLUE,fg=WHITE,r=12,stroke=None):
    doc.setLineWidth(1.4);doc.setFillColor(color(bg));doc.setStrokeColor(color(stroke or bg))
    doc.circle(x,PH-y,r,stroke=bool(stroke),fill=1)
    label(x,y-.5,legend,r*1.17,fg,'X','c')
def backdrop(x,y,w,h,s=23,dark=False):
    for i in range(1,int(w/s)+1):
        ln(x+s*i,y,x+s*i,y+h,('#214055' if i%5 else '#2b4d60') if dark else ('#e4e8e1' if i%5 else '#d8ded8'),.48)
    for i in range(1,int(h/s)+1):
        ln(x,y+i*s,x+w,y+i*s,('#214055' if i%5 else '#2b4d60') if dark else ('#e4e8e1' if i%5 else '#d8ded8'),.48)
def photo(id,x,y,w,h):
    path=TEMP/(id+'.png')
    with Image.open(path) as im:iw,ih=im.size
    scale=min(w/iw,h/ih)
    vw,vh=iw*scale,ih*scale
    doc.drawImage(str(path),x+(w-vw)*.5,PH-y-(h+vh)*.5,vw,vh,mask='auto')
def link(x,y,w,h,dest):
    doc.linkRect('',dest,(x,PH-y-h,x+w,PH-y),relative=0,thickness=0)
def begin(k,title,dest,hero=False):
    doc.bookmarkPage(dest)
    doc.addOutlineEntry(title,dest,0)
    box(0,0,PW,PH,DEEP if hero else IVORY)
    c=WHITE if hero else INK
    shade=MIST if hero else SLATE
    rule='#456073' if hero else '#9eb3b8'
    for i in range(3):box(52+8*i,45-i*5,5,9+i*5,CYAN if hero else BLUE)
    label(92,43,'DRAGON RISE    /    PEACEKEEPING FACILITIES',19,c,'X')
    label(1548,43,'DESIGN REVIEW    /    REV 02       '+f'{k:02}  —  {N:02}',17,shade,'X','r')
    ln(52,75,1548,75,rule,1.4)
    ln(52,1035,1548,1035,rule,1.25)
    label(52,1065,'建筑审阅稿    /    维和任务区',16,shade,'B')
    label(1548,1065,'MINECRAFT JAVA   1.20.1     •     1 GRID = 1 BLOCK',16,shade,'T','r')
    for i,(s,d) in enumerate([('总览','front'),('非洲','A'),('中东','M'),('欧洲','E'),('楼层','upper'),('剖面','cut'),('拆顶','inA'),('围墙','wall')]):
        xx=456+i*81
        label(xx,1065,s,16,(GOLD if hero else BLUE) if dest==d else shade,'B','c')
        link(xx-37,1047,74,36,d)
    if not hero:link(48,20,436,47,'front')
def banner(x,y,s,col):
    box(x,y-10,6,23,col);label(x+16,y,s,19,col,'B')
def title(s,eng,sub):
    label(52,139,s,49,INK,'B',cap=875)
    label(1548,142,eng,27,BLUE,'X','r')
    label(54,203,sub,21,SLATE,'R',cap=1480)
def cover():
    begin(1,'维和营地建筑蓝图','front',True)
    label(50,164,'维和营地建筑蓝图',70,WHITE,'B')
    label(1546,150,'03    /    13    /    39',44,CYAN,'X','r')
    label(1546,208,'三种地形     ·     每地十三类设施     ·     三十九份单体图',20,ICE,'R','r')
    label(55,246,'每营两座大门、六座哨塔，围墙沿地形闭合',26,ICE,'R')
    label(1547,254,'23    /    查看围墙与出入口  →',20,GOLD,'B','r')
    link(1210,227,338,55,'wall')
    for j,r in enumerate(REGIONS):
        x=52+504*j;c=LIGHT[r]
        region,cn,en,summary,*_=THEME[r]
        box(x,305,485,5,c)
        label(x,352,cn,33,WHITE,'B');label(x+484,356,r+'   /   '+en,20,c,'X','r')
        backdrop(x,401,484,313,22,True)
        photo(r+'00',x-1,405,486,300)
        label(x,758,region,23,c,'B')
        label(x+484,759,SPECIAL[r]+'  /  '+f'{j+2:02}',19,ICE,'B','r')
        link(x,298,485,493,r)
    ln(52,812,1548,812,'#446178')
    label(53,856,'建筑索引',24,WHITE,'B')
    label(1548,856,'点击营地或编号跳转，页脚可返回总览',18,MIST,'R','r')
    for i,name in enumerate(NAMES):
        x=53+i%7*215;y=916+60*(i//7)
        label(x,y,f'{i+1:02}',20,CYAN,'X')
        label(x+36,y,name,19,WHITE,'B')
        link(x-2,y-21,203,45,'F'+str(i+1))
    label(1343,976,'20',20,GOLD,'X')
    label(1379,976,'室内拆顶图',19,WHITE,'B')
    link(1337,953,201,43,'inA')
    doc.showPage()
def overhead(a):
    # Orthographic roof plan with a short cast shadow. North is up.
    hmap={};tops={}
    for (i,j,k),m in a.b.items():
        if j>hmap.get((i,k),-1):
            hmap[i,k]=j;tops[i,k]=state(m)[0]
    scale=6
    im=Image.new('RGB',(a.w*scale,a.d*scale),'#e8ebe3');dr=ImageDraw.Draw(im)
    for (i,k),h in hmap.items():
        name=tops[i,k];sha=1.0
        if hmap.get((i,k-1),h-2)<h:sha+=.10
        if hmap.get((i+1,k),h-1)<h:sha-=.05
        if any(hmap.get((i-ii,k-ii),-50)>h+ii*1.4 for ii in range(1,8)):sha*=.75
        v=axon.tint(axon.RGB[name],sha)
        dr.rectangle((i*scale,k*scale,i*scale+scale-1,k*scale+scale-1),v)
    path=TEMP/(a.r+'-roof.png')
    im.save(path)
def site(r):
    j=REGIONS.index(r)
    region,cn,en,summary,*_=THEME[r]
    a=base(r);overhead(a)
    begin(j+2,region+' · '+cn,r)
    title(cn+'  /  '+region,r+'   /   '+en+'     +     SITE PLAN',summary)
    box(52,250,892,5,ACC[r]);box(977,250,571,5,BLUE)
    label(52,289,'营地轴测图',22,INK,'B')
    label(944,289,'168 × 136  格   /   含外围地形',17,SLATE,'B','r')
    label(977,289,'总平面索引',22,INK,'B')
    label(1545,289,'N ↑',21,BLUE,'X','r')
    backdrop(52,329,892,548,25)
    photo(r+'00',47,314,902,582)
    x,y=977,319
    s=571/a.w
    photo(r+'-roof',x,y,s*a.w,s*a.d)
    for n,i,k,turn,tag in instances(r):
        w,d=SIZES[n-1]
        u=x+(i+w*.5)*s;v=y+(k+d*.5)*s
        symbol={'F':'G1','R':'G2'}.get(tag,tag if n==12 else f'{n:02}')
        pin(u,v,symbol,'#ab4c1d' if n==1 else BLUE if n==12 else NAVY if n!=13 else ACC[r],WHITE,12.3,WHITE)
        link(u-19,v-19,38,38,'F'+str(n))
    for n,name in enumerate(NAMES,1):
        xx=x+((n-1)//7)*289;yy=807+((n-1)%7)*32
        label(xx,yy,r+f'{n:02}',17,BLUE,'X')
        label(xx+54,yy,('大门与值班室 × 2' if n==1 else '外围哨塔 × 6' if n==12 else name if n!=13 else SPECIAL[r]),17,INK,'B')
        link(xx,yy-14,270,28,'F'+str(n))
    label(x+289,999,'室内拆顶图     /     '+str(20+j)+'  →',17,ACC[r],'B')
    link(x+288,982,250,33,'in'+r)
    notes={
     'A':['双顶棚下的宿舍与食堂沿土路展开，水塔和宽冠树标出生活区。','东南侧以双帐篷和长等候廊组成巡诊院，邻近野战医疗站。'],
     'M':['入口大道在会谈院前转入横街。东侧棕榈树遮住步道，车辆沿院墙绕行。','砂岩色墙脚配浅色平屋顶，风塔、廊柱和小水池围出会谈空间。'],
     'E':['北门内侧设公路货场，两处货车泊位与装卸厅共用一条支路。','南面留出医疗转运坪，砖墙和深灰坡顶统一宿舍、食堂与车棚的外观。']}[r]
    ln(52,909,944,909)
    label(53,943,notes[0],19,INK,'B',cap=880)
    label(53,985,'G1 南侧前门     /     G2 北侧后门     /     T1–T6 四角和两侧哨塔     →     第 23 页',18,BLUE,'B',cap=885)
    link(52,962,886,48,'wall')
    doc.showPage()

SUMMARY=[
'各营南北各一座大门，共用本页门楼设计。两侧各设一间值班室，中间车道净宽 9 格、净高 5 格。',
'一层设置联络室和简报桌，东侧楼梯通往二层的通信席、会谈室与外廊。上层平面见第 18 页。',
'接诊区和四床病房隔墙分开，东侧停放救护车。蓝色十字同时出现在屋顶、门楣和车顶。',
'两排宿舍共八张床，每排北端有洗浴间。入口设置雨棚和长凳，床位之间保留贯通走道。',
'后厨沿北墙布置，中央通道将室内用餐区分成两列，南侧另设遮棚餐桌。',
'登记和领取物资各有独立窗口。等候区设置两排长凳，中央留出工作人员的出入口。',
'货架分设在装卸通道两侧，库外并排放置三组集装箱。高门楣和短雨棚标出卸货位置。',
'双车位共用顶棚。左侧停放白色补给车，右侧预留检修工位，工具台和零件柜沿后墙排列。',
'西侧储罐由管线连接取水台，东侧为净水操作间。三套方案分别采用高架、中架和低架水罐。',
'封闭机房内有两组发电机，旁边布置两排倾斜光伏板。室外用不同铺地划分维护通道。',
'白色 H 与黄色环线标出医疗转运坪。风向袋在西北角，四周有嵌地灯和低位灯柱。',
'各营四角及东西两侧共设六座哨塔。折返楼梯通往顶层观察室，楼层平面见第 18 页，分布见第 23 页。',
'三地分别预留巡诊、社区会谈和公路转运空间。欧洲转运厅从货车泊位一侧展示，三张平面图均为上北下南。']
NOTES=[
['通风金属顶与红土墙脚','砂岩挑檐与遮阳岗亭','砖墙值班室与深灰檐板'],
['外廊面向营内主路','浅色围护墙与平屋面','坡顶下的砖砌底层'],
['救护车位旁增设候诊棚','浅色墙脚延续入口铺地','砖砌基座与独立救护车位'],
['架空金属顶遮住房间','平屋顶与浅色女儿墙','双坡顶与砖砌烟囱'],
['条纹遮棚下的室外餐桌','深挑檐下的就餐区','山墙食堂与有顶外廊'],
['蓝白分段的轻型棚顶','通长砂岩色遮阳廊','深色连檐与砖砌库间'],
['蓝白与赭色集装箱','土红箱体与浅色屋面','蓝灰箱体与深色坡顶'],
['双层金属棚顶与敞开侧面','平顶车棚与砂岩色背墙','两侧增设带窗砖墙'],
['高架水塔与露天取水台','带遮阳棚的取水台','低位水罐与砖墙机房'],
['红土墙基与光伏场','浅砂色机房与双排光伏板','砖砌围护墙与平屋顶'],
['夯土肩带与四角铺板','砂岩铺设的八角外缘','方形硬地与间隔白线'],
['青绿色金属顶与灰柱','砂色立柱与浅色顶板','砖砌立柱与深灰顶板'],
['两间巡诊帐篷与共用长廊','双风塔、两侧廊道与水庭','货车泊位、带棚货厅与吊架']]
PLAN_BG='#112f45'
PLAN_LINE='#315064'
CUT='#d5ebf1'
FURN='#5f9fb8'
WINDOW='#61d4ed'
def dim(x,y,u,v,caption):
    ln(x,y,u,v,MIST,.76)
    for i,j in ((x,y),(u,v)):ln(i-3,j+3,i+3,j-3,MIST,1)
    if x==u:
        box(x-15,(y+v)*.5-10,30,20,PLAN_BG);label(x,(y+v)*.5,caption,14,ICE,'X','c')
    else:
        box((x+u)*.5-20,y-9,40,18,PLAN_BG);label((x+u)*.5,y,caption,14,ICE,'X','c')
def plotplan(a,x,y,w,h,level=2,labels=True):
    # Horizontal cut at eye height. Only the retained storey is projected.
    s=min((w-67)/a.w,(h-45)/a.d)
    x0=x+(w-a.w*s)/2+8;y0=y+(h-a.d*s)/2+6
    u0=x0+a.w*s;v0=y0+a.d*s
    dim(x0,y0-15,u0,y0-15,a.w);dim(x0-21,y0,x0-21,v0,a.d)
    def block(i,j,k):return state(a.b.get((i,j,k),AIR))[0]
    blocks=[]
    for i in range(a.w):
        for k in range(a.d):
            f=block(i,level-1,k);b=block(i,level,k);v=block(i,level+1,k)
            xx=x0+i*s;yy=y0+k*s
            fl=('#24465b' if f in (S,P,PL,STL,W,WT,C) else '#19394e')
            if f==AIR:fl='#0f2537'
            if f==G:fl='#36576b'
            if f in (Y,L):fl=GOLD
            if f=='water':fl='#48aacc'
            if f==W and a.n==11:fl=WHITE
            if f==I:fl='#739aac'
            if f.endswith('_stairs'):fl=GOLD
            if f in (SS,'sandstone','stone_bricks','packed_mud'):fl='#274b5f'
            box(xx,yy,s+.07,s+.07,fl)
            if b==AIR and v==AIR:continue
            m=v if v!=AIR else b
            st=b.endswith('_stairs') and 'andesite' in b
            if 'glass' in m:col=WINDOW
            elif m in ('barrel','spruce_planks','bookshelf','blast_furnace','dark_oak_planks','spruce_stairs','stripped_spruce_wood') or m.endswith('_carpet'):col=FURN
            elif m in (BAR,F,'chain','lightning_rod'):col='#7eabbc'
            elif v==AIR:col=FURN
            elif m.endswith('_log'):col='#8dbba5'
            else:col=CUT
            if st:col=GOLD
            if m in (BAR,F):box(xx+s*.28,yy+s*.28,s*.44,s*.44,col)
            else:box(xx+.17,yy+.17,s-.34,s-.34,col)
            if m=='barrel':
                ln(xx+s*.16,yy+s*.16,xx+s*.84,yy+s*.84,PLAN_BG,.66)
                ln(xx+s*.16,yy+s*.84,xx+s*.84,yy+s*.16,PLAN_BG,.66)
            if 'glass' in m:
                ln(xx+.5,yy+s*.5,xx+s-.5,yy+s*.5,PLAN_BG,.74)
    for i in range(a.w+1):
        ln(x0+s*i,y0,x0+s*i,v0,'#476c80' if i%5==0 else PLAN_LINE,.5 if i%5==0 else .24)
    for k in range(a.d+1):
        ln(x0,y0+s*k,u0,y0+s*k,'#476c80' if k%5==0 else PLAN_LINE,.5 if k%5==0 else .24)
    names=[]
    for title,i,j,k in a.points:
        if j!=level:continue
        if title not in names:names.append(title)
        if labels:pin(x0+(i+.5)*s,y0+(k+.5)*s,names.index(title)+1,GOLD,DEEP,9)
    return names
def locs(x,y,w,names):
    lengths=[pdfmetrics.stringWidth(s,'R',16)+34 for s in names]
    dx=x+(w-sum(lengths))/2
    for i,(s,l) in enumerate(zip(names,lengths)):
        pin(dx+9,y,str(i+1),GOLD,NAVY,8.4)
        label(dx+24,y,s,16,ICE)
        dx+=l
def legend(y):
    vals=[('墙体与立柱',CUT),('门窗玻璃',WINDOW),('设备与家具',FURN),('功能点',GOLD)]
    x=51
    for i,(word,c) in enumerate(vals):
        if i==3:pin(x+7,y,1,GOLD,DEEP,8)
        else:box(x,y-7,15,15,c)
        label(x+25,y,word,16,ICE)
        x+=147
    label(1548,y,'N ↑     上北下南    /    宽 × 深含附属场地，H 含设备与树木    /    单位为方块',16,ICE,'R','r')
def facility(n):
    begin(n+4,f'{n:02}   '+NAMES[n-1],'F'+str(n))
    title(f'{n:02}   /   '+NAMES[n-1],EN[n-1],SUMMARY[n-1])
    box(0,611,PW,409,PLAN_BG)
    for j,r in enumerate(REGIONS):
        x=52+j*505;a=finish(ground(make(r,n)))
        box(x,248,484,4,ACC[r])
        label(x,286,a.id+'    '+(a.cn if n==13 else THEME[r][0]),24,ACC[r],'B')
        label(x+484,288,f'{a.w} × {a.d}    /    H {a.h-2}',19,SLATE,'X','r')
        backdrop(x,319,484,237,25)
        photo(a.id,x+3,308,477,252)
        label(x+242,581,NOTES[n-1][j],18,INK,'B','c',cap=465)
        names=plotplan(a,x,630,484,290)
        locs(x,941,484,names)
        link(x,247,484,59,r)
        if j:ln(x-11,633,x-11,958,'#416175',.8)
    ln(52,967,1548,967,'#456477',.8);legend(993)
    if n in (2,12):link(60,177,1450,40,'upper')
    doc.showPage()
def upper():
    begin(18,'上层平面 · 指挥楼与哨塔','upper')
    title('上层平面  /  联络指挥楼与哨塔','02  +  12    /    LEVELS','三地沿用相同的楼梯和分层布置。图中以中东营地为例，标高从室内地面算起，每层相差 5 格。')
    box(0,244,PW,776,PLAN_BG)
    for j,(n,level,word) in enumerate([(2,7,'指挥楼二层'),(12,7,'哨塔中间平台'),(12,12,'哨塔顶层')]):
        a=finish(ground(make('M',n)))
        x=52+j*505;banner(x,294,word,CYAN)
        label(x+475,295,'Y +'+str(level-2).zfill(2),20,MIST,'X','r')
        labels=plotplan(a,x,351,479,415,level)
        locs(x,803,479,labels)
        if j:ln(x-12,278,x-12,936,'#466477',.75)
        comments=[['楼梯靠东墙，抵达二层后向西进入会谈室。','通信席设在西侧，南面连接有顶外廊。'],['从南侧上第一段楼梯，到北端平台转身。','第二段楼梯沿相反方向通往顶层。'],['楼梯在观察室南侧出地面。','四周为连续窗带，北墙靠窗设置值班台。']][j]
        for t,s in enumerate(comments):label(x+8,874+t*37,s,17,ICE,'R',cap=460)
        link(x,276,471,48,'F'+str(n))
    ln(52,963,1548,963,'#436477');legend(991)
    doc.showPage()

def profile(a,x,y,w,h,cut=False):
    d=a.d if cut else a.w
    s=min((w-75)/d,(h-32)/a.h)
    ox=x+(w-d*s)/2+8
    bottom=y+h-13
    axis={2:20,12:7,13:4}[a.n]
    def sample(i,j):
        if cut:return a.b.get((axis,j,i),AIR)
        face=next((a.b[i,j,k] for k in reversed(range(a.d)) if (i,j,k) in a.b),AIR)
        if face==DS and any(a.b.get((i,j,k))==D for k in range(a.d)):return D
        return face
    for j in range(a.h):
        for i in range(d):
            m,p=state(sample(i,j))
            xx=ox+i*s;yy=bottom-(j+1)*s
            if cut:
                behind=next((a.b[ii,j,i] for ii in range(axis-1,max(-1,axis-7),-1) if (ii,j,i) in a.b),AIR)
                if behind!=AIR:
                    bg='#997c4b' if 'andesite_stairs' in behind else '#385d70'
                    box(xx+.1,yy+.1,s-.2,s-.2,bg)
            if m==AIR:continue
            top=m.endswith('_slab') or m.endswith('_carpet') or m==LOU
            col='#%02x%02x%02x'%axon.RGB[m]
            if cut:
                col=CUT if m not in (BAR,F,'chain','water',GL,MG) else WINDOW
                if m in ('polished_andesite_stairs',):col=GOLD
                if m in (PL,CR.split('[')[0],'spruce_planks','spruce_stairs') or m.endswith('_carpet'):col=FURN
            if j<=1 and cut:col='#59788a'
            if m.endswith('_stairs'):
                box(xx+.2,yy+s*.5,s-.4,s*.5-.2,col)
                box(xx+(.2 if p.get('facing')=='north' else s*.5),yy+.15,s*.5-.2,s*.5-.15,col)
            elif m in (BAR,'chain','lightning_rod'):
                box(xx+.34*s,yy,s*.32,s,col)
            else:box(xx+.11,yy+(.5*s if top else 0)+.1,s-.22,s*(.5 if top else 1)-.2,col)
    ln(ox-8,bottom-2*s,ox+d*s+8,bottom-2*s,MIST if cut else SLATE,.9)
    if cut:
        dim(ox-19,bottom-a.h*s,ox-19,bottom-2*s,a.h-2)
        for v in [2,7,12] if a.n!=13 else [2,7]:
            t=bottom-v*s
            ln(ox+d*s+2,t,ox+d*s+17,t,GOLD,1)
            label(ox+d*s+23,t,'+'+str(v-2),13,GOLD,'X')
    else:
        u=ox+(axis+.5)*s
        ln(u,y+8,u,bottom+3,BLUE,1.2,[5,3]);pin(u,y+8,'S',BLUE,WHITE,8)
def sections():
    begin(19,'南立面与纵剖面','cut')
    title('南立面与纵剖面','S   /   SECTIONS','虚线标出剖切位置。纵剖面左北右南，浅色为剖到的构件，深色为后方投影，黄色为楼梯。标高从室内地面算起。')
    box(821,249,779,770,PLAN_BG)
    label(52,282,'南立面',21,INK,'B');label(850,282,'纵剖面  S — S',21,CYAN,'B')
    for j,(r,n) in enumerate([('E',2),('M',12),('A',13)]):
        a=finish(ground(make(r,n)))
        y=310+j*231
        ln(52,y,798,y,FAINT);ln(850,y,1548,y,'#466477')
        label(54,y+60,a.id,24,ACC[r],'X');label(54,y+100,a.cn,21,INK,'B')
        label(54,y+146,'H  '+str(a.h-2),19,SLATE,'X')
        profile(a,210,y+19,570,205);profile(a,847,y+17,619,209,True)
        label(1546,y+44,['东侧直梯','折返梯','帐篷病床'][j],17,ICE,'B','r')
        link(48,y,166,200,'F'+str(n))
    doc.showPage()
INTERIORS={
'A':[('中央分诊通道','四床病房在后侧，救护车停在右侧。'),('两排独立宿舍','每排四床，洗浴间设在北端。'),('供水管线','移除高架罐体，显示支架和三组取水台。'),('两组巡诊床位','每顶帐篷四床，南侧设共用等候区。')],
'M':[('一层简报室','西侧办公，东侧开会，楼梯贴东墙布置。'),('取餐和就座','灶台沿后墙排列，窗口两侧均留有通道。'),('双窗口服务台','物资存放在柜台后方，长凳按窗口分组。'),('会谈桌与水庭','两排桌椅分置主厅两侧，廊柱围合水庭。')],
'E':[('仓储与装卸','两列货垛之间留出通道，箱区沿东侧布置。'),('并列车位','左侧停补给车，右侧为检修架和工具台。'),('发电与光伏','机房内两组设备分置两侧，东面保留板阵。'),('公路装卸场','北侧设货车泊位，货垛分置主通道两旁。')]}
def interiors(r):
    j=REGIONS.index(r)
    begin(20+j,'室内拆顶图 · '+THEME[r][1],'in'+r)
    title(THEME[r][1]+'  /  室内拆顶图',r+'    /    CUTAWAYS','为便于查看房间与通道，图中移除了屋顶、部分近侧墙体和上层构件。点击单体可返回对应的建筑蓝图。')
    for idx,n in enumerate(CUTS[r]):
        x=52+idx%2*759;y=247+idx//2*397
        col=ACC[r];id=r+f'{n:02}'
        name=SPECIAL[r] if n==13 else NAMES[n-1]
        note,detail=INTERIORS[r][idx]
        box(x,y,737,3,col)
        label(x,y+35,id+'   '+name,23,col,'B')
        label(x+733,y+37,note,18,SLATE,'B','r')
        backdrop(x,y+72,735,262,26)
        photo(id+'-open',x+5,y+62,725,280)
        label(x+365,y+363,detail,18,INK,'R','c')
        link(x,y,737,381,'F'+str(n))
    doc.showPage()
def perimeter():
    begin(23,'围墙、双门与哨塔分布','wall')
    title('围墙、双门与哨塔分布','SITE EDGES    /    REV 02','三座营地均设南侧前门和北侧后门，四角各设一座哨塔，东、西两侧各增设一座。图中上方为北。')
    box(0,249,PW,544,NAVY)
    for j,r in enumerate(REGIONS):
        x=52+504*j;y=342;s=484/168
        label(x,292,THEME[r][1]+'  /  '+THEME[r][0],24,WHITE,'B')
        label(x+483,293,'N ↑',21,CYAN,'X','r')
        photo(r+'-roof',x,y,484,136*s)
        def xy(i,k):return x+(i+.5)*s,y+(k+.5)*s
        def route(path,c,width,dash=None):
            doc.setLineCap(1);doc.setLineJoin(1);doc.setStrokeColor(color(c));doc.setLineWidth(width)
            if dash:doc.setDash(dash)
            p=doc.beginPath();p.moveTo(xy(*path[0])[0],PH-xy(*path[0])[1])
            for i,k in path[1:]:
                xx,yy=xy(i,k);p.lineTo(xx,PH-yy)
            doc.drawPath(p,fill=0,stroke=1);doc.setDash([]);doc.setLineCap(0)
        path=LINES[r];idx=path.index(REAR_LINE[r])
        for edge in (path[:idx+1],path[idx+1:]):
            route(edge,NAVY,5.5);route(edge,'#32caec',2.55)
        route(ROUTES[r][0],NAVY,5.3);route(ROUTES[r][0],GOLD,2.9,[6,4])
        for t,(i,k) in enumerate(TOWERS[r],1):
            u,v=xy(i+6,k+6)
            pin(u,v,'T'+str(t),BLUE,WHITE,13,WHITE)
            link(u-15,v-15,30,30,'F12')
        for t,pos in enumerate(wall_openings(r),1):
            u,v=xy(*pos)
            pin(u,v,'G'+str(t),GOLD,DEEP,14,DEEP)
            link(u-16,v-16,32,32,'F1')
        label(x+242,764,['红土主路从指挥楼西侧绕行','南门与北门错开，主路绕过内院','北门内侧支路通向公路转运厅'][j],17,ICE,'B','c')
        link(x,265,484,56,r)
    for i,(head,note,info) in enumerate([
            ('连续围墙','沿用地边界转折，门楼两侧与墙体相接。','墙身高 4 格，立柱和照明另计。'),
            ('前门与后门','G1 为前门，G2 为后门，虚线为贯通主路。','两座门洞均净宽 9 格、净高 5 格。'),
            ('四角与两侧哨塔','T1 从西北角开始，按顺时针方向编号。','每座哨塔内均有通往顶层的折返楼梯。')]):
        x=52+i*504
        if i==0:
            ln(x,854,x+42,854,NAVY,8);ln(x,854,x+42,854,'#32caec',4)
        else:pin(x+18,855,'G1' if i==1 else 'T1',GOLD if i==1 else BLUE,DEEP if i==1 else WHITE,17)
        label(x+59,854,head,24,INK,'B')
        label(x,911,note,18,INK,'R',cap=475)
        label(x,956,info,18,SLATE,'R',cap=475)
    doc.showPage()
def save():
    global doc
    doc=canvas.Canvas(str(FOLIO),pagesize=(PW,PH),pageCompression=1,invariant=1)
    doc.setTitle('维和营地建筑蓝图 · 三地审阅稿 02');doc.setAuthor('Dragon Rise')
    doc.setSubject('三地总图、十三类建筑、上层平面和剖面')
    cover()
    for r in REGIONS:site(r)
    for n in range(1,14):facility(n)
    upper();sections()
    for r in REGIONS:interiors(r)
    perimeter()
    doc.save()
def proofs():
    pdf=PdfReader(FOLIO)
    assert len(pdf.pages)==N
    assert len(pdf.outline)==N
    total=0
    for i,page in enumerate(pdf.pages):
        assert 'DRAGON RISE' in page.extract_text()
        for ref in page.get('/Annots',[]):
            ann=ref.get_object()
            assert ann['/Dest'][0].idnum in {p.indirect_reference.idnum for p in pdf.pages}
            total+=1
    print('verified',N,'pages',total,'internal links')
    (OUT/'sheets').mkdir(exist_ok=True)
    grid=Image.new('RGB',(1608,6*284),'#b6c7c8')
    pdf=pdfium.PdfDocument(str(FOLIO))
    for i in range(len(pdf)):
        pg=pdf[i]
        fname=['Overview','Africa','Middle_East','Europe']+['F'+str(n).zfill(2) for n in range(1,14)]+['Upper','Sections','Inside_A','Inside_M','Inside_E','Perimeter']
        im=pg.render(scale=1.5).to_pil().convert('RGB')
        im.save(OUT/'sheets'/f'{i+1:02}_{fname[i]}.png',compress_level=5)
        if i==0:im.resize((1600,1100),Image.Resampling.LANCZOS).save(OUT/'Preview.png')
        if i==22:im.resize((1600,1100),Image.Resampling.LANCZOS).save(OUT/'Perimeter.png')
        if i in (1,5,16,17,18,19):im.resize((1120,770),Image.Resampling.LANCZOS).save(TEMP/(str(i+1)+'proof.png'))
        grid.paste(im.resize((396,272),Image.Resampling.LANCZOS),(i%4*402+3,i//4*284+5))
        pg.close()
    grid.save(TEMP/'proofs.png')
    pdf.close()
    print('proofs ok',flush=True)
if __name__=='__main__':
    save()
    proofs()
