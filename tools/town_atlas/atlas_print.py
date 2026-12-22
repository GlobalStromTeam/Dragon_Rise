"""Architectural index, annotated plans and modular road catalogue."""
from towns import *
import plates as g
from PIL import Image,ImageColor,ImageDraw,ImageFont
from draw import axon
from plates import txt,rect,line,BD,CN,MONO,BOLD,HEAD,BW,BH
g.OUT=OUT/'plates'
g.TEMP=TEMP
ink='#163337'; muted='#526b6a'; rule='#aabcb2'; paper='#f5f3e9'; soft='#e7e9dc'; white='#fffff9'
accent={'M':'#a95129','E':'#22635c','A':'#305e88','R':'#163337'}
tint={'M':'#f1e2cb','E':'#dfe9de','A':'#dfe9ee','R':'#e1e9e5'}
src={'M':'OMAN    /    NIZWA','E':'NETHERLANDS    /    ELBURG','A':'KENYA    /    ROADSIDE TRADING'}
tags={'M':'错巷、井院、遮阳拱廊','E':'直街、钟楼、红砖山墙','A':'土路肩、临街摊棚、高架水塔'}
narr={
'M':['沿井院向北拐进阴凉的过街巷，','从客舍的木梯上屋顶俯看集市。'],
'E':['沿直街找到喷泉，从钟楼前穿过，','再沿街屋背面的小路绕回南口。'],
'A':['从候车亭穿过主路到果摊，','沿水塔旁的土巷绕到商店背后。']}
def start(num,topic,r='R',sub=''):
    g.im=Image.new('RGB',(BW,BH),paper)
    g.dr=ImageDraw.Draw(g.im)
    rect(100,80,156,135,accent[r])
    for j in range(3):rect(110+11*j,104-6*j,115+11*j,125,paper)
    txt(180,109,'DRAGON RISE    /    TOWN STUDIES',34,ink,BOLD)
    txt(3255,109,'JAVA   1.20.1     /     '+f'{num:02d}   —   08',35,ink,MONO,'rm')
    line(100,172,3260,172,ink,4)
    txt(100,277,topic,90,ink,BD)
    txt(3255,288,sub,37,accent[r],BOLD,'rm')
    line(100,2231,3260,2231,ink,3)
    txt(100,2280,'聚落样板集     /     建筑与街巷',32,muted,BD)
    txt(3260,2280,'DRTOWN   /   '+('KIT  —  01' if r=='R' else src[r]),31,muted,MONO,'rm')
def grid(x,y,w,h,step=56):
    for i in range(x,x+w+1,step):line(i,y,i,y+h,'#e7e6da',2)
    for j in range(y,y+h+1,step):line(x,j,x+w,j,'#e7e6da',2)
    for i in (x,x+w):
        for j in (y,y+h):g.cross(i,j,11,rule)
def paste(a,x,y,w,h):
    img=Image.open(TEMP/(a.num+'.png'))
    img.thumbnail((w,h),Image.Resampling.LANCZOS)
    xx,yy=x+(w-img.width)//2,y+(h-img.height)//2
    g.im.paste(img,(xx,yy),img.getchannel('A'))
def chip(x,y,s,c,w=133):
    rect(x,y-31,x+w,y+31,c)
    txt(x+w/2,y,s,39,white,BOLD,'mm')
def save(name):g.save(name+'.png')
def cover(samples):
    start(1,'三座小镇  /  建筑群与路网','R','03  DISTRICTS     18  ROAD TILES     12  PLOTS')
    txt(103,404,'每个地区包含一组完整街区、一张空路网、六块道路和四块独立地块。',42,muted,CN)
    for j,a in enumerate(samples[::12]):
        r=a.r
        x=100+j*1068
        rect(x,520,x+1020,540,accent[r])
        txt(x,620,data[r][2],53,accent[r],BD)
        txt(x,696,src[r],32,muted,BOLD)
        grid(x,770,1010,828)
        paste(a,x,766,1018,829)
        chip(x,1713,a.num,accent[r])
        txt(x+162,1705,a.cn,75,ink,BD)
        txt(x,1824,tags[r],45,ink,BD)
        for k,s in enumerate(narr[r]):txt(x,1926+59*k,s,38,muted,CN)
        txt(x,2120,'45 × 45     /     '+str(len(a.rooms))+' BUILDINGS     /     '+r+'01 — '+r+'12',34,ink,BOLD)
    save('00_Overview')
def arrow(x,y,d,n,c):
    dx,dz=ports[d]
    g.dr.polygon([(x+dx*n,y+dz*n),(x+dz*.58*n-dx*.4*n,y+dx*.58*n-dz*.4*n),(x-dz*.58*n-dx*.4*n,y-dx*.58*n-dz*.4*n)],fill=c)
