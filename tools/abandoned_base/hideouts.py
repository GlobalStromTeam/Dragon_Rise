"""Compile three occupied field sites with per-chunk garrison markers. Run from the mod root."""
from pathlib import Path
from random import Random
import json

import numpy as np
from nbtlib import ByteArray, Compound, Int
from PIL import Image, ImageColor, ImageDraw, ImageFont
from generate import Site, AIR, BAR, F, CR, GR, T, D, PL, W, ex
import axon

DATA = Path('src/main/resources/data/drcity/hideouts')
ART = Path('art/hideouts')
LOG = 'spruce_log'
SLAB = 'spruce_slab'
RED = 'red_wool'
BLACK = 'black_concrete'
KHAKI = 'green_terracotta'
SAND = 'smooth_sandstone'
DARK = 'dark_oak_planks'
LAMP = 'lantern'


def tent(a, x, z, cloth):
    b, p = a.box, a.put
    b(x+1,1,z,x+7,1,z+8,PL)
    for i, h in enumerate([3,4,5,6,6,6,5,4,3]):
        b(x+i,h,z-1,x+i,h,z+9,cloth)
        b(x+i,2,z,x+i,h-1,z,cloth)
        if i not in (3,4,5): b(x+i,2,z+8,x+i,h-1,z+8,cloth)
        if i in (0,8): b(x+i,2,z,x+i,2,z+8,cloth)
        for k in (z+1,z+7): p(x+i,h,k,'gray_terracotta')
    for k in (z-1,z+9):
        for i in (x+2,x+6): b(i,2,k,i,4,k,F)
    for i in (x+2,x+6):
        for k in (z+2,z+5):
            b(i,2,k,i,2,k+1,'green_carpet')
            p(i,2,k-1,'white_carpet')
    p(x+4,2,z+1,CR)
    p(x+4,5,z+8,'lantern[hanging=true]')
    a.points.append(('tent',x+4,2,z+2))


def tower(a, x, z, sand):
    b,p = a.box,a.put
    for i in (x+1,x+5):
        for k in (z+1,z+5):
            b(i,2,k,i,7,k,'cut_sandstone' if sand else LOG)
            b(i,9,k,i,11,k,F)
    for y in (3,6): a.wall(x+1,y,z+1,x+5,y,z+5,SAND if sand else DARK)
    b(x,8,z,x+6,8,z+6,PL)
    a.wall(x,9,z,x+6,9,z+6,SAND if sand else F)
    b(x,12,z,x+6,12,z+6,'sandstone_slab' if sand else 'dark_oak_slab')
    b(x+1,12,z+1,x+5,12,z+5,'orange_terracotta' if sand else KHAKI)
    b(x+1,2,z+3,x+1,8,z+3,LOG)
    b(x,2,z+3,x,8,z+3,'ladder[facing=west]')
    p(x,9,z+3,AIR)
    p(x+3,11,z+5,'lantern[hanging=true]')
    b(x+4,13,z+2,x+4,16,z+2,F)
    b(x,15,z+2,x+3,16,z+2,BLACK)
    b(x+2,15,z+2,x+2,16,z+2,RED)
    p(x,15,z+2,AIR)
    a.points.append(('ladder',x-1,2,z+3))


def shelter(a, x,z, roof):
    b,p = a.box,a.put
    for i in (x+1,x+9):
        for k in (z+1,z+7): b(i,2,k,i,5,k,LOG)
    b(x,6,z,x+10,6,z+8,roof)
    for k in (z,z+4,z+8): b(x,6,k,x+10,6,k,'gray_terracotta')
    b(x+1,2,z+1,x+9,4,z+1,PL)
    b(x+1,2,z+1,x+1,3,z+5,DARK)
    b(x+2,2,z+2,x+4,2,z+2,'stripped_spruce_wood')
    p(x+3,3,z+2,'observer[facing=south]')
    p(x+2,3,z+2,LAMP)
    p(x+7,2,z+2,'blast_furnace[facing=south]')
    p(x+6,2,z+2,CR)
    b(x+8,2,z+3,x+8,3,z+4,PL)
    b(x+4,5,z+6,x+6,5,z+6,F)
    p(x+5,4,z+6,'lantern[hanging=true]')
    a.points.append(('supplies',x+6,2,z+3))


