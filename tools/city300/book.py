"""Print the actual saved terrain maps alongside flat planning models."""
from pathlib import Path
import json
from PIL import Image
from atlas_print import ink,muted,accent,paper,white,tint,grid,chip
from plates import txt,rect,line,BD,CN,BOLD,MONO
import plates as g
from poster import base
OUT=Path('art/city300')
WORK=Path('build/city300')
g.OUT=OUT/'plates'
g.TEMP=WORK
g.OUT.mkdir(exist_ok=True,parents=True)
S=[('oasis','M','中东沙漠','DATE COURT','砂岩拱廊、风塔与椰枣加工厂'),('elms','E','欧洲平原','ELM MARKET','红砖街屋、钟楼与机械厂'),('market','A','东非平原','RED EARTH','铁皮屋顶、沿街摊棚与粮仓')]
def header(n,title,subtitle,r='R'):
    base(n,title,subtitle,r)
    rect(90,2246,3270,2333,paper)
    txt(100,2280,'三座城市    /    地形与街区',33,muted,BD)
    txt(3255,2280,'FORGE  1.20.1    /    300 × 256     /     300 CHUNKS',32,muted,MONO,'rm')
def place(path,x,y,w,h):
    im=Image.open(path).convert('RGBA')
    im.thumbnail((w,h),Image.Resampling.LANCZOS)
    g.im.paste(im,(x+(w-im.width)//2,y+(h-im.height)//2),im.getchannel('A'))
def read(id):return json.loads((OUT/(id+'.json')).read_text(encoding='utf8'))
def terrain(results):
    from PIL import ImageDraw
    g.im=Image.new('RGB',(2700,1118),paper)
    g.dr=ImageDraw.Draw(g.im)
    txt(58,83,'三城实测  /  郊区与地形',56,ink,BD)
    txt(2642,84,'DRAGON RISE   /   1.20.1     +     SEED  0     /     N ↑',32,muted,MONO,'rm')
    for i,(id,r,area,en,info) in enumerate(S):
        x=58+868*i
        a=read(results[id]['layout'])
        rect(x,164,x+846,173,accent[r])
        txt(x,240,a['name']+'   /   '+area,42,accent[r],BD)
        txt(x+843,241,str(a['buildings'])+' 栋',35,ink,BD,'rm')
        place(OUT/'maps'/(id+'.png'),x,301,846,734)
    txt(58,1071,'按测试存档方块绘制，保留四周 16 格原生地形。',28,muted,BD)
    txt(2642,1071,'/function drcity:find',32,ink,BOLD,'rm')
    g.im.resize((1920,795),Image.Resampling.LANCZOS).save(OUT/'Terrain.png')
def cover():
    header(1,'三座城市  /  20 个街区','30   →   300   CHUNKS')
    txt(100,423,'生成范围',42,muted,BD)
    txt(330,425,'96 × 80    →    300 × 256',49,ink,BOLD)
    txt(3253,425,'/function drcity:find',48,ink,BOLD,'rm')
    for j,(id,r,area,en,info) in enumerate(S):
        a=read(id)
        x=102+1067*j
        c=accent[r]
        rect(x,542,x+1018,559,c)
        txt(x,657,area,52,c,BD)
        txt(x+1016,655,en,34,muted,BOLD,'rm')
        grid(x,753,1018,777,69)
        place(OUT/'views'/(id+'.png'),x,741,1021,800)
        txt(x,1641,a['name'],69,ink,BD)
        counts=[a['buildings']]+[read(id+'_'+str(t))['buildings'] for t in (1,2,3)]
        txt(x+1014,1645,f'{min(counts)} – {max(counts)} 栋建筑',44,c,BD,'rm')
        txt(x,1766,info,39,muted,BD)
        rect(x,1863,x+1018,1984,tint[r])
        txt(x+20,1927,'/drcity find '+id,46,c,BOLD)
    txt(104,2112,'每座城有四种布局。外围住宅逐段退让，工厂、货场和短支路接入原地形。选址时优先避开河湖和海岸。',39,ink,BD)
    g.save('00_Cities.png')
    g.im.resize((1640,1160),Image.Resampling.LANCZOS).save(OUT/'Preview.png')
def sheet(k,row,results):
    id,r,style,en,info=row
    c=accent[r]
    q=results[id]
    a=read(q['layout'])
    levels=q['heights']
    header(k+2,a['name']+'  /  '+style,en+'    /    '+str(a['buildings'])+'  BUILDINGS',r)
    txt(102,425,'实测地形俯视图',44,ink,BD)
    txt(2015,429,'N ↑     /     SEED  0',34,c,BOLD,'rm')
    place(OUT/'maps'/(id+'.png'),95,494,1935,1680)
    txt(2112,428,'街区分布',44,ink,BD)
    txt(3253,428,'05 × 04',41,c,BOLD,'rm')
    for j in range(4):
        for i in range(5):
            n=j*5+i
            u=2110+231*i
            v=520+168*j
            dis=a['districts'][n]
            dark=dis['kind'] in ('old','clinic','school','sports','mall','mills','yard','caravan','bazaar','garden')
            rect(u,v,u+218,v+153,c if dark else tint[r])
            col=white if dark else ink
            txt(u+16,v+38,str(n+1).zfill(2),33,col,BOLD)
            txt(u+201,v+39,'Y '+str(levels[n]),28,col,MONO,'rm')
            txt(u+16,v+103,dis['label'],33,col,BD)
    txt(2112,1250,'Y 为街区地面的方块高度。',36,muted)
    txt(2112,1310,'道路在街区之间爬坡，城边逐渐接入原地形。',36,muted)
    line(2112,1375,3253,1375,ink,2)
    for j,(val,word) in enumerate([(str(min(levels))+' – '+str(max(levels)),'地坪高度'),(str(q['roads'])+' / 12','主路交叉口'),(str(q['testedPositions']),'室内外检查点')]):
        u=2112+388*j
        txt(u,1478,val,50,c,BOLD)
        txt(u,1556,word,35,ink,BD)
    txt(2112,1692,'测试世界的城址',40,ink,BD)
    txt(2112,1765,'X '+str(q['boundsXZ'][0]+142)+'     Z '+str(q['boundsXZ'][1]+128),40,c,BOLD)
    txt(2112,1846,'实际位置随种子、模组和地形设置变化。',36,muted)
    rect(2112,1941,3252,2056,tint[r])
    txt(2140,1998,'/locate structure drcity:'+id,46,c,BOLD)
    txt(2112,2132,'俯视图从已保存的世界方块绘制，颜色为示意。',34,muted)
    g.save(id+'.png')
def pdf():
    from reportlab.pdfgen import canvas
    from reportlab.lib.pagesizes import A3,landscape
    from pypdf import PdfReader
    import pypdfium2 as pdfium
    target=OUT/'City300_Atlas.pdf'
    size=landscape(A3)
    doc=canvas.Canvas(str(target),pagesize=size)
    doc.setTitle('三座城市  /  300 区块')
    doc.setAuthor('Dragon Rise')
    for name,label in [('00_Cities','三座城市')]+[(s[0],read(s[0])['name']) for s in S]:
        doc.bookmarkPage(name)
        doc.addOutlineEntry(label,name)
        doc.drawImage(str(g.OUT/(name+'.png')),0,0,*size)
        doc.showPage()
    doc.save()
    assert len(PdfReader(target).pages)==4
    combo=Image.new('RGB',(1700,1212),paper)
    for n,pg in enumerate(pdfium.PdfDocument(str(target))):
        im=pg.render(scale=844/size[0]).to_pil()
        combo.paste(im,(n%2*850,n//2*605))
    combo.save(WORK/'pages.png')
if __name__=='__main__':
    results={q['name']:q for q in json.loads((OUT/'generation.json').read_text(encoding='utf8'))}
    cover()
    terrain(results)
    for i,row in enumerate(S):sheet(i,row,results)
    pdf()
