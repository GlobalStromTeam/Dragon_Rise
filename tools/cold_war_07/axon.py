"""Orthographic block renderer for the printed sheets. No game textures required."""
from math import cos,sin,radians,floor
from functools import lru_cache
from PIL import Image,ImageDraw,ImageColor
from structures import *
from pathlib import Path

COL={
C:'acafa5',P:'858d89',A:'949894',S:'c9cbc3',D:'444d51',G:'505658',T:'526266',
K:'2a3031',O:'646e50',M:'454f37',B:'6b5246',Y:'f7b636',R:'bf4737',W:'ebe9db',
GL:'709ba2',L:'fff8cf',BAR:'7d8989',GR:'74824e',F:'584335',PL:'ab8253',CU:'559285',LO:'594734',
SL:'c9cbc3',SH:'959e9a',DS:'444d51','stone':'838782','stripped_spruce_wood':'906d4a',
'stripped_spruce_log':'98724c','spruce_leaves':'425c43','dirt':'795e47','coarse_dirt':'917152',
'dirt_path':'b99a62','gravel':'9d998f','cut_copper':'ac6949','waxed_exposed_copper':'9e725b',
'barrel':'ab8050','target':'e6debe','mud_bricks':'977859','mud_brick_slab':'977859',
'bricks':'a06049','iron_trapdoor':'a5b1ad','lantern':'ffbd54','chain':'424d52',
'redstone_block':'e53928','lightning_rod':'c88160','dark_oak_log':'473a2d','observer':'676d6d',
'note_block':'926446','blast_furnace':'595e5c','cyan_carpet':'347b84','white_carpet':'e2e3dc',
'yellow_carpet':'ffc741','green_carpet':'526236','spruce_slab':'9e764f','spruce_stairs':'9e764f',
'dark_oak_stairs':'503d2a','black_concrete':'222833','polished_blackstone_stairs':'2e3035',
'polished_andesite_stairs':'939b98','grass':'798a4a','fern':'647c4c','moss_block':'687c47'}
COL.update(blue_terracotta='53567e',blue_concrete='344c8a',red_terracotta='9e4b36',
           white_terracotta='dbbfab',deepslate_bricks='474b50',polished_deepslate='48484d',
           dark_oak_planks='564435',birch_planks='d5be8a',red_carpet='a63225',
           polished_deepslate_slab='4b4c50',rail='8d8270',yellow_terracotta='bb8025',
           smooth_sandstone='dccc9e',light_gray_terracotta='897970',dark_oak_slab='594130',
           gray_terracotta='514846',brick_slab='9e5c48',stone_bricks='858883',red_wool='b7352d')
COL.update(sand='d7bd84',sandstone='ccb37c',sandstone_slab='d8bc82',dead_bush='8c5c34',
           jungle_leaves='637b47',jungle_log='876447',water='418c99',
           light_gray_stained_glass='64818a',orange_terracotta='b36135',terracotta='a77658',
           sandstone_stairs='d4b77d',polished_diorite='c2c1b9',stone_slab='858983',
           dark_prismarine='345657',cyan_stained_glass='498393',copper_block='bf714e',
           polished_blackstone_slab='36393b',white_stained_glass='c9d6d2')
RGB={k:ImageColor.getrgb('#'+v) for k,v in COL.items()}
FINE=[BAR,F,'chain','lantern','lightning_rod','grass','fern','iron_trapdoor','dead_bush']
@lru_cache(None)
def key(m):
    return state(m)
def solid(m):
    return m not in FINE and m!=AIR and not m.endswith(('_slab','_carpet','_stairs'))
def tint(c,f):
    return tuple(max(0,min(255,round(v*f))) for v in c)
def add(a,b):
    return tuple(i+j for i,j in zip(a,b))

def volumes(m,p):
    if m=='dead_bush':
        return [(.45,0,.45,.55,.64,.55),(.19,.25,.42,.81,.36,.52),(.18,.32,.4,.29,.58,.52),
                (.7,.32,.4,.81,.53,.52),(.42,.32,.24,.54,.42,.73),(.43,.34,.66,.55,.7,.78)]
    if m.endswith('_slab'):
        t=.5 if p.get('type')=='top' else 0
        return [(0,t,0,1,t+.5,1)]
    if m.endswith('_carpet') or m=='iron_trapdoor': return [(0,0,0,1,.12,1)]
    if m.endswith('_stairs'):
        dz=.5 if p.get('facing')=='south' else 0
        return [(0,0,0,1,.5,1),(0,.5,dz,1,1,dz+.5)]
    if m in (BAR,F):
        r=.105 if m==BAR else .145
        vs=[(.5-r,0,.5-r,.5+r,1,.5+r)]
        for n,(u,v) in DIR.items():
            if p.get(n)!='true': continue
            for h in (.28,.81):
                vs.append((.5+min(0,.5*u)-r*abs(v),h,.5+min(0,.5*v)-r*abs(u),
                        .5+max(0,.5*u)+r*abs(v),h+.13,.5+max(0,.5*v)+r*abs(u)))
        return vs
    if m in ('chain','lightning_rod'):
        if p.get('axis')=='x': return [(0,.405,.405,1,.595,.595)]
        if p.get('axis')=='z': return [(.405,.405,0,.595,.595,1)]
        return [(.405,0,.405,.595,1,.595)]
    if m=='lantern': return [(.25,0,.25,.75,.63,.75),(.38,.63,.38,.62,.84,.62)]
    if m in ('grass','fern'): return [(.25,0,.3,.43,.45,.7),(.54,0,.53,.8,.33,.72)]
    return [(0,0,0,1,1,1)]

