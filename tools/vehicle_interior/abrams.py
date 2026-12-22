"""Static M1A2 SEP v2 interior study. Source model and gameplay files stay read-only."""
from pathlib import Path
from copy import deepcopy
import numpy as np
from PIL import Image
import json,math,re
import build as kit
from assemble import group,read,write,uid,embed,build,walk
import shape as sh
from shape import box,wire,line,spindle,joint,sides,button,handle
import surface as paint
from render import matrix,flip,corners,transform

ROOT=Path(__file__).resolve().parents[2]
ART=ROOT/'art/m1a2sepv2/interior'
ASSET=ROOT/'src/main/resources/assets/dragonrise_reforge'
MODEL=ASSET/'models/bedrock/vehicle/m1a2sepv2.geo.json'
JAVA=ROOT/'src/main/java/com/redabysslucia/dragonrise_reforge/client/renderer/entity/M1A2SEPV2Renderer.java'
TEMP=ROOT/'build/m1_cabin'
TEMP.mkdir(parents=True,exist_ok=True)
ART.mkdir(parents=True,exist_ok=True)
O=[0,0,0]
axe=[0,27,-15]
parts={}
custom={}
def add(zone,code,x,y,z,rot=0,scale=1,pose=None):
    parts.setdefault(zone,[]).append((code,[x,y,z],rot,scale,pose or {}))
def detail(name):
    sh.start('X'+str(len(custom)),'fit_'+name,name,'')
    custom[name]=sh.current

def driver():
    # Low, reclined seat and a raised toe board under the sloping glacis.
    detail('pilot_tub')
    box('footwell','rim',(0,10.14,-48.51),(24.8,1.1,22.02),top='deck')
    box('toe board','lip',(0,11.61,-63.12),(24.81,.84,8.56),(14,0,0),top='step')
    box('seat mat','ash',(0,10.8,-47.69),(13,.24,17.5),top='mat')
    box('front wall','iv',(0,16.43,-66.66),(24.8,8.38,.87),front='liner')
    box('lower console','rim',(0,14.21,-64.99),(9.84,3.33,2.75),front='vents')
    for s in sides:
        box('fuel cell casing','iv',(s*11.22,15.45,-51.48),(2.7,10.06,28.21),top='cover',side='liner')
        box('inner lip','rim',(s*10,19.88,-51.5),(.74,.93,28.2))
        box('service ledge','rim',(s*8.34,11.75,-48.18),(3.22,2.22,20.6),top='cover')
        box('loom','rubber',(s*6.63,12.11,-49.6),(.47,.47,18))
        for z in [-42,-52,-58]:
            box('band','steel',(s*6.61,12.07,z),(.61,.77,.55))
    detail('pilot_periscopes')
    box('headliner','iv',(0,21.9,-53.32),(21.15,.6,24.36),(-4,0,0),bottom='liner')
    box('hatch seal','iron',(0,21.82,-44.68),(13.9,.33,8.92),bottom='cover')
    box('inner hatch pad','rubber',(0,21.62,-44.68),(12.26,.35,7.44),bottom='mat')
    for s in sides:
        box('prism retainer','iv',(s*5.5,21.37,-52.56),(.88,.32,4.88))
    box('prism rail','rim',(0,21.41,-54.83),(20.1,.36,1.07))
    detail('pilot_seat')
    box('seat stop','rim',(0,11.5,-38.3),(12.8,1.45,1))
    for s in sides:
        box('slide','iron',(s*4.29,11.66,-46.77),(.92,1.52,13.82),top='cover')
        box('hinge','ash',(s*4.88,13.1,-44.6),(.52,2.09,2.3),side=('gun',6,6,'roundcap'))
        line('recliner','iron',(s*3.86,12.19,-44.62),(s*3.86,18.17,-37.68),.57)
        box('side bolster','boot',(s*4.24,13.36,-48.88),(.89,1.67,8.29))
    box('seat shell','iv',(0,12.53,-48.78),(9.54,.75,8.44))
    box('ribbed squab','rubber',(0,13.38,-48.95),(7.86,1.55,8.14),top=('rubber',17,15,'mat'))
    box('seat back','boot',(0,15.74,-42.02),(9.32,7.94,1.65),(44,0,0),back=('rubber',18,16,'mat'))
    box('head cushion','rubber',(0,19.35,-38.75),(8.68,2.35,1.92),(44,0,0),back='mat')
    wire('release','iron',.46,(4.66,13,-45),(5.48,13,-45),(5.48,14.26,-48.4))
    box('release knob','brick',(5.48,14.23,-48.82),(.72,.73,1.58))
    detail('pilot_instruments')
    box('steering housing','iv',(0,17.18,-58.96),(3.41,3.06,4.74),front='cover',top='cover')
    box('support','rim',(0,18.92,-60.68),(4.84,2.55,2.6))
    box('caution plate','gold',(0,17.98,-56.5),(2.63,.72,.24),front=('ink',9,3,'stripes'))
    box('crossbar','gun',(0,16.12,-56.4),(9.36,.95,1.16))
    for s in sides:
        x=s*4.52
        box('grip collar','ash',(x,16.15,-56.44),(1.29,1.94,1.39))
        box('throttle grip','boot',(x+s*1.18,16.38,-56.23),(2.06,.94,1.21),(0,s*-10,0),top='mat')
        button(x,16.64,-55.7,'red' if s>0 else 'steel',.37)
        button(x,15.83,-55.7,'gold',.27)
        box('brake','boot',(s*3.12,13.75,-62.6),(3.44,3.23,.62),(-28,0,0),front=('boot',7,8,'mat'))
        line('pedal support','iron',(s*3.12,12.23,-63.74),(s*3.12,13.6,-62.71),.53)
        box('panel rack','iv',(s*7.52,16.36,-63.64),(4.85,7.6,4.83),top='cover')
    add('pilot_instruments','D05',-5.64,15.42,-61.18,[-8,14,0],.64)
    add('pilot_instruments','D07',5.63,15.42,-61.16,[-8,-14,0],.76)
    add('pilot_instruments','E03',-9.86,12.97,-49.73,90,.59)
    add('pilot_instruments','E02',9.86,13.21,-49.12,-90,.72)
    add('pilot_instruments','E07',9.79,12.94,-43.93,-90,.63)
    add('pilot_instruments','E04',-9.87,14.02,-43.86,90,.63)
    for i in (-1,0,1):add('pilot_periscopes','D06',i*5.95,21.4,-53.53+abs(i)*1.1,-19*i,.64)