def house(a,x,z):
    b,p = a.box,a.put
    b(x,1,z,x+11,1,z+9,'cut_sandstone')
    a.wall(x,2,z,x+11,5,z+9,SAND)
    a.wall(x,2,z,x+11,2,z+9,'sandstone')
    for i in (x+2,x+8):
        b(i,3,z+9,i+1,4,z+9,BAR)
        b(i,3,z,i+1,4,z,BAR)
    b(x+5,2,z+9,x+6,4,z+9,AIR)
    b(x+11,3,z+3,x+11,4,z+5,BAR)
    b(x-1,6,z-1,x+12,6,z+10,'cut_sandstone')
    a.wall(x,7,z,x+11,7,z+9,'sandstone_slab')
    b(x+1,7,z+9,x+2,7,z+9,AIR)
    for k in range(5):
        b(x+1,2,z+14-k,x+2,2+k,z+14-k,'sandstone_stairs[facing=north]')
    b(x+1,6,z+10,x+2,6,z+10,'sandstone_stairs[facing=north]')
    for i in (x+4,x+8): b(i,2,z+11,i,4,z+11,F)
    b(x+4,5,z+10,x+8,5,z+11,'red_terracotta')
    for i in (x+5,x+7): b(i,5,z+10,i,5,z+11,'white_terracotta')
    b(x+1,2,z+2,x+3,2,z+3,PL)
    p(x+2,3,z+3,LAMP)
    p(x+3,3,z+2,'note_block')
    p(x+9,2,z+2,CR)
    b(x+8,2,z+4,x+9,2,z+7,'red_carpet')
    b(x+2,7,z+3,x+4,7,z+5,'mud_bricks')
    b(x+3,8,z+4,x+3,13,z+4,BAR)
    b(x+2,12,z+4,x+4,12,z+4,BAR)
    p(x+3,14,z+4,'lightning_rod')
    a.points.extend([('store',x+9,2,z+3), ('roof',x+1,7,z+8)])


def palisade(a,style,rng):
    b,p = a.box,a.put
    for i in range(8,40):
        for x,z in ((i,8),(i,39),(8,i),(39,i)):
            if (z==39 and 21<=x<=26) or (x==39 and 20<=z<=22): continue
            if style=='desert':
                b(x,2,z,x,4,z,rng.choice(['sandstone',SAND,SAND,'cut_sandstone']))
                p(x,5,z,'cut_sandstone' if (x+z)%4==0 else 'sandstone_slab')
            elif style=='savanna':
                h = 5 if (x+z)%5==0 else rng.choice([3,4,4])
                b(x,2,z,x,h,z,LOG if h==5 else 'stripped_spruce_log')
            else:
                b(x,2,z,x,4 if (x+z)%5==0 else 3,z,LOG if (x+z)%5==0 else F)
    for x in (20,27):
        b(x,2,38,x,6,39,'cut_sandstone' if style=='desert' else LOG)
        p(x,7,39,LAMP)
    if style!='plains':
        b(20,6,38,27,6,39,'mud_bricks' if style=='desert' else DARK)
        for i in (21,26): b(i,5,38,i,5,39,SAND if style=='desert' else PL)
        b(22,6,39,25,6,39,BLACK)
        b(23,6,39,24,6,39,RED)


