"""Offline catalogue of actual exports. Run after build.py."""
import csv,json,os,sys
from pathlib import Path
from PIL import Image,ImageDraw,ImageFont
from render import root,render,tmp
from inspect_fit import bounds
from parts import parts

ink='#22312e'
muted='#5c6a66'
paper='#f1f2ed'
stroke='#c1c9c1'
accent='#975028'
def font(size,bold=False):
    folder=Path(os.environ.get('WINDIR','C:/Windows'))/'Fonts'
    return ImageFont.truetype(str(folder/('msyhbd.ttc' if bold else 'msyh.ttc')),size)
def txt(im,x,y,s,sz=24,color=ink,bold=False,anchor='lt'):
    ImageDraw.Draw(im).text((x,y),s,font=font(sz,bold),fill=color,anchor=anchor)
def rule(im,x,y,X,Y,color=stroke,w=1):
    ImageDraw.Draw(im).line((x,y,X,Y),fill=color,width=w)
def place(im,name,left,top,w,h,a,e,hide=(),aa=2):
    part=render(name,a,e,w,h,hide,aa=aa)
    im.paste(part,(left,top),part)
def head(im,title,tag):
    w=im.width
    txt(im,62,38,'DRAGON RISE    /    VEHICLE ART     +     01',19,muted,True)
    txt(im,60,80,title,45,ink,True)
    txt(im,w-60,116,tag,20,muted,True,'rb')
    rule(im,60,154,w-60,154,ink,3)

def catalogue():
    sheet=Image.new('RGB',(1920,3297),paper)
    head(sheet,'装甲载具内饰部件库','55  PARTS     /     BLOCKBENCH     +     BEDROCK')
    rows=[['编号','部件','工程名','安装基准','宽 X','高 Y','深 Z','元素数','枢轴到最小角','枢轴到最大角']]
    for i,(code,p) in enumerate(parts.items()):
        j,k=i%5,i//5
        x=60+j*360
        y=166+k*277
        bb=json.loads((root/'parts'/(p['name']+'.bbmodel')).read_text(encoding='utf8'))
        lo,hi=bounds(bb)
        fmt=lambda v:','.join(f'{n:.2f}' for n in v)
        rows.append([code,p['cn'],p['name'],p['mount'],*map(lambda x:round(x,2),hi-lo),
                     len(bb['elements']),fmt(lo),fmt(hi)])
        if j!=4:rule(sheet,x+360,y+11,x+360,y+251)
        rule(sheet,x,y+266,x+360,y+266)
        pitch=44 if code in ('A05','D03','S01','S07','T01','T02','E06','S04') else 19
        if code in ('E06','S04','A06'):pitch=-31
        place(sheet,p['name'],x+33,y+12,294,193,p['view'],pitch)
        txt(sheet,x+22,y+221,code,23,accent,True)
        txt(sheet,x+85,y+221,p['cn'],22,ink,True)
    txt(sheet,60,3227,'单件按格子独立取景    /    实际尺寸与拼接基准见 parts.csv',21,muted)
    txt(sheet,1860,3227,'16 U  =  1 BLOCK     /     512 PX',21,muted,True,'rt')
    with (root/'parts.csv').open('w',encoding='utf-8-sig',newline='') as f:
        csv.writer(f).writerows(rows)
    sheet.save(root/'catalog.png')
    sheet.resize((960,1648),Image.Resampling.LANCZOS).save(tmp/'small.png')
    print('catalogue',flush=True)