def basket():
    add('basket_floor','T01',0,27.57,-15,0,[.875,.85,.875])
    add('basket_floor','T02',0,9.71,-15,0,.982)
    add('basket_floor','T07',0,9.9,-15,0,.82)
    for i in range(8):
        a=22.5+i*45
        r=16.19
        add('basket_posts','T03',r*math.sin(math.radians(a)),9.74,-15+r*math.cos(math.radians(a)),a,[.94,1,.42])
        if i in (0,3,4,5):continue
        a=i*45
        add('basket_grilles','T04',15.04*math.sin(math.radians(a)),9.74,-15+15.04*math.cos(math.radians(a)),a,.99)
    for a in (135,225):
        add('basket_grilles','T04',15.04*math.sin(math.radians(a)),9.74,-15+15.04*math.cos(math.radians(a)),a,[.99,.49,.99])
    add('basket_grilles','T04',0,9.76,.13,0,.98)
    add('basket_grilles','T04',0,9.76,-30.15,180,.98)
    detail('basket_floor')
    for s in sides:
        box('foot rail','iron',(s*7.8,10.22,-15),(.56,.71,21.18))
        box('step','ash',(s*6.31,10.69,-20.12),(5.22,.71,6.68),top='step')
    box('drive plinth','iv',(0,12.89,-8.35),(4.58,5.78,4.55),front='vents',top='cover')
    spindle('rotary joint','iron',(0,16.58,-8.35),3.24,1.92)
    wire('commutator harness','boot',.6,(0,11.9,-15),(0,11.1,-11.85),(0,14,-9))
    detail('turret_lining')
    for s in sides:
        x=s*19.14
        box('sponson inner wall','iv',(x,34.48,-12.22),(1.05,12.51,32.49),side='liner')
        box('side return','rim',(s*17.85,28.09,-12.94),(3.8,.77,30.62),top='cover')
        box('coaming','rim',(s*18.78,40.38,-12.87),(1.65,.81,32.14),top='cover')
        box('aisle rim','iron',(s*15.83,27.79,-14.72),(.79,.54,15.41))
        box('front plate','iv',(s*12.96,34.18,-28.56),(11.38,12,1.09),front='cover')
        box('shelf','iv',(s*12,28.18,-26.31),(10.57,.83,4.28),top='cover')
        for z in (-18.11 if s<0 else -22.01,-3.66 if s<0 else .48):
            box('reinforcing strip','rim',(s*18.45,34.64,z),(.61,11.63,.89),side='cover')
        wire('wall loom','rubber',.51,(s*18.07,30.75,-27.83),(s*18.07,29.47,-23.12),
             (s*18.07,29.47,1.03),(s*18.07,32.76,2.89))
    # The forward bulkhead is divided at the gun yoke.
    box('front saddle','gun',(0,28.61,-29.24),(14.06,1.4,2.15),top='cover')
    detail('bustle_doors')
    box('bustle back','ash',(0,35,4.54),(37.43,13.88,.85),back='cover')
    box('door rail','iron',(0,40.93,3.89),(37.66,.83,1.09))
    box('sill','rim',(0,28.13,3.61),(37.66,1.14,2.31))
    for s in sides:
        x=s*9.29
        box('armoured door','iv',(x,34.52,3.84),(18.13,11.63,.86),back='cover',top='cover')
        box('raised panel','rim',(x,34.51,3.27),(14.01,8.97,.34),back='cover')
        box('inset','iv',(x,34.51,3.07),(13.35,8.31,.28),back='liner')
        box('handle strip','iron',(s*2.63,34.73,2.76),(.94,6.28,.6))
        box('grip','ash',(s*2.63,34.73,2.29),(.68,4.57,.84))
        box('instruction plate','iv',(s*6.39,36.63,2.86),(4.18,2.02,.24),back=('hi',12,7,'tag'))
        box('warning','gold',(s*6.39,35.12,2.86),(4.18,.71,.24),back=('ink',12,2,'stripes'))
    detail('bustle_bins')
    box('locker floor','rim',(0,32.73,10.57),(37.92,.94,11.39),top='deck')
    for x in (-12.37,0,12.37):
        add('bustle_bins','T09',x,33.33,15.88,180)
    for s in (-1,0,1):
        for j in (-1,0,1):
            x=s*12.37+j*3.86
            for y in (35.55,39.29):
                box('canister','drab',(x,y,7.58),(3.5,3.5,5.05),top=('sage',8,10,'round'))
            box('clamp','belt',(x,41,9.63),(3.61,.25,1.48))
    for z in (6.6,14.07):
        box('retainer','iron',(0,41.32,z),(37.77,.34,.87),top='cover')