def site(style):
    a=Site(style,'','',48,48,'','',4,12)
    b,p = a.box,a.put
    sand = style=='desert'
    rng=Random(710+len(style))
    for x in range(6,42):
        for z in range(6,42):
            if abs(x-23.5)+abs(z-23.5)>32: continue
            track = abs(x-23.5)<rng.uniform(1.7,3.5) or abs(z-22)<rng.uniform(1.5,3.2)
            surface = 'sand' if sand else GR
            if track or rng.random()<.18:
                surface = rng.choice(['sandstone','sand','sand','cut_sandstone'] if sand else
                                     ['coarse_dirt','coarse_dirt','gravel','dirt'])
            p(x,1,z,surface)
    palisade(a,style,rng)
    tower(a,31,10,sand)
    if style=='plains':
        tent(a,11,11,KHAKI)
        tent(a,10,26,'cyan_terracotta')
        shelter(a,27,26,'brown_terracotta')
    elif sand:
        house(a,10,10)
        shelter(a,27,27,'white_terracotta')
        b(10,2,30,16,2,35,'mud_bricks')
        b(11,3,31,14,3,34,'mud_bricks')
        for x in (12,15):
            for z in (31,34): p(x,4 if x==12 else 3,z,'yellow_terracotta')
    else:
        shelter(a,10,11,'orange_terracotta')
        shelter(a,27,26,KHAKI)
        # Elevated service tank with a catwalk and feed pipe.
        for x in (12,17):
            for z in (28,33): b(x,2,z,x,6,z,LOG)
        b(11,7,27,18,7,34,DARK)
        for y in range(8,13):
            for x in range(12,18):
                for z in range(28,34):
                    if abs(x-14.5)+abs(z-30.5)<5:
                        p(x,y,z,T if y in (8,11) else 'waxed_weathered_cut_copper')
        b(17,2,31,17,8,31,'polished_andesite')
        b(18,3,31,19,3,31,'polished_andesite')
        b(11,2,30,11,6,30,'stripped_spruce_log')
        b(10,2,30,10,7,30,'ladder[facing=west]')
    # Open mess, benches and a small command radio.
    p(26,2,21,'campfire')
    for x in (24,28): b(x,2,20,x,2,22,'spruce_slab')
    for z in (20,22): p(26,2,z,'stone_slab')
    b(25,2,11,28,2,12,PL)
    p(26,3,11,'note_block')
    p(27,3,11,'observer[facing=south]')
    p(28,3,12,LAMP)
    b(25,3,11,25,9,11,BAR)
    p(25,10,11,'lightning_rod')
    for x,z in ((15 if sand else 11,22),(34,23),(29,36),(17,37)):
        b(x,2,z,x+2,2,z+1,'stripped_spruce_wood')
        b(x,3,z,x+1,3,z,PL)
        p(x,4,z,LAMP)
    for x,z in ((19,17),(35,19),(21,30),(13,36),(37,36)):
        if (x,2,z) not in a.b: p(x,2,z,'dead_bush' if sand else 'grass')
    guards=[(23,2,33),(20,2,22),(34,9,13)]
    if style!='plains': guards.append((30,2,19))
    if sand: guards.append((17,2,28))
    a.anchor=[(23,2,41),(41,2,21)]
    a.points.extend(('guard',x,y,z) for x,y,z in guards if y==2)
    a.finish()
    ex.walk(a)
    for x,y,z in guards:
        assert (x,y-1,z) in a.b and (x,y,z) not in a.b and (x,y+1,z) not in a.b
        p(x,y,z,'structure_void')
    return a


def export(a, report):
    ids={m:i for i,m in enumerate([AIR]+sorted(set(a.b.values())))}
    assert len(ids)<256
    columns=np.zeros((48,48,a.h-1),dtype=np.uint8)
    for (x,y,z),m in a.b.items(): columns[z,x,y-1]=ids[m]
    assert np.array_equal(columns[:,:,0]!=0,columns.any(axis=2))
    z,x=np.indices((48,48))
    outside=np.maximum.reduce([6-x,6-z,x-41,z-41,0*x,(abs(x-23.5)+abs(z-23.5)-32)/2])
    fade=np.minimum(16,np.ceil(outside*2.75)).astype(np.int8)
    assert np.array_equal(fade==0, columns[:,:,0]!=0)
    return ex.data(Compound(Height=Int(a.h-1),Palette=ex.native_palette(a,report),
                            Columns=ByteArray(columns.flatten().view(np.int8)),Fade=ByteArray(fade.flatten())))