def poster():
    im=Image.new('RGB',(1920,1480),paper)
    head(im,'装甲车乘员舱与炮塔吊篮','INTERIOR KIT      /      ASSEMBLIES     01 – 03')
    rule(im,1220,193,1220,1387)
    rule(im,1264,802,1860,802)
    txt(im,60,199,'01    /    装甲输送车内舱',29,ink,True)
    txt(im,60,251,'双前席、八个壁挂座位和下翻尾门    ·    近侧舱壁与部分附件已隐藏',21,muted)
    place(im,'apc',45,304,1155,784,-57,40,('apc_starboard','apc_overhead','a02_jumpseat_5','a02_jumpseat_6','a02_jumpseat_7','a02_jumpseat_8'))
    txt(im,1260,199,'02    /    双人炮塔吊篮',29,ink,True)
    txt(im,1260,251,'八边座圈、分段护网、转盘与乘员设备',21,muted)
    place(im,'basket',1241,308,633,465,-23,34)
    txt(im,1260,845,'03    /    通信设备墙',29,ink,True)
    txt(im,1260,897,'通风、电台、通话器、应急与储物部件',21,muted)
    place(im,'radio_bay',1251,950,621,434,23,17)
    rule(im,60,1095,1177,1095)
    for x,model,label,yaw,pitch in [(62,'a02_jumpseat','A02   悬挂式折叠座椅',31,20),(343,'d05_cluster','D05   模拟仪表台',18,14),
                                 (640,'d09_sight','D09   双目观瞄镜',-29,21),(927,'e01_radio','E01   车载电台',27,18)]:
        place(im,model,x,1120,241,186,yaw,pitch)
        txt(im,x+120,1345,label,20,ink,True,'mt')
    rule(im,60,1404,1860,1404,ink,2)
    txt(im,60,1430,'DR    /    55 个独立部件      •      共用 512 × 512 图集      •      离线模型预览',19,muted)
    txt(im,1860,1430,'16 U  =  1 BLOCK',18,muted,True,'rt')
    im.save(root/'overview.png')
    im.resize((1104,851),Image.Resampling.LANCZOS).save(tmp/'overview.png')
    print('poster',flush=True)

def details():
    for model,yaw,pitch,hide in [('apc',-44,55,('apc_starboard','apc_overhead')),('basket',19,56,()),('radio_bay',19,14,())]:
        im=Image.new('RGB',(1536,1230),paper)
        place(im,model,30,32,1476,1166,yaw,pitch,hide)
        im.save(root/'examples'/(model+'.png'))
    print('examples',flush=True)

def breeches():
    im=Image.new('RGB',(1920,2030),paper)
    head(im,'牵引式火炮 · 炮尾部件','05  BREECH ASSEMBLIES     /     B01 – B05')
    for x,s in [(60,'实物造型参考'),(605,'正后方'),(1090,'侧后方'),(1610,'侧面')]:
        txt(im,x,183,s,22,muted,True,'lt' if x==60 else 'mt')
    labels=[('英制六磅反坦克炮','窄立闩与侧置肩托'),('M101 榴弹炮','侧向开口与平行导轨'),
            ('施耐德 75 毫米野炮','短后盖与侧手轮'),('施耐德 155 毫米榴弹炮','上配重与宽闩盖'),
            ('FH70 榴弹炮','拱形后端与长托盘')]
    for i,(code,p) in enumerate((k,v) for k,v in parts.items() if k.startswith('B')):
        y=232+i*337
        rule(im,60,y,1860,y)
        txt(im,60,y+93,code,32,accent,True)
        txt(im,60,y+153,labels[i][0],25,ink,True)
        txt(im,60,y+207,labels[i][1],22,muted)
        a=p['view']
        for x,w,az,el in [(401,410,0,3),(850,480,a,21),(1363,497,-90 if a>=0 else 90,3)]:
            place(im,p['name'],x,y+22,w,290,az,el)
    rule(im,60,1924,1860,1924,ink,2)
    txt(im,60,1958,'统一前接面轴心    /    炮尾朝 +Z    /    各视图独立取景，尺寸见 parts.csv',22,muted)
    txt(im,1860,1958,'DRAGON RISE     •     离线预览',20,muted,True,'rt')
    im.save(root/'examples'/'breeches.png')
    im.resize((1152,1218),Image.Resampling.LANCZOS).save(tmp/'breeches.png')
    print('breeches',flush=True)

if __name__=='__main__':
    for action in sys.argv[1:] or ['catalogue','poster','details','breeches']:
        globals()[action]()