def crew():
    # Right hand side in the front-facing cutaway. Gunner sits low and forward.
    detail('gunner')
    box('seat elevator','iv',(8.42,14.65,-18.24),(4.04,7.22,4.47),front='cover',side='vents')
    box('slide shoe','iron',(8.42,18.14,-18.24),(6.2,.67,5.65))
    add('gunner','A04',8.42,18.37,-18.24,0,.89)
    add('gunner','A05',7.24,11.34,-23.39,0,.71)
    box('console base','iv',(9.32,20.63,-25.66),(6.85,9.82,3.78),side='cover',front='liner')
    line('lower bracket','iron',(11.51,18.62,-21.09),(10.87,22.18,-24.75),.83)
    add('gunner','D10',9.39,17.47,-22.77,0,.81)
    box('sight mount','iv',(11.65,32.54,-27.46),(11.46,7.75,1.61),front='cover')
    add('gunner','D09',9.11,29.45,-26.83,0,.87)
    add('gunner','D07',14.59,30.28,-26.69,-12,.68)
    box('aux optics','iv',(6.83,32.87,-24.52),(1.82,2.94,4.64))
    spindle('day eyepiece','boot',(6.83,32.97,-21.73),1.72,1.71,axis='z',cap='lens')
    box('auxiliary pad','boot',(9.03,35.09,-22.11),(5.4,.68,2.98))
    add('gunner','E03',18.59,30.93,-18.07,-90,.66)
    detail('commander')
    box('seat platform','rim',(7.6,20.89,-7.58),(5.16,1.08,5.92),top='cover')
    line('rear seat bracket','iron',(6.71,11.14,-7.76),(6.71,20.35,-7.45),.98)
    line('rear seat bracket','iron',(11.39,13,-9.86),(9.94,20.42,-7.19),.98)
    add('commander','A04',7.6,21.43,-7.58,0,.85)
    box('foot tray','rim',(6.19,20.24,-11.41),(5.19,.59,3.67),top='step')
    line('foot tray stay','iron',(6.71,17.67,-7.45),(6.71,20.11,-11.38),.81)
    box('display rack','iv',(11.78,36.3,-14.1),(12.8,7.22,.73),front='cover',back='vents')
    box('right post','iron',(16.55,31.38,-14.1),(1.39,5.88,1.47))
    box('joint','rim',(17.45,30.09,-14.1),(2.54,.92,1.49))
    add('commander','D07',8.95,34.78,-13.65,0,.78)
    add('commander','D08',15.19,33.47,-13.62,-12,.61)
    box('controller socket','iv',(12.73,29.62,-7.92),(3.11,3.98,3.47),side='cover',top='cover')
    box('controller strut','rim',(11.14,27.93,-7.97),(4.68,.69,2.24))
    box('arm pad','boot',(12.81,31.51,-5.92),(3.4,1.09,4.63))
    line('controller','boot',(12.95,31.28,-8.66),(12.61,34.6,-9.1),.92)
    box('thumb stick','rubber',(12.62,34.68,-8.92),(1.58,1.23,1.67))
    button(12.63,34.83,-8.09,'brick')
    add('commander','E02',18.54,31.27,-3.09,-90,.83)
    add('commander','E12',18.19,37.62,-4.6,-90,.67)
    detail('loader')
    # Compact folding seat leaves a clear bay between the rack and the gun.
    box('seat rail','iron',(-13.3,20.42,-11.4),(1,7.91,5.46),side='cover')
    add('loader','A02',-12.95,13.38,-11.36,90,.78)
    add('loader','E01',-18.54,30.67,-22.93,90,.84)
    add('loader','E07',-18.39,29.72,-15.35,90,.84)
    add('loader','E08',-18.39,31.86,-7.51,90,.84)
    add('loader','E02',-18.43,30.62,-.87,90,.74)
    add('loader','E04',-11.53,35.11,-28,0,.82)
    add('loader','E03',-10.38,28.58,-27.98,0,.69)
    add('loader','E14',-18.36,38.05,-8.54,90,.87)
    box('stowage support','iv',(-11.42,21.16,-21.82),(2.16,8.62,7.39),front='cover')
    add('loader','E10',-10.49,19.82,-21.83,90,.69)
    box('loader step','gun',(-8.48,13.88,-13.16),(8.17,.77,11.81),top='deck')
    for z in (-10.8,-16.69):box('stanchion','iron',(-10.12,12.05,z),(1.29,4,1.29))
    detail('overhead')
    box('overhead lining','rim',(0,41.18,-12.72),(37.45,.83,32.18),bottom='liner')
    box('roof beam','iv',(0,40.63,-15.7),(30.32,.46,.95),bottom='cover')
    for x in (-10.08,10.08):
        box('hatch surround','iv',(x,40.67,-8.46),(11.92,.43,11.21),bottom=('iv',22,22,'roundcap'))
        box('hatch cushion','rubber',(x,40.36,-8.46),(8.98,.43,7.91),bottom='mat')
        box('pad rail','iv',(x,40.19,-12.41),(9.24,.48,.59),bottom='cover')
        wire('overhead cable','ash',.37,(x,40.55,-28),(x,40.55,-20.62),(x*.65,40.55,-16.41))
    for s in sides:
        add('overhead','E06',s*15.2,40.18,-20.35,90,.73)
        box('ceiling rail','rim',(s*15.8,40.59,-17.52),(1.35,.75,19.51))
        box('pad','boot',(s*11.72,40.64,-2.3),(7.72,.72,1.39))
    # Short rear guard with a recessed sliding face and a separate spent-case basket.
    detail('breech')
    box('gun sleeve','gun',(0,35.19,-26.65),(5.37,5.34,5.1),side='cover')
    box('collar','iron',(0,35.19,-24.81),(6.58,6.48,1.25),top='cover')
    box('rear housing','sage',(0,34.99,-21.44),(7.84,7.27,5.68),top='cover',side='cover')
    box('rear face','gun',(0,35.02,-18.38),(5.49,5.43,.7),front='cover')
    box('block','iron',(0,34.96,-17.95),(4.19,4.66,.4),front=('iron',11,13,'inset'))
    spindle('centre cap','ash',(0,35.16,-17.67),1.95,.31,axis='z',cap='lid')
    for s in sides:
        x=s*3.16
        box('cheek','sage',(x,34.99,-17.74),(1.42,7.26,2.16),side='cover')
        box('side guard','iv',(s*4.06,33.11,-19.31),(.63,4.73,13.95),side='cover')
        box('edge pad','boot',(s*4.07,35.57,-19.31),(.74,.62,14.17))
        box('return','iron',(s*2.88,31.49,-15.61),(1.14,.65,6.39),top='cover')
        wire('catcher rail','rim',.43,(s*2.84,31.64,-13.14),(s*2.84,28.47,-11.78),(s*2.84,27.94,-8.41))
    box('upper casting','sage',(0,38.13,-17.71),(4.92,1.02,2.2),top='cover')
    box('caution','gold',(0,38.1,-16.51),(3.65,.65,.23),front=('ink',11,2,'stripes'))
    box('lower plate','iron',(0,31.73,-17.89),(4.88,.84,1.6))
    handle((0,33.27,-17.64),2.11,.64,.34,'ash')
    box('release','brick',(-3.14,36.11,-16.42),(.66,1.47,.72),(0,0,-12))
    box('tag','paper',(3.12,33.77,-16.59),(1,1.58,.19),front=('paper',5,7,'tag'))
    box('catch bag','drab',(0,27.62,-10.22),(5.7,2.62,5.43),front='bag',side='bag')
    box('open top','boot',(0,28.96,-10.19),(5,.18,4.77))
    wire('overbar','iron',.37,(-2.86,28.66,-7.65),(0,28.66,-7.65),(2.86,28.66,-7.65))

