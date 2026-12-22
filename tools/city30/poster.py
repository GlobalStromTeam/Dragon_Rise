from cities import *
from PIL import Image,ImageDraw
import plates as g
from plates import txt,line,rect,BD,CN,BOLD,MONO
from draw import axon
from atlas_print import accent,tint,ink,paper,rule,muted,grid,chip,white
import json
g.OUT=OUT/'plates'
g.TEMP=WORK
def base(n,label,en,r='R'):
    g.im=Image.new('RGB',(3360,2376),paper)
    g.dr=ImageDraw.Draw(g.im)
    rect(96,72,152,128,accent[r])
    for j in range(3):rect(106+11*j,96-6*j,111+11*j,118,paper)
    txt(174,101,'DRAGON RISE    /    CITY ATLAS',34,ink,BOLD)
    txt(3250,101,'JAVA  1.20.1     /     '+f'{n:02d}   —   04',36,ink,MONO,'rm')
    line(96,169,3264,169,ink,4)
    txt(96,274,label,89,ink,BD)
    txt(3260,283,en,42,accent[r],BOLD,'rm')
    line(98,2228,3260,2228,ink,3)
    txt(100,2280,'三座小城   /   自然生成与查找',32,muted,BD)
    txt(3256,2280,'DRCITY    /    96 × 80     /     30 CHUNKS',32,muted,MONO,'rm')
def paste(a,x,y,w,h):
    im=Image.open(OUT/'views'/(a.id+'.png'))
    im.thumbnail((w,h),Image.Resampling.LANCZOS)
    u,v=x+(w-im.width)//2,y+(h-im.height)//2
    g.im.paste(im,(u,v),im.getchannel('A'))
def finishpage(name):
    g.save(name+'.png')
def overview(samples):
    base(1,'三座小城  /  自然生成','WORLD GENERATION     +     LOCATE')
    txt(103,424,'找最近的一座',43,muted,BD)
    txt(465,427,'/locate structure #drcity:towns',50,ink,BOLD)
    txt(3258,422,'每座 96 × 80 格，约 30 个区块',42,ink,BD,'rm')
    for n,a in enumerate(samples):
        x=102+n*1067
        c=accent[a.r]
        rect(x,553,x+1020,570,c)
        txt(x,668,a.tag,56,c,BD)
        txt(x+1012,668,a.en,35,muted,BOLD,'rm')
        grid(x,780,1015,799,65)
        paste(a,x,779,1018,800)
        txt(x,1694,a.cn,72,ink,BD)
        txt(x+1016,1693,{'M':'沙漠','E':'平原、向日葵平原','A':'热带草原'}[a.r],38,c,BD,'rm')
        txt(x,1804,a.brief,39,muted,BD)
        rect(x,1891,x+1020,2009,tint[a.r])
        txt(x+19,1953,'/locate structure drcity:'+a.id,46,c,BOLD)
    txt(102,2131,'每城设有学校、商场、两处公共停车场、篮球场、足球场、社区门诊和工厂。',43,ink,BD)
    finishpage('00_Cities')
    g.im.resize((1620,1146),Image.Resampling.LANCZOS).save(OUT/'Preview.png')
def diagram(a,x,y,scale):
    # Every plan cell is read from the same voxel model as the NBT export.
    for i in range(a.w):
        for k in range(a.d):
            b=a.b.get((i,2,k),'air')
            m=state(a.b[i,1,k])[0]
            co=axon.RGB.get(m,(171,177,167))
            if any(l<=i<=u and t<=k<=v for l,t,u,v in a.rooms):
                co=(246,238,215) if (i,3,k) not in a.b else (47,75,76)
            elif b=='water':co=(62,157,164)
            elif b.endswith('_log'):co=(71,107,62)
            elif b not in ('air','grass') and (i,3,k) in a.b:co=(64,82,78)
            co=tuple(int(v*.83+254*.17) for v in co)
            u,v=x+i*scale,y+k*scale
            rect(u,v,u+scale-1,v+scale-1,co)
    for i in range(0,97,16):
        for j in range(0,80*scale,17):line(x+i*scale,y+j,x+i*scale,y+j+5,paper,2)
    for i in range(0,81,16):
        for j in range(0,96*scale,17):line(x+j,y+i*scale,x+j+5,y+i*scale,paper,2)
    rect(x,y,x+96*scale,y+80*scale,None,ink,3)
    for n,(s,i,j,k) in enumerate(a.points,1):
        u=x+(i+.5)*scale
        v=y+(k+.5)*scale
        g.dr.ellipse((u-29,v-29,u+29,v+29),fill=ink,outline=white,width=3)
        txt(u,v-1,str(n),35,white,BOLD,'mm')
def detail(a,n):
    r=a.r
    c=accent[r]
    base(n+2,a.cn+'  /  '+a.tag,a.en+'   /   '+a.id.upper(),r)
    txt(108,425,'全城轴测图',45,ink,BD)
    txt(1990,425,'X 96    Z 80',39,c,BOLD,'rm')
    grid(103,516,1880,1375)
    paste(a,100,490,1890,1420)
    txt(2098,425,'首层索引',45,ink,BD)
    txt(3250,425,'N ↑     16 × 16 GRID',34,c,BOLD,'rm')
    diagram(a,2097,506,12)
    for i,(s,*_) in enumerate(a.points):
        x=2100+(i//5)*582
        y=1558+i%5*93
        txt(x,y,'%02d'%(i+1),39,c,BOLD)
        txt(x+82,y-3,s,41,ink,BD)
    txt(104,1992,a.brief,47,ink,BD)
    rect(102,2070,1989,2174,tint[r])
    txt(124,2123,'/locate structure drcity:'+a.id,51,c,BOLD)
    txt(2100,2070,'虚线每格为 16 × 16 方块，图示为原始朝向。',35,muted)
    txt(2100,2137,'自然生成时整座小城会随机旋转。',35,muted)
    finishpage(a.id)
def make_pdf(samples):
    from reportlab.pdfgen import canvas
    from reportlab.lib.pagesizes import landscape,A3
    from pypdf import PdfReader
    import pypdfium2
    size=landscape(A3)
    dest=OUT/'City_Atlas.pdf'
    doc=canvas.Canvas(str(dest),pagesize=size,pageCompression=1)
    doc.setTitle('三座小城  /  自然生成与定位')
    doc.setAuthor('Dragon Rise')
    for k,title in [('00_Cities','查找指令')]+[(a.id,a.cn) for a in samples]:
        doc.bookmarkPage(k)
        doc.addOutlineEntry(title,k)
        doc.drawImage(str(g.OUT/(k+'.png')),0,0,*size)
        doc.showPage()
    doc.save()
    assert len(PdfReader(dest).pages)==4
    checks=Image.new('RGB',(1728,1224),paper)
    for i,page in enumerate(pypdfium2.PdfDocument(str(dest))):
        v=page.render(scale=859/size[0]).to_pil()
        checks.paste(v,((i%2)*864,(i//2)*612))
    checks.save(WORK/'print_proof.png')
if __name__=='__main__':
    g.OUT.mkdir(parents=True,exist_ok=True)
    samples=cities()
    overview(samples)
    for n,a in enumerate(samples):detail(a,n)
    make_pdf(samples)