def icon():
    # 18x18 RGBA GUI sprite. A masked face within a broken red sight ring.
    palette={'.':'00000000','x':'241923','r':'a02d39','R':'ee4a42','h':'ff9260',
             's':'343542','g':'585865','l':'97929a','w':'fff0b9'}
    rows=[
        '.......xxxx.......',
        '....xxxrRRrxxx....',
        '...xRRRxRRxRRRx...',
        '..xRrx.xrrx.xrRx..',
        '.xRxx..xxxx..xxRx.',
        '.xrx.xggggggx.xrx.',
        '.xx.xglgggsssx.xx.',
        'xxx.xggssssssx.xxx',
        'rRRxxsxxxxxxsxxRRr',
        'rRRxxhwRxxRwhxxRRr',
        'xxx.xsrrssrrsx.xxx',
        '.xx.xggssssssx.xx.',
        '.xrx.xgsssssx.xrx.',
        '.xRxx.xssssx.xxRx.',
        '..xRrx.xrrx.xrRx..',
        '...xRRRxRRxRRRx...',
        '....xxxrRRrxxx....',
        '.......xxxx.......']
    assert len(rows)==18 and all(len(r)==18 for r in rows)
    image=Image.new('RGBA',(18,18))
    image.putdata([ImageColor.getcolor('#'+palette[c],'RGBA') for row in rows for c in row])
    out=Path('src/main/resources/assets/dragonrise_reforge/textures/mob_effect')
    out.mkdir(parents=True,exist_ok=True)
    image.save(out/'terror_omen.png')


def overview(models):
    """Draw a field-guide sheet directly from the same block models as the game."""
    fonts=Path('C:/Windows/Fonts')
    if not (fonts/'msyhbd.ttc').exists(): return
    sheet=Image.new('RGB',(2220,870),'#f2f0e7')
    pen=ImageDraw.Draw(sheet)
    ink='#1c332e'
    def text(x,y,s,sz,color=ink,font='msyhbd.ttc',anchor='lt'):
        pen.text((x,y),s,font=ImageFont.truetype(str(fonts/font),sz),fill=color,anchor=anchor)
    text(60,42,'野外据点',55)
    text(2160,56,'DRAGON RISE    /    OVERWORLD     +     1.20.1',29,ink,'consolab.ttf','rt')
    pen.line((60,131,2160,131),ink,3)
    labels=[('平原帐篷营地',3,'#36694f'),('沙漠土堡',5,'#a34e2c'),('草原哨站',4,'#896124')]
    for i,(model,(name,guards,color)) in enumerate(zip(models,labels)):
        x=60+i*710
        view=axon.render(model,14)
        sheet.paste(view,(x+(680-view.width)//2,158+(440-view.height)//2),view)
        pen.line((x,620,x+680,620),color,4)
        text(x,653,name,40,color)
        text(x+680,663,f'{guards} 名守卫  /  {len(model.loot)} 个物资桶',25,ink,'msyh.ttc','rt')
        text(x,720,'/drcity hideout '+model.id,29,ink,'consolab.ttf')
    pen.line((60,787,2160,787),ink,2)
    text(60,810,'主世界  /  结构模板轴测图',24,ink,'msyh.ttc')
    text(2160,810,'驻守人数含一名塔楼狙击手',24,ink,'msyh.ttc','rt')
    sheet.save(ART/'overview.png')


if __name__=='__main__':
    DATA.mkdir(parents=True,exist_ok=True)
    ART.mkdir(parents=True,exist_ok=True)
    report=json.loads((ex.WORK/'generated/reports/blocks.json').read_text(encoding='utf8'))
    icon()
    for key,color in {'cut_sandstone':'d8c18a','campfire':'fa852c','ladder':'ac8752',
                      'brown_terracotta':'655348'}.items():
        axon.RGB[key]=ImageColor.getrgb('#'+color)
    models=[]
    for name in ('plains','desert','savanna'):
        a=site(name)
        (DATA/(name+'.nbt')).write_bytes(export(a,report))
        a.b={k:v for k,v in a.b.items() if v!='structure_void'}
        axon.render(a,20).save(ART/(name+'.png'))
        models.append(a)
    overview(models)