def stretch(obj,center,s):
    def adjust(pos):return np.round(center+(np.array(pos)-center)*s,6).tolist()
    obj['origin']=adjust(obj['origin'])
    for attr in ('from','to'):
        if attr in obj:obj[attr]=adjust(obj[attr])
    if obj.get('vertices'):
        obj['vertices']={k:np.round(np.array(p)*s,6).tolist() for k,p in obj['vertices'].items()}

def offsetuv(e,x,y):
    for f in e['faces'].values():
        uv=f['uv']
        if isinstance(uv,dict):f['uv']={k:[u+x,v+y] for k,(u,v) in uv.items()}
        else:f['uv']=[uv[0]+x,uv[1]+y,uv[2]+x,uv[3]+y]

def cabin():
    driver()
    basket()
    crew()
    rects=paint.pack(TEMP/'liners.png')
    sections=[dict(group=name,items=[[code,p,r,j] for code,p,r,s,j in parts.get(name,[])])
              for name in dict.fromkeys(list(custom)+list(parts))]
    bb=build(sections,'m1a2_cabin')
    nodes={g['uuid']:g for g in bb['groups']}
    items={e['uuid']:e for e in bb['elements']}
    def scale_tree(node,ctr,s):
        if isinstance(node,str): stretch(items[node],ctr,s);return
        stretch(nodes[node['uuid']],ctr,s)
        for elem in node['children']:scale_tree(elem,ctr,s)
    for branch in bb['outliner']:
        zone=nodes[branch['uuid']]['name']
        for child,spec in zip(branch['children'],parts.get(zone,[])):
            scale_tree(child,np.array(spec[1]),spec[3])
        if zone in custom:
            part=deepcopy(custom[zone])
            part.update(code='S00')
            piece=kit.single(part,rects)
            assert len(piece['groups'])==1
            branch['children'].extend(piece['outliner'][0]['children'])
            for e in piece['elements']:offsetuv(e,512,0)
            bb['elements'].extend(piece['elements'])
        center=([0,11,-48] if zone.startswith('pilot') else
                [0,35.375,-33.09375] if zone=='breech' else axe)
        nodes[branch['uuid']]['origin']=center
        branch['isOpen']=nodes[branch['uuid']]['isOpen']=False
    atlas=Image.new('RGBA',(1024,512))
    atlas.paste(Image.open(kit.ROOT/'interior.png'))
    atlas.paste(Image.open(TEMP/'liners.png'),(512,0))
    atlas.save(ART/'cabin.png')
    bb['textures']=[embed((ART/'cabin.png').read_bytes(),'cabin.png',1024,512)]
    bb['resolution']['width']=1024
    bb['visible_box']=[13,8,2]
    write(ART/'cabin.bbmodel',bb)
    # The library exporter uses a square 512px UV grid. Adjust the normalized U channel only.
    doc=kit.geo(bb)
    geom=doc['minecraft:geometry'][0]
    geom['description']['texture_width']=atlas.width
    for bone in geom['bones']:
        for p in bone.get('poly_mesh',{}).get('uvs',[]):p[0]*=512/atlas.width
    write(ART/'cabin.geo.json',doc)
    return bb,atlas