def render(a,scale=49):
    height=a.h
    desert=a.num.startswith('D')
    ang,pitch={'H01':(32,25),'B02':(32,30),'R03':(-30,39),'W04':(-31,26),
               'N05':(28,35),'S01':(33,24),'S02':(-34,29),'S03':(34,35),
               'S04':(32,32),'S05':(31,28),'X01':(32,26),
               'S06':(28,22),'N06':(-31,24),'S07':(32,31),'N07':(-33,30),
               'S08':(31,25),'N08':(31,27),'S09':(-32,27),'N09':(-31,28),
               'D01':(31,23),'D02':(-33,30),'D03':(36,37),'D04':(-30,29),
               'D05':(34,34),'D06':(30,24),'D07':(-30,31),'D08':(29,30),'D09':(32,24)}.get(a.num,getattr(a,'view',(32,30)))
    flip=ang<0
    co,si=cos(radians(abs(ang))),sin(radians(abs(ang)))
    sp,cp=sin(radians(pitch)),cos(radians(pitch))
    def proj(x,y,z):
        return (int((co*x+si*(a.d-z)+1)*scale),int((sp*(si*x+co*z)+cp*(height-y)+1)*scale))
    size=(int((co*a.w+si*a.d+2)*scale),int((sp*(si*a.w+co*a.d)+cp*a.h+2)*scale))
    img=Image.new('RGBA',size)
    dr=ImageDraw.Draw(img)
    rng=Random(271)
    blocks={(a.w-1-x if flip else x,y,z):key(m) for (x,y,z),m in a.b.items()}
    occupied={q for q,(m,_) in blocks.items() if solid(m)}
    def occluded(x,y,z):
        for n in range(1,37):
            if (floor(x-.48*n),floor(y+.76*n),floor(z+.31*n)) in occupied: return True
        return False
    def face(origin,e1,e2,m,normal,shade,occl,coords,unit,props):
        x,y,z=origin
        u,v=proj(x,y,z)
        ax,ay=proj(*add(origin,e1))
        bx,by=proj(*add(origin,e2))
        ax-=u
        ay-=v
        bx-=u
        by-=v
        def pt(i,j): return (u+round(ax*i+bx*j),v+round(ay*i+by*j))
        def rect(i,j,k,l,color):
            dr.polygon((pt(i,j),pt(k,j),pt(k,l),pt(i,l)),color)
        top=normal==1
        base=RGB[m]
        if not top and m==GR: base=RGB['dirt']
        if m==L: shade=1.08
        if m in [GL,'light_gray_stained_glass','cyan_stained_glass']: shade=max(.75,shade)
        col=tint(base,shade)
        rect(0,0,1,1,col)
        if not unit: return
        if m in [GL,'light_gray_stained_glass','cyan_stained_glass']:
            rect(.04,.05,.96,.95,tint(col,.88))
            rect(.09,.21,.9,.87,tint(col,1.09))
            rect(.08,.17,.22,.7,tint(col,1.29))
            rect(.22,.17,.39,.34,tint(col,1.18))
        elif desert and m in (C,S,P,A,'stone','polished_diorite'):
            # Short formwork streaks and paired tie holes on vertical pours.
            for _ in range(5):
                i,j=rng.randrange(12)/16,rng.randrange(15)/16
                rect(i,j,i+.1875,j+.0625,tint(col,rng.uniform(.92,1.04)))
            if not top and m in (C,P):
                for i in (.18,.75):
                    rect(i,.33,i+.058,.39,tint(col,.69))
                    rect(i,.39,i+.058,.425,tint(col,1.12))
        elif m in ('sand','sandstone','sandstone_slab'):
            for _ in range(6):
                i,j=rng.randrange(12)/16,rng.randrange(15)/16
                rect(i,j,i+.19,j+.065,tint(col,rng.uniform(.94,1.06)))
        elif m=='target':
            for n,cc in [(.12,R),(.26,W),(.39,R)]: rect(n,n,1-n,1-n,tint(RGB[cc],shade))
        elif m=='barrel':
            rect(.07,.07,.93,.93,tint(col,.74))
            rect(.12,.12,.88,.88,col)
            for i in (.32,.63): rect(i,.11,i+.04,.89,tint(col,.72))
            if (props['facing']=='up')!=top:
                for j in (.15,.74): rect(0,j,1,j+.11,tint(RGB[T],shade))
            else: rect(.42,.12,.6,.24,tint(RGB[D],shade))
        elif m in ('bricks','mud_bricks',D,DS,PL,'spruce_slab'):
            for j in range(3):
                rect(0,j/3,1,j/3+.045,tint(col,.73 if m!='bricks' else 1.24))
                if m not in (PL,'spruce_slab'):
                    i=.25+.5*(j%2)
                    rect(i,j/3,i+.045,(j+1)/3,tint(col,.75 if m!='bricks' else 1.21))
        elif m in [LO,'dark_oak_log','stripped_spruce_log']:
            for i in (.18,.4,.83): rect(i,0,i+.075,1,tint(col,.8))
        elif m==L:
            rect(.1,.1,.9,.9,(255,255,232))
        elif m in ['observer','blast_furnace'] and not top:
            rect(.15,.2,.85,.8,tint(col,.45))
            for j in (.3,.51,.7): rect(.14,j,.85,j+.05,tint(col,1.24))
        else:
            organic=m in [GR,'spruce_leaves','gravel','dirt','coarse_dirt','dirt_path','moss_block','stone',A]
            if m==GR and not top: rect(0,0,1,.23,tint(RGB[GR],shade))
            for _ in range(8 if organic else 2):
                i,j=rng.randint(0,13)/16,rng.randint(0,14)/16
                rect(i,j,min(1,i+rng.randint(1,4)/16),j+.08,tint(col,rng.uniform(.84,1.16) if organic else rng.uniform(.93,1.06)))
        if m not in (GR,'dirt','spruce_leaves','gravel','dirt_path','moss_block','sand','sandstone','sandstone_slab'):
            rect(0,.96,1,1,tint(col,.84))
            rect(.97,.03,1,.96,tint(col,.89))
            rect(.045,.01,rng.choice([.28,.6,.86]),.047,tint(col,1.18))
        if not occl: return
        for i,(d1,d2) in enumerate(occl):
            near=add(coords,add(d1,d2))
            if near not in occupied: continue
            for thick,br in [(.15,.90),(.065,.72)]:
                rect(*[(0,0,thick,1),(1-thick,0,1,1),(0,0,1,thick),(0,1-thick,1,1)][i],tint(col,br))
    X,Y1,Z=(1,0,0),(0,1,0),(0,0,1)
    neg=lambda v:tuple(-i for i in v)
    for pos in sorted(blocks,key=lambda t:sum(t)):
        x,y,z=pos
        m,props=blocks[pos]
        if flip and m in (F,BAR): props=dict(props,east=props['west'],west=props['east'])
        near=[add(pos,n) in occupied for n in [X,Y1,Z]]
        if all(near) and solid(m): continue
        tone=rng.uniform(.965,1.045) if m not in [GR,'spruce_leaves'] else rng.uniform(.88,1.12)
        for l,k,q,r,t,w in volumes(m,props):
            unit=r-l==1 and w-q==1
            faces=[
                ((r,t,q),(0,0,w-q),(0,k-t,0),X,Z,neg(Y1),.69,r==1),
                ((l,t,q),(r-l,0,0),(0,0,w-q),Y1,X,Z,1.17,t==1),
                ((l,t,w),(r-l,0,0),(0,k-t,0),Z,X,neg(Y1),.94,w==1)]
            for j,(o,eu,ev,n,du,dv,f,boundary) in enumerate(faces):
                if near[j] and boundary: continue
                start=add(pos,o)
                mid=tuple(start[i]+.5*(eu[i]+ev[i])+.07*n[i] for i in range(3))
                sh=.72 if j!=0 and occluded(*mid) else 1
                ao=[(n,neg(du)),(n,du),(n,neg(dv)),(n,dv)] if unit else []
                face(start,eu,ev,m,j,tone*f*sh,ao,pos,unit,props)
    if flip: img=img.transpose(Image.Transpose.FLIP_LEFT_RIGHT)
    return img.crop(img.getbbox())

if __name__=='__main__':
    import sys
    path=Path('build/cw_atlas')
    for a in sites():
        if len(sys.argv)>1 and a.num not in sys.argv: continue
        img=render(a)
        img.save(path/(a.num+'.png'))
        img.thumbnail((1000,780),Image.Resampling.LANCZOS)
        test=Image.new('RGB',img.size,'#19354a')
        test.paste(img,(0,0),img)
        test.save(path/(a.num+'_small.png'))
        print(a.num,img.size)