def plan(a,x,y,size,buildings=True):
    step=size/a.w
    def box(i,k,fill,pad=0):
        rect(x+i*step+pad,y+k*step+pad,x+(i+1)*step-pad,y+(k+1)*step-pad,fill)
    for i in range(a.w):
        for k in range(a.d):
            j=a.paths.get((i,k),0)
            co={0:'#e3e2d4',1:'#d8cfb5',2:'#cba97a',3:accent[a.r]}[j]
            if buildings:
                if any(l<=i<=u and t<=k<=v for l,t,u,v in a.rooms):co='#fffdf5'
                b=a.b.get((i,2,k),'')
                if b and b not in ('grass','fern') and not b.endswith('_carpet'):
                    co=('#50a2ad' if b=='water' else '#61815d' if b.endswith('_log') or '_leaves' in b else '#284044' if (i,3,k) in a.b else '#909c8d')
            box(i,k,co)
    for i in range(0,a.w+1,5):
        u=x+i*step
        v=y+i*step
        for k in range(0,size,13):
            line(u,y+k,u,y+k+3,'#a5afa2',1)
            line(x+k,v,x+k+3,v,'#a5afa2',1)
    rect(x,y,x+size,y+size,None,ink,3)
    if buildings:
        for n,(name,i,j,k) in enumerate(a.points,1):
            u=x+(i+.5)*step
            v=y+(k+.5)*step
            g.dr.ellipse((u-31,v-31,u+31,v+31),fill=ink,outline=paper,width=4)
            txt(u,v-1,str(n),37,white,BOLD,'mm')
    for d in a.dirs:
        dx,dz=ports[d]
        arrow(x+size/2+dx*(size/2+15),y+size/2+dz*(size/2+15),d,18,ink)