# All cutting is local to a duplicate. Preserve the face scale on cut slabs.
def raw_cube(c):
    a=np.array(c['origin'])*flip-c['size']*np.array([1,0,0])
    b=a+c['size']
    faces={}
    for side in ('north','east','south','west','up','down'):
        f=c['uv'].get(side)
        if not f:
            faces[side]=dict(uv=[0,0,0,0],texture=None)
            continue
        u,v=f['uv']
        U,V=u+f['uv_size'][0],v+f['uv_size'][1]
        if side in ('up','down'):u,v,U,V=U,V,u,v
        faces[side]=dict(uv=[u,v,U,V],texture=0)
        if f.get('uv_rotation'):faces[side]['rotation']=f['uv_rotation']
    return dict(type='cube',box_uv=False,origin=(np.array(c.get('pivot',[0,0,0]))*flip).tolist(),
        rotation=(np.array(c.get('rotation',O))*[-1,-1,1]).tolist(),faces=faces,
        inflate=c.get('inflate',0),visibility=True,export=True,autouv=0,color=7,
        **{'from':a.round(6).tolist(),'to':b.round(6).tolist()})

def section(e,axis,lo=-999,hi=999):
    q=deepcopy(e)
    f,t=e['from'][axis],e['to'][axis]
    lo=max(lo,f);hi=min(hi,t)
    if lo+.01>hi:return
    if lo==f and hi==t:return q
    q['from'][axis]=lo;q['to'][axis]=hi
    r=(lo-f)/(t-f);s=(hi-f)/(t-f)
    directions={'south':(1,-2),'north':(-1,-2),'east':(-3,-2),
        'west':(3,-2),'up':(1,3),'down':(1,-3)}
    for k,face in q['faces'].items():
        for j,coord in enumerate(directions[k]):
            if abs(coord)!=axis+1:continue
            uv=face['uv']
            u,U=uv[j],uv[j+2]
            m,n=(r,s) if coord>0 else (1-s,1-r)
            uv[j],uv[j+2]=round(u+(U-u)*m,5),round(u+(U-u)*n,5)
    return q

def carve(i,j,e):
    # Keep the lower glacis and the original outside skins as short returns.
    def edges(x):
        return [section(e,0,hi=-x),section(e,0,lo=x)]
    if i==6:
        if j==0:
            return edges(12.72)+[section(section(e,0,-12.72,12.72),1,hi=8.72)]
        if j==20:
            q=section(e,0,-18.89,18.89)
            return edges(18.89)+[section(q,1,hi=7.38),section(section(q,1,7.38),2,5.5)]
        if j in (5,7,8):return []
        if j==3:return edges(18.92)+[section(section(e,0,-18.92,18.92),2,4.08)]
        if j==4:return edges(18.93)+[section(section(e,0,-18.93,18.93),2,hi=-34.15)]
        if j in (6,10):return edges(18.93)
        if j==26:
            core=section(e,0,-12.71,12.71)
            return edges(12.71)+[section(core,2,hi=-66.85),('pilot_roof',section(core,2,lo=-66.85))]
        if j in (27,28,29,30):return [('pilot_roof',e)]
    if i==7:
        if j in (0,5,7):return edges(12.69)
        if j==1:
            return edges(18.94)+[section(section(e,0,-18.94,18.94),2,5.42)]
    if i==8:
        if j in (4,5,7,8):return [('turret_roof',e)]
        if j==3:return [section(section(e,2,lo=8.72),1,hi=27.03)]
        if j==9:
            center=section(e,0,-19.61,19.61)
            return edges(19.61)+[section(center,2,16.39),
                   ('turret_roof',section(section(center,2,hi=16.39),1,42.37))]
    if i==10:
        if 17<=j<=22:return [('turret_roof',section(e,1,40.84))]
        if 23<=j<=28:return [('turret_roof',e)]
    if i==13 and j==9:return edges(19.59)
    if i==17 and j==0:return [section(e,2,hi=-29.63)]
    return [e]