def district(batch,idx):
    a,net=batch[:2]
    r=a.r
    c=accent[r]
    start(2+idx*2,data[r][2]+'  /  '+a.cn,r,src[r])
    chip(104,425,a.num,c)
    txt(265,423,'街区轴测图',44,ink,BD)
    txt(1890,425,f'X 45     Y {a.h}     Z 45',37,muted,MONO,'rm')
    txt(2030,423,'首层平面',44,ink,BD)
    txt(3250,426,'N ↑     5 × 5 GRID',34,c,BOLD,'rm')
    grid(105,516,1780,1425)
    paste(a,102,515,1788,1432)
    plan(a,2097,529,1098)
    for i,(name,*_) in enumerate(a.points):
        u=2040+(i//4)*616
        v=1730+i%4*76
        txt(u,v,'%02d'%(i+1),37,c,BOLD)
        txt(u+77,v-3,name,40,ink,BD)
    txt(105,2030,a.brief,39,ink,BD)
    txt(105,2130,'/place template drtown:'+a.id+' ~ ~-2 ~',40,c,BOLD)
    txt(2042,2044,'深色为墙体与设施，色带为街巷。',34,muted)
    txt(2042,2124,'箭头为道路接口，编号对应可到达位置。',34,muted)
    save(a.num+'_District')
def modules(batch,idx):
    a,net=batch[:2]
    r=a.r
    c=accent[r]
    start(3+idx*2,a.cn+'  /  路网与地块',r,'15 × 15  MODULES     /     45 × 45  NETWORK')
    chip(106,438,net.num,c)
    txt(266,435,'空路网',46,ink,BD)
    plan(net,145,559,855,False)
    for j,(color,word) in enumerate([(c,'主街'),('#cba97a','支路及广场'),('#d8cfb5','路缘'),('#e3e2d4','可换地块')]):
        xx=116+(j%2)*448
        yy=1511+(j//2)*72
        rect(xx,yy-18,xx+45,yy+18,color)
        txt(xx+70,yy-2,word,36,ink,BD)
    txt(116,1730,'45 × 45  /  地表两层',42,c,BD)
    txt(116,1810,'沿用完整街区的街巷走向，',36,muted)
    txt(116,1870,'保留底板和铺装，建筑可自行搭配。',36,muted)
    txt(116,1990,'/place template',37,ink,BOLD)
    txt(116,2050,'drtown:'+net.id+' ~ ~-2 ~',39,c,BOLD)
    line(1099,398,1099,2150,rule,2)
    txt(1180,433,'道路模块',46,ink,BD)
    txt(3250,435,'03  —  08     /     7 + 2',35,c,BOLD,'rm')
    for j,v in enumerate(batch[2:8]):
        x=1164+(j%3)*707
        y=496+(j//3)*476
        paste(v,x+28,y,596,347)
        txt(x+35,y+390,v.num,37,c,BOLD)
        txt(x+135,y+387,tiles[j][1],40,ink,BD)
        txt(x+622,y+390,v.dirs,34,muted,MONO,'rm')
    line(1178,1440,3256,1440,rule,3)
    txt(1180,1511,'独立地块',46,ink,BD)
    txt(3250,1510,'09  —  12     /     FRONT  +Z',35,c,BOLD,'rm')
    for j,v in enumerate(batch[8:]):
        x=1167+j*529
        paste(v,x+10,1584,480,421)
        txt(x+15,2075,v.num,35,c,BOLD)
        txt(x+111,2071,v.cn,36,ink,BD)
    save(net.num+'_Kit')

def guide(samples):
    start(8,'拼装示例  /  外环街区','R','75 × 75     /     01  DISTRICT + 16  ROAD TILES')
    x,y,s=134,518,289
    txt(118,414,'从南侧路口进入，北向朝上',41,ink,BD)
    # Outermost road tiles shown at street width. The district uses a first-floor plan.
    a=samples[12]
    rect(x,y,x+s*5,y+s*5,soft)
    road=accent['E']
    pts=[(x+.5*s,y+.5*s),(x+4.5*s,y+.5*s),(x+4.5*s,y+4.5*s),(x+.5*s,y+4.5*s)]
    for (i,k),(u,v) in zip(pts,pts[1:]+pts[:1]):
        rect(min(i,u)-.23*s,min(k,v)-.23*s,max(i,u)+.23*s,max(k,v)+.23*s,road)
    for v in (.5,4.5):
        rect(x+2.27*s,y+(v-.5)*s if v>1 else y+v*s,x+2.73*s,y+v*s if v>1 else y+s,road)
        rect(x+(v-.5)*s if v>1 else x+v*s,y+2.27*s,x+v*s if v>1 else x+s,y+2.73*s,road)
    for i in range(6):
        line(x+i*s,y,x+i*s,y+5*s,rule,3)
        line(x,y+i*s,x+5*s,y+i*s,rule,3)
    plan(a,x+s,y+s,3*s,True)
    for i in range(5):
        for k in range(5):
            if i not in (0,4) and k not in (0,4): continue
            v='04' if i in (0,4) and k in (0,4) else '05' if i==2 or k==2 else '03'
            txt(x+s*(i+.5),y+s*(k+.5)-1,v,46,white,BOLD,'mm')
    txt(134,2071,'03  直路 × 8        04  转角 × 4        05  丁字口 × 4',40,ink,BD)
    txt(134,2151,'中心放 01 完整街区。边缘每格代表一块 15 × 15 的道路。',36,muted)
    line(1664,395,1664,2165,rule,3)
    txt(1754,440,'在空地上放置',57,ink,BD)
    txt(1755,551,'将数据包 ZIP 放入存档的 datapacks 文件夹，',40,ink)
    txt(1755,621,'执行 /reload。站在计划中南侧路段的中央。',40,ink)
    txt(1755,729,'选择一条指令，连同四周道路一起放置。',39,muted)
    for j,a in enumerate(samples[::12]):
        v=863+243*j
        chip(1755,v,a.num,accent[a.r])
        txt(1918,v-3,data[a.r][2]+'  /  '+a.cn,42,ink,BD)
        rect(1756,v+60,3250,v+159,tint[a.r])
        txt(1780,v+112,'/execute positioned ~-37 ~-2 ~-67 run function drtown:'+a.r.lower()+'_ring',36,ink,BOLD)
    txt(1755,1613,'手动接路',51,ink,BD)
    for j,word in enumerate(['地表在模板底部上方 1 格，所有模块底面对齐。','路口居中，路面 7 格，左右各有 1 格路缘。','以街区西北角为原点，南接直路的偏移为','X +15、Y 0、Z +45。转向时也要补偿旋转原点。']):
        txt(1755,1718+j*72,word,38,ink)
    txt(1755,2070,'模板会覆盖范围内的方块。请先在空置区域试放。',38,accent['M'],BD)
    txt(1755,2143,'环路覆盖 75 × 75 格，最高的街区为 26 格。',37,muted)
    save('07_Assembly')
def pages(samples):
    pages=[('三座小镇','00_Overview')]
    for a in samples[::12]:
        pages.extend([(a.cn+' · 街区',a.num+'_District'),(a.cn+' · 模块',a.r+'02_Kit')])
    return pages+[('拼装与放置','07_Assembly')]
def pdf(samples):
    from reportlab.pdfgen import canvas
    from reportlab.lib.pagesizes import A3,landscape
    from pypdf import PdfReader
    import pypdfium2 as pdfium
    dims=landscape(A3)
    out=OUT/'Town_Atlas.pdf'
    c=canvas.Canvas(str(out),pagesize=dims,pageCompression=1)
    c.setTitle('三座小镇  |  建筑群与路网')
    c.setAuthor('Dragon Rise')
    for label,name in pages(samples):
        fp=g.OUT/(name+'.png')
        c.bookmarkPage(name)
        c.addOutlineEntry(label,name)
        c.drawImage(str(fp),0,0,*dims)
        c.showPage()
    c.save()
    doc=PdfReader(out)
    assert len(doc.pages)==len(doc.outline)==8
    doc=pdfium.PdfDocument(str(out))
    sheet=Image.new('RGB',(1600,4*573),'#e6dfd9')
    for i,p in enumerate(doc):
        im=p.render(scale=789/dims[0]).to_pil()
        sheet.paste(im,(800*(i%2),573*(i//2)))
    sheet.save(TEMP/'audit.png')
    print('PDF checked',out,out.stat().st_size)
if __name__=='__main__':
    import sys
    samples=atlas()
    if 'pdf' not in sys.argv:
        cover(samples)
        for i in range(3):
            batch=samples[i*12:i*12+12]
            district(batch,i)
            modules(batch,i)
        guide(samples)
    if 'art' not in sys.argv:pdf(samples)