def track_curves():
    src=JAVA.read_text(encoding='utf-8-sig')
    out=[]
    for k in ('MOVE_Y','MOVE_Z','ROT_X'):
        f=re.search(r'float\[\] '+k+r' = \{([^}]+)',src)[1]
        out.append([float(s.strip().rstrip('f')) for s in f.split(',')])
    return out

def outer(bb,atlas):
    bs=read(MODEL)['minecraft:geometry'][0]['bones']
    hull=kit.blank('M1A2_SEPv2')
    hull.update(visible_box=[21,9,3.5],resolution=dict(width=1024,height=1536))
    texture=Image.new('RGBA',(1024,1536))
    texture.paste(Image.open(ASSET/'textures/entity/m1a2sepv2green.png'),(0,0))
    texture.paste(atlas,(0,1024))
    texture.save(ART/'M1A2_SEPv2.png')
    hull['textures']=[embed((ART/'M1A2_SEPv2.png').read_bytes(),'M1A2_SEPv2.png',1024,1536)]
    anchor={None:hull['outliner']}
    def node(name,parent,origin,rot=O):
        anchor[name]=group(hull,anchor[parent],name,origin,rot,color=7)
    tracks=track_curves()
    for i,b in enumerate(bs):
        n=b['name']
        if n in ('Obb','move_tusk','move_tuskbody','trackMovR0') or b.get('parent') not in anchor:continue
        pivot=(np.array(b['pivot'])*flip).tolist()
        rot=(np.array(b.get('rotation',O))*[-1,-1,1]).tolist()
        node(n,b.get('parent'),pivot,rot)
        if n=='turret':node('turret_roof',n,axe)
        if n=='main':node('pilot_roof',n,[0,23,-47])
        for j,c in enumerate(b.get('cubes',[])):
            e=raw_cube(c)
            if n.startswith('trackRot'):
                index=int(n[9:])
                dy,dz,angle=[float(np.interp((index-1)*200/56,np.arange(len(u)),u)) for u in tracks]
                for key in ('from','to','origin'):
                    e[key]=np.round(np.array(e[key])+[0,dy,dz],6).tolist()
                e['rotation'][0]=round(e['rotation'][0]-angle,5)
            for f,entry in enumerate(carve(i,j,e)):
                if not entry:continue
                target,q=entry if isinstance(entry,tuple) else (n,entry)
                if not q:continue
                q.update(name=f'plate_{i}_{j}_{f}',uuid=uid(f'M1v2/{i}/{j}/{f}'))
                anchor[target].append(q['uuid'])
                hull['elements'].append(q)
    groups={g['uuid']:g for g in bb['groups']}
    for branch in bb['outliner']:
        n=groups[branch['uuid']]['name']
        parent='main' if n.startswith('pilot_') else '1' if n=='breech' else 'turret'
        anchor[parent].append(branch)
    for e in bb['elements']:offsetuv(e,0,1024)
    hull['elements'].extend(bb['elements'])
    hull['groups'].extend(bb['groups'])
    write(ART/'M1A2_SEPv2.bbmodel',hull)
    # A second editing state with the roof and stations hidden, not deleted.
    hidden={'pilot_roof','turret_roof','top','passengerWeaponStation','passengerWeaponStation1','overhead','pilot_periscopes'}
    for g in hull['groups']:
        if g['name'] in hidden:g['visibility']=False
        if g['name']=='turret':g['rotation']=[0,-68,0]
    # Save the hidden state on leaves too, for editors restoring individual visibility.
    groups={g['uuid']:g for g in hull['groups']}
    elems={e['uuid']:e for e in hull['elements']}
    def mask(n,covered=False):
        if isinstance(n,str):
            if covered:elems[n]['visibility']=False
            return
        g=groups[n['uuid']]
        if covered:g['visibility']=False
        for child in n['children']:mask(child,not g['visibility'])
    for branch in hull['outliner']:mask(branch)
    hull['name']='M1A2_cutaway'
    write(ART/'M1A2_cutaway.bbmodel',hull)

if __name__=='__main__':outer(*cabin())
