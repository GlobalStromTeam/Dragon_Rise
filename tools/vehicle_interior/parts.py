"""DR crew compartment hardware. A seat faces -Z, a wall appliance faces +Z."""
from shape import start, joint, sides, box, line, wire, spindle, octagon, handle, button, parts

start('A01','driver','驾驶员滑轨座椅','地板中心',-148)
for s in sides:
    box('slide shoe','ash',(s*3,.42,0),(1.15,.84,9.8),top='cover')
    box('runner','iron',(s*3,1,0),(.72,.52,9))
    line('suspension','rim',(s*3,1.18,-3),(s*3,4.7,3),.64)
    line('suspension','iron',(s*2.32,1.18,3),(s*2.32,4.7,-3),.6)
    box('side cheek','gun',(s*4.32,5.64,.5),(.68,2.6,7),side='cover')
    box('armrest post','iron',(s*4.76,8.35,2.35),(.55,4.8,.86))
    box('elbow pad','rubber',(s*4.76,10.65,.1),(1.32,.96,5.8))
    spindle('adjuster','boot',(s*4.85,5.6,3),1.46,.58,axis='x')
    box('headrest pin','steel',(s*1.65,16,5.38),(.44,3,.44))
box('seat frame','ash',(0,4.85,0),(8.72,.9,8.7))
spindle('seat bolster','pad',(0,6,0),(8.35,8.85),1.6,cut=1,cap='cushion')
box('back shell','gun',(0,11.18,4.88),(8.36,10.5,.78),(9,0,0),front='cover')
for y,z,h in [(8.63,3.38,3.75),(13.24,4.1,5.25)]:
    box('lumbar cushion','pad',(0,y,z),(7.93,h,1.55),(9,0,0),back=('pad',16,11,'pilot_high') if y>10 else ('pad',16,8,'pilot_low'))
box('head restraint','rubber',(0,18,5.15),(6.64,3.17,2.32),(6,0,0),back='cushion')

start('A02','jumpseat','悬挂式折叠座椅','墙面下沿 · 座板绕 X 收起 −80°')
joint('pan',(0,5.65,4.25))
for s in sides:
    x=s*3.58
    box('wall rail','rim',(x,10,.36),(.88,17,.72),front='cover')
    box('carrier','iv',(x,9.55,1.01),(.68,13.5,.71))
    line('suspension fork','iv',(x,2,.72),(x,5.48,4.48),.76)
    spindle('hinge','iron',(s*4.14,5.65,4.25),1.55,.6,axis='x')

    box('perforated support','hi',(s*3.7,5.54,7.11),(.58,1.18,6.22),j='pan')
    box('anti impact standoff','rim',(s*1.6,17.36,1.03),(.52,3,.68))
box('shell','iv',(0,11.44,1.07),(7.65,10.1,.83),back='cover')
spindle('back pad','pad',(0,11.7,1.99),(7.47,9.5),1.22,axis='z',cap=('pad',16,20,'harness'),cut=.95)
spindle('head pad','boot',(0,18.44,1.43),(6,3.2),1.94,axis='z',cut=.58)

box('cross shaft','gun',(0,5.65,4.25),(8.28,.84,.84))
box('punched seat pan','iv',(0,5.36,7.28),(7,.62,6.34),bottom=('iv',12,12,'slit'),j='pan')
box('lip','iv',(0,5.57,10.28),(7.93,.98,.64),j='pan')
spindle('seat pad','pad',(0,6.13,7.23),(7.02,5.98),1.05,cut=.62,j='pan',cap='cushion')

start('A03','bench','双人长凳','墙脚中心 · 宽 24')
for x in (-10,0,10):
    box('wall stay','iv',(x,7,.39),(.79,13,.78))
    line('angled brace','rim',(x,1,.45),(x,5.15,8),.68)
    box('support','iron',(x,5,4.64),(.81,.68,9))
box('front rail','iv',(0,5.32,8.72),(24,1.05,1))
for s in sides:
    spindle('bench cushion','bag',(s*6,6.15,5),(11.94,8.55),1.56,cut=.66,cap='cushion')
    box('backrest','drab',(s*6,11.76,1.65),(11.94,6,1.54),(-3,0,0),front=('drab',24,12,'diagonal' if s<0 else 'diagonal_r'))

start('A04','perch','炮塔乘员座椅','底座中心',-150)
spindle('base flange','iron',(0,.42,0),5.26,.84,cap='cover')
spindle('post','ash',(0,2.2,0),2.34,3.12)
spindle('collar','rim',(0,3.8,0),3.16,.8)
box('pan','iv',(0,4.6,.22),(7.36,1,6.76))
spindle('bucket pad','rubber',(0,5.72,.07),(7.64,7.2),1.42,cut=1,cap='cushion')
for s in sides:
    line('back stay','iron',(s*2.6,4.46,3),(s*2.6,12,4.22),.54)
box('back','iv',(0,11.32,4.04),(7.26,4.64,.82),(9,0,0),front='cover')
box('short pad','pad',(0,11.32,3.25),(7.04,4.22,1.06),(9,0,0),back='cushion')
line('lock','ash',(1,3,0),(4.3,3.6,-.5),.43)
box('grip','boot',(4.35,3.6,-.5),(1.64,.7,.7))

start('A05','footrest','折边脚踏板','地板中心')
for s in sides:
    box('tread leg','iron',(s*3.6,.94,0),(.6,1.88,4.62))
box('tread','rim',(0,1.94,0),(8.64,.62,5.2),top='step')
box('nosing','gun',(0,2.34,2.33),(8.62,.58,.46))

start('A06','rail','悬挂扶手与拉环','顶面中心 · 向下')
for s in sides:
    box('roof flange','iv',(s*4.87,-.25,0),(1.5,.5,1.68))
    box('post','iron',(s*4.87,-1.12,0),(.64,1.52,.64))
    line('hand loop','web',(s*.8,-2,0),(s*2.24,-5.41,0),.48)
    box('keeper','tan',(s*.9,-2.39,0),(.78,.8,.78),(0,0,s*20))
box('grab bar','iron',(0,-1.92,0),(10.45,.63,.63))
box('padded grip','boot',(0,-5.4,0),(4.8,.84,.84))

start('D01','wheel','方向盘与转向柱','地板中心')
box('base','rim',(0,1,0),(3.72,2,2.1),top='cover')
line('column','gun',(0,1,0),(0,9.5,3.4),1.55)
joint('tilt',(0,9.6,3.44),(-32,0,0))
octagon('steering rim','boot',(0,9.6,3.44),8.85,.74,7.36,axis='z',j='tilt')
for s in sides:
    line('spoke','ash',(0,9.6,3.44),(s*4,10.5,3.44),.57,j='tilt')
line('spoke','ash',(0,9.5,3.44),(0,5.6,3.44),.66,j='tilt')
spindle('boss','gun',(0,9.6,3.6),2.5,1.12,axis='z',j='tilt')
spindle('horn','rubber',(0,9.6,4.3),1.74,.46,axis='z',j='tilt')
line('switch stalk','iron',(0,7,2.5),(4.68,8,2.08),.33)
box('switch','boot',(4.85,8,2.08),(1.78,.7,.72))

start('D02','yoke','履带车操纵手柄','地板中心')
box('socket','iv',(0,1.2,0),(4.3,2.4,4.2),front='cover')
line('column','iron',(0,2,0),(0,8.56,2.64),1.45)
box('hub','ash',(0,8.6,2.7),(3.64,2.65,1.8),front='cover')
box('cross bar','gun',(0,8.5,2.47),(8.26,1,1.2))
for s in sides:
    box('grip','boot',(s*3.87,9.45,2.72),(1.04,4,1.26),(12,0,-7*s))
    box('thumb switch','gun',(s*3.93,11.28,3.07),(1.35,1.2,1.44))
    button(s*3.93,11.33,3.78,'brick' if s>0 else 'steel')
button(0,8.7,3.6,'ink',.82)

start('D03','pedals','双踏板','地板中心')
box('base','iron',(0,.28,0),(8.6,.56,4.85),top='cover')
for s in sides:
    line('pedal arm','gun',(s*2,.56,-1.72),(s*2,2.22,.96),.52)
    box('tread','boot',(s*2,2.28,1),(3.12 if s<0 else 2.35,3.68,.74),(-28,0,0),front='mat',density=2.1)

start('D04','selector','换挡台与驻车杆','地板中心')
box('housing','iv',(0,3.34,0),(4.52,6.68,9),side='cover',front='vents')
box('gate','ash',(0,6.89,0),(4.13,.53,8.4),top='cover')
box('slot','ink',(-.76,7.22,-1.4),(.92,.22,4.6))
for z in range(-3,2): box('index','paper' if z!=-1 else 'gold',(.21,7.22,z),(.55,.16,.34))
line('shifter','steel',(-.76,7,-1),(-.76,10.1,-1.82),.46)
box('knob','boot',(-.76,10.1,-1.79),(1.46,1.34,1.82),(-10,0,0))
line('brake','gun',(1,7,3),(1,8.45,.24),.55)
box('handbrake grip','rubber',(1,8.66,-.9),(.82,.88,3),(-10,0,0))

start('D05','cluster','模拟仪表台','壁挂背面下沿')
box('case','rim',(0,3.1,1.45),(11.76,6.2,2.9),side='vents')
box('hood','gun',(0,6.24,2.24),(11.86,.56,4.46))
box('panel','ash',(0,3.14,2.96),(11.33,5.4,.52),front='cover')
for x,y,d in [(-3.22,3.4,3.64),(.8,3.4,3.64),(3.97,4.56,1.91),(3.97,2.24,1.91)]:
    spindle('rim','ink',(x,y,3.36),d,.36,axis='z')
    box('instrument','ink',(x,y,3.57),(d*.84,d*.84,.1),front=('ink',9,9,'dial'))
for i in range(6):button(-4.62+i*1.3,.97,3.23,['red','gold','green','steel','iron','iron'][i],.36)

start('D06','prism','潜望镜观察窗','顶面中心 · 镜面朝后')
box('seal','boot',(0,-.42,0),(8.6,.84,4.68))
box('casting','rim',(0,-1.55,0),(8,1.67,3.65))
box('prism housing','ash',(0,-2.65,.1),(7.52,3.3,3.62),(-8,0,0))
box('ocular','ink',(0,-2.8,2),(7.47,2.86,.8),(-8,0,0))
box('glass','glass',(0,-2.83,2.46),(6.55,1.92,.22),(-8,0,0),front='glass',density=2.2)
box('forehead rest','boot',(0,-4.33,2.04),(7.85,.79,2.02))
for s in sides:box('retainer','iron',(s*3.8,-2.77,1.1),(.41,2.18,1.73))

start('D07','display','多功能显示器','壁挂背面下沿')
box('back','ash',(0,2.62,.42),(6.1,4.1,.84),back='sink')
box('case','boot',(0,2.65,1.2),(7.52,5.3,1.13),side='sink')
box('monitor','ink',(0,2.83,1.81),(5.46,3.75,.16),front=('ink',18,12,'display'))
box('visor','rubber',(0,5.06,2.18),(7.5,.48,1.18))
for s in sides:
    for i in range(5):
        box('softkey','gun',(s*3.25,1.14+i*.78,1.91),(.46,.46,.34))
for i in range(6):box('key','iron' if i else 'green',(-2.31+i*.84,.51,1.86),(.52,.31,.29))

start('D08','terminal','车长终端与折叠键盘','壁挂背面下沿')
box('chassis','iv',(0,4.6,1.4),(10.7,9.2,2.8),side='vents',back='cover')
box('housing','gun',(0,5.48,3.02),(10,6.62,.69))
box('screen','ink',(0,5.5,3.43),(7.2,5.32,.24),front=('ink',19,14,'nav'))
for s in sides:
    for i in range(5):button(s*4.32,i+3.5,3.38,'iron' if i else 'gold')
box('hinge','ash',(0,1.2,3.14),(10.24,1.42,1.05))
joint('keys',(0,1.2,3.52),(-6,0,0))
box('tray','rim',(0,1.18,5.49),(10,.71,4.25),j='keys',bottom='cover')
box('keys','ash',(0,1.6,5.41),(9,.25,3.5),top=('ash',22,9,'keypad'),j='keys')
box('space bar','steel',(0,1.8,6.66),(3.8,.16,.42),j='keys')

start('D09','sight','双目观瞄镜','壁挂背面下沿')
box('sight housing','iv',(0,3.4,1.76),(7,6.8,3.52),side='vents',front='cover')
box('carrier','iron',(0,3.9,3.7),(6.74,3.5,1.42))
for s in sides:
    x=s*1.6
    spindle('eyecup','rubber',(x,3.83,5.43),2.75,2.61,axis='z',cap='lens')
    button(s*2.5,1,3.55,'boot',.76)
box('brow bar','rubber',(0,6.25,4.76),(6.58,1.12,3.71))
box('selector','ash',(0,1,3.66),(3.38,1.44,.45),front=('ash',9,4,'switch'))

start('D10','grips','双手操控台','地板中心')
box('pedestal','iv',(0,3.88,0),(4.22,7.76,3.65),front='cover',side='vents')
box('console','iron',(0,7.83,0),(7.4,1.34,4.32),top='cover')
box('faceplate','boot',(0,8.63,0),(3.78,.42,3.58),top=('ash',10,7,'switch'))
for s in sides:
    spindle('boot','ash',(s*2.84,8.6,0),1.54,.89)
    box('stick','boot',(s*2.85,10,0),(1,3.23,1.24),(11,0,-6*s))
    box('palm swell','rubber',(s*2.98,11.39,.31),(1.54,1.32,1.6))
    button(s*2.98,11.54,1.14,'brick' if s<0 else 'iron')
    box('lever','iron',(s*2.98,10.5,-.64),(.52,1.1,.44),(12,0,0))

start('E01','radio','车载电台','壁挂背面下沿')
box('rack','rim',(0,3.4,2.29),(10.6,6.8,4.58),side='vents')
for i in range(2):
    y=1.79+i*3.25
    box('transceiver','ash',(0,y,4.7),(10,2.91,1.24),front='cover')
    box('channel display','boot',(-.74,y,5.34),(5.46,2.49,.21),front=('boot',18,8,'radio'))
    for x in (2.86,4.06):
        spindle('tuning','boot',(x,y,5.69),.99,.94,axis='z',cap='selector')
        box('index','hi',(x,y+.25,6.17),(.17,.37,.08))
    handle((-4.21,y,5.32),1.19,.87,.29,'steel')
wire('patch lead','ink',.32,(-3.2,1.6,5.45),(-3.2,.98,6.36),(-1,.78,6.66),(-.38,1.57,6.62),(-.38,4.77,5.43))

start('E02','intercom','通话器与听筒','壁挂背面下沿')
box('box','rim',(0,4.8,1.15),(5.53,6.52,2.3),front='cover')
box('control','ash',(-.74,5.26,2.35),(3.26,4.4,.54),front=('boot',9,12,'switch'))
for y in (4.36,6.3):spindle('gain','boot',(-.8,y,2.94),1.25,.79,axis='z',cap='selector')
box('cradle','iron',(1.79,4.96,2.44),(1.92,3.15,1.1))
box('receiver grip','rubber',(1.77,4.93,3.29),(1.17,5.1,1.09))
for y in (2.74,7.21):box('receiver','boot',(1.77,y,3.05),(1.75,1.48,2.12),front=('boot',5,5,'slit'))
wire('coiled flex','boot',.38,(1.77,2.32,3.23),(1.47,.54,3.78),(-.23,.29,3.7),(-1.67,.67,3.04),(-1.66,2.2,2.1))

start('E03','breakers','配电与断路器箱','壁挂背面下沿')
box('electrics','iv',(0,4.55,1.44),(8.8,9.1,2.88),side='cover')
box('fascia','rim',(0,4.56,3),(8.5,8.5,.44),front='cover')
box('breakers','ash',(0,5.7,3.27),(6.83,4.2,.25),front=('boot',21,12,'power'))
for x in (-2.53,-1.24,0,1.24,2.53):
    box('breaker','ink',(x,2.32,3.46),(.88,1.41,.56))
    box('rocker','brick' if x==0 else 'steel',(x,2.47,3.84),(.56,.93,.45),(-15,0,0))
box('caution','gold',(0,.9,3.27),(3.4,.62,.16))

start('E04','vent','空调出风口','壁挂背面下沿')
box('air box','iv',(0,2.39,1.44),(11.72,4.78,2.88),side='cover')
for s in sides:
    box('register','boot',(s*2.75,2.38,2.93),(4.96,3.48,.38))
    box('slats','lip',(s*2.75,2.38,3.154),(4.81,3.27,.08),front=('lip',14,10,'louver'),back=('lip',14,10,'louver'))

start('E05','blower','带护网换气扇','壁挂背面下沿')
box('mount','iv',(0,4.35,.46),(8.7,8.7,.92),front='cover')
box('fan case','iron',(0,4.35,1.96),(7.84,7.84,2.17),side='vents',front=('iron',21,21,'blades'))
box('safety grille','lip',(0,4.35,3.078),(7.9,7.9,.09),front=('lip',21,21,'guard'),back=('lip',21,21,'guard'))

start('E06','light','双管舱灯','顶面中心 · 向下')
box('fixture','rim',(0,-.49,0),(9.48,.98,3.1),bottom='cover')
box('reflector','gun',(0,-1,0),(8.6,.5,2.64))
for s in sides:
    box('diffuser','lamp',(0,-1.4,s*.57),(7.72,.59,.89))
    box('clip','iron',(s*2.72,-1.68,0),(.38,.28,2.64))

start('E07','extinguisher','灭火瓶与束箍','壁挂背面下沿')
box('cradle','iron',(0,4.67,.42),(3.51,9.16,.84),back='cover')
spindle('bottle','brick',(0,4.72,2.52),3.72,8.8,finish='bottle')
spindle('shoulder','brick',(0,9.32,2.52),2.93,.52)
spindle('valve','steel',(0,9.94,2.52),1.12,.9)
box('label','paper',(0,4.73,4.39),(1.62,2.65,.11),front=('paper',6,9,'tag'))
box('handle','boot',(-.96,10.52,2.52),(3.06,.46,.94))
box('lever','brick',(-.7,11,2.52),(2.96,.38,.74),(0,0,-11))
wire('hose','boot',.45,(0,10,2.52),(2.18,9.95,2.51),(2.66,8.46,2.5),(2.7,4.41,2.5))
box('nozzle','ash',(2.7,3.67,2.5),(.79,1.87,.81))

start('E08','medical','急救箱','壁挂背面下沿')
spindle('hardcase','drab',(0,3.36,1.68),(8.28,6.72),3.36,axis='z',cut=.68)
box('lid','bag',(0,3.36,3.45),(7.83,6.15,.4),front='cover')
box('marker','hi',(0,3.38,3.7),(3.82,3.82,.21),front=('paper',9,9,'aid'))
for s in sides:
    box('strap','belt',(s*2.83,3.36,3.76),(.78,6.77,.46))
    box('clasp','steel',(s*2.83,2.27,4.04),(1.08,1,.29))
    box('loop','gun',(s*2.83,2.27,4.23),(.61,.48,.12))

start('E09','locker','双层储物柜','壁挂背面下沿')
box('cabinet','rim',(0,8,3.5),(11.84,16,7),side='cover')
for i in range(2):
    y=4+i*8
    box('reveal','gun',(0,y,7.06),(11.38,7.62,.34))
    box('door','iv',(0,y,7.32),(11.08,7.27,.46),front='cover')
    handle((0,y+.64,7.58),3)
    box('id plate','iron',(0,y-1.46,7.62),(3,1.37,.15),front=('steel',9,5,'tag'))
    for s in sides:box('latch','iron',(s*4.06,y+2.78,7.68),(.86,1.85,.55))

start('E10','satchel','绑带杂物包','壁挂背面下沿')
spindle('canvas','bag',(0,3.94,2.2),(9.27,7.38),4.4,axis='z',cut=1.04)
box('flap','bag',(0,5.98,4.41),(9.14,3.2,.69),(-5,0,0),front='bag')
for s in sides:
    x=s*2.62
    box('webbing','belt',(x,3.92,4.73),(.91,7.58,.46))
    box('retainer','belt',(x,7.59,2.48),(.91,.36,4.88))
    box('buckle','steel',(x,4.28,5),(1.32,1.35,.31))
    box('loop','belt',(x,4.28,5.18),(.83,.79,.12))
    box('end','tan',(x,2.77,5.06),(.81,1.67,.24))

start('E11','can','固定式水罐','地板中心')
spindle('can','drab',(0,4.82,0),(7.48,4.02),9.32,cut=.73)
for s in sides:line('stamping','bag',(s*2.85,1.6,2.04),(-s*2.85,8.24,2.04),.44,.21)
spindle('cap','boot',(-2.04,9.92,0),1.92,1)
wire('handle','drab',.76,(-.47,9.38,0),(.04,10.97,0),(2.6,10.97,0),(3.1,9.38,0))
box('foot','iron',(0,.42,0),(8.11,.84,4.77))
box('retaining strap','belt',(0,5.24,2.37),(8.08,1,.33))
for s in sides: box('strap','belt',(s*3.9,5.24,0),(.31,1,4.64))

start('E12','loom','双路线束直段','壁挂背面下沿 · 长 12')
for s in sides:
    box('cable','boot',(0,1.43+s*.49,1.07),(12,.75,.76))
    box('wall mount','iron',(s*4,1.43,.34),(1,2.82,.68))
    box('clamp','rim',(s*4,1.43,1.17),(.62,2.22,1.21))
box('marker','tan',(-2.88,1.92,1.06),(.69,.87,.88))

start('E13','elbow','双路线束转弯','壁挂背面下沿 · 左入下出')
for s in sides:
    wire('cable','boot',.75,(-6,4.57+s*.49,1.07),(-2,4.57+s*.49,1.07),
         (s*.49,2.57,1.07),(s*.49,0,1.07))
for x,y,w,h in ((-4,4.57,.72,2.52),(0,1.3,2.52,.72)):
    box('cleat','rim',(x,y,.83),(w,h,1.66))

start('E14','grip','壁挂扶手','壁挂背面下沿')
for s in sides:
    box('socket','rim',(s*3.54,1,.35),(1.61,2,.7),front='cover')
    line('stay','gun',(s*3.54,1,.65),(s*2.9,1,2.67),.66)
box('grip','rubber',(0,1,2.64),(6.52,.75,.75))

start('E15','filter','滤毒通风机组','壁挂背面下沿')
box('backplate','rim',(0,6.41,.51),(10.94,12.82,1.02),back='cover')
box('blower','iv',(-2.66,6.4,3.23),(5.16,11.45,5.48),front='vents',side='cover')
spindle('filter','iv',(2.59,5.43,3.53),5.1,9,finish='filter')
spindle('inlet','ash',(2.59,10.52,3.53),3.38,1.34)
box('manifold','gun',(1,11.69,3.53),(6.35,1.41,2.92))
box('plate','steel',(2.59,5.57,6.12),(2,2.8,.17),front=('paper',7,10,'tag'))

start('E16','rack','束带行李架','壁挂背面下沿 · 宽 12')
for x in (-5.54,5.54):
    box('frame','iron',(x,3.2,.48),(.74,6.4,.96))
    line('support','rim',(x,5,.58),(x,.87,5.6),.58)
box('shelf','iv',(0,.45,3.1),(11.86,.9,6.2),top='slit')
box('rolled canvas','bag',(0,2.84,3.13),(10.23,3.83,4.08),front='bag')
for x in (-3.26,3.26):
    box('strap','web',(x,2.8,5.32),(.8,4.65,.38))
    box('strap','web',(x,4.85,2.87),(.8,.42,5.27))
    box('retainer','steel',(x,3.57,5.54),(1,1,.2))
box('fence','iron',(0,1.77,5.78),(11.86,1.9,.66),front='cover')

start('S01','floor','防滑地板','行走面中心 · 12×12')
box('floor','iron',(0,-.64,0),(12,1.28,12),top='cover')
box('anti-slip mat','ash',(0,-.08,0),(11.38,.22,11.38),top='deck')

start('S02','liner','舱壁内衬','内表面下沿 · 12×24')
box('backing','rim',(0,12,-1.15),(12,24,.7),back='cover')
box('liner','iv',(0,12,-.4),(11.87,23.82,.8),front='liner')
box('kickplate','lip',(0,1.19,.16),(11.97,2.38,.32),front='cover')
box('header','hi',(0,22.69,.12),(11.97,1.85,.24))

start('S03','rib','舱壁加强肋','墙脚中心 · 高 24')
box('spine','rim',(0,12,.48),(1.22,24,.96))
box('cap','hi',(0,12,1.04),(1.79,24,.38),front='cover')
for s in sides:
    line('brace','iv',(0,12+s*8.74,.94),(0,12+s*11.69,4.03),1.2)
    box('foot','iron',(0,12+s*11.71,2.22),(2.45,.58,4.44))

start('S04','duct','顶棚灯带风道','顶面中心 · 长 12')
box('plenum','iv',(0,-1.27,0),(5.1,2.54,12),bottom='vents',side='cover')
for s in sides:
    box('chamfer','rim',(s*2.62,-1.46,0),(1.68,2.42,11.94),(0,0,s*-27),side='vents')
    box('lamp strip','lamp',(s*2.28,-2.58,0),(.77,.27,8.34))
    box('seal','iron',(0,-1.34,s*5.56),(5.08,2.79,.64))

start('S05','partition','镂空隔断','地板中心 · 宽 12')
for x in (-5.5,5.5):
    box('beam','iv',(x,12,0),(1,24,1.36),front='cover')
box('perforated bulkhead','iv',(0,12,0),(10.32,24,.1),front=('iv',24,46,'slots'),back=('iv',24,46,'slots'))
for s in sides:
    box('bracket','rim',(s*4,12,.73),(1.98,1.98,.42),front='cover')
handle((4.65,12,.83),1.68,.91,.46,'boot')

start('S06','ramp','尾门坡道','下铰轴中心 · X 转 +90° 放平',-151)
joint('leaf',(0,0,0))
box('spine','rim',(0,10.99,0),(23.36,22,1.08),j='leaf',front='gate',back='cover')
box('mat','ash',(0,10.97,-.63),(19.43,20.68,.42),back='deck',j='leaf')
for s in sides:
    box('side stiffener','iv',(s*10.74,11.1,-.94),(1.53,21.7,1.3),j='leaf',back='cover')
    box('safety stripe','boot',(s*9.26,11.3,-.89),(.76,19.84,.16),back=('ink',2,29,'stripes'),j='leaf')
    spindle('hinge','iron',(s*7.26,0,0),2.2,5,axis='x')
    box('latch','gun',(s*10.71,18.95,-1.68),(1.05,3.42,.58),j='leaf')
for i in range(6):
    box('cleat','iron',(0,2.31+i*3.4,-1.01),(16,.72,.45),j='leaf')
box('threshold','gun',(0,21.75,0),(23.42,.94,1.79),j='leaf')

start('S07','hatch','八边形顶舱盖','顶面开孔中心 · 内径 12')
octagon('coaming','iv',(0,0,0),15.4,1.42,12,cap='cover',depth_mat='rim')
octagon('seal','boot',(0,.74,0),14,.44,12.4)
joint('hatch',(0,1.6,7.42))
octagon('lid','lip',(0,1.63,0),14.63,1.32,j='hatch',cap='cover')
octagon('inner liner','iv',(0,1,0),11.88,.75,j='hatch',cap='cover')
box('grab','gun',(0,.42,-2),(5,.68,.68),j='hatch')
for s in sides:
    box('lug','gun',(s*2,.76,-2),(.49,.78,.53),j='hatch')
    spindle('knuckle','ash',(s*2.16,1.62,7.36),1.72,3.2,axis='x')

start('S08','portal','尾门立框','地板中心 · 内宽 24')
for s in sides:
    box('jamb','iv',(s*15,12,0),(6,24,2.04),back='cover',front='liner')
    box('seal','boot',(s*12.04,11.5,0),(.31,22.92,2.22))
    box('port','iron',(s*15,14,1.21),(4.14,6.86,.84),front='switch',density=2.5)
    button(s*15,8.9,1.08,'brick',1.24)
box('lintel','iv',(0,23.22,0),(24,1.56,2.23))
box('gasket','boot',(0,22.38,0),(24,.32,1.86))

start('T01','race','炮塔座圈','上表面回转中心 · 外 42 内 35')
octagon('flange','rim',(0,-.49,0),42,.98,35,cap='cover',depth_mat='iron')
octagon('ball race','ash',(0,-1.4,0),40,.86,35.4,depth_mat='gun')
octagon('ring gear','gun',(0,-2.03,0),39.2,.68,35,depth_mat='iron')
for i in range(8):
    for x in (-5,5):
        box('keeper','iron',(x,-.04,19.21),(1.84,.32,1.44),(0,i*45,0),pivot=(0,0,0),top='cover')
    box('inner bearing guard','boot',(0,-1.58,17.53),(11,.67,.41),(0,i*45,0),pivot=(0,0,0))

start('T02','turntable','吊篮转盘底板','行走面中心 · 外 32')
octagon('deck','rim',(0,-.72,0),32,1.44,cap='cover',depth_mat='iron')
octagon('skirt','gun',(0,-1.59,0),31.6,.46,28)
spindle('access cover','iron',(0,.06,0),8,.19,cap='cover')
for i in range(8):
    box('tread','gun',(0,.068,12),(9.43,.16,6.17),(0,i*45,0),pivot=(0,0,0),top='step')

start('T03','hanger','吊篮斜肩吊柱','底板接点 · 向 +Z 外伸')
box('anchor','iron',(0,.52,0),(1.4,1.04,1.75),front='cover')
box('column','iv',(0,6.32,0),(1.26,11.76,1.34),front='cover')
line('shoulder','iv',(0,11.83,0),(0,15.32,2.8),1.35)
box('top cleat','rim',(0,15.47,2.8),(2,.88,2.1),front='cover')
for y in (2.12,10.81):box('collar','iron',(0,y,0),(1.51,.68,1.65))

start('T04','cage','吊篮镂空护网','板底中心 · 宽 11')
for x in (-5.17,5.17):
    box('angle','iron',(x,5.3,0),(.66,10.6,.76))
for y in (.46,10.16):box('edging','rim',(0,y,0),(11,.91,.87))
box('wire mesh','rim',(0,5.3,0),(9.88,9,.075),front=('rim',25,22,'mesh'),back=('rim',25,22,'mesh'))

start('T05','shield','吊篮封闭护板','板底中心 · 宽 11')
box('plate','iv',(0,5.3,0),(11,10.6,.75),front='cover',back='liner')
for y in (.6,10):box('channel','iron',(0,y,0),(11,1.18,1.04))
box('access cover','rim',(0,5.3,.47),(8.26,5.83,.37),front='cover')
handle((0,5.38,.62),3.3,.76,.44,'ash')

start('T06','traverse','回转驱动机罩','地板中心')
box('chassis','iv',(0,2.9,0),(5.6,5.8,4.79),front='cover',side='vents')
spindle('gearbox','rim',(0,6.18,0),4.64,1.8,cap='cover')
spindle('motor','iron',(0,9.67,0),3.93,5.36,finish='motor')
spindle('head','rim',(0,12.78,0),4.13,1.05,cap='cover')
wire('umbilical','boot',.55,(0,3.52,2.24),(0,3.51,3.25),(2.96,4.27,3.25),(3,10.5,2.9),(1.31,11,1))

start('T07','slipring','中央集电环罩','转盘中心')
for y,w,h,m in ((.49,6.12,.98,'ash'),(1.32,5.23,.88,'iv'),(2.02,4.42,.65,'rim'),(2.51,2.25,.5,'iron')):
    spindle('hub',m,(0,y,0),w,h,cap='cover')
for s in sides:
    wire('sleeve','boot',.57,(s*.81,1.6,-1.75),(s*.81,1.44,-3.38),(s*.81,.46,-4.92),(s*.81,.46,-7.64))
box('cleat','iron',(0,.56,-6.44),(3.04,.96,.77))

start('T08','mantle','吊篮短炮尾护罩','前接面轴心 · 炮尾向 +Z')
spindle('sleeve','gun',(0,0,2.8),5.36,5.6,axis='z')
box('guard flange','rim',(0,0,5.21),(6.59,6.59,1.86),top='cover')
box('saddle','iv',(0,0,8.3),(7.36,7.32,4.68),top='cover',side='cover')
box('bridge','iv',(0,2.68,12.11),(7.29,2.18,3.37),top='cover')
box('throat','ash',(0,-.28,10.86),(4.34,4.35,.54),front=('gun',15,15,'recess'))
for s in sides:
    box('cheek','rim',(s*2.83,-.86,12.16),(1.65,5.38,3.49),side='cover')
    box('guide','iron',(s*1.28,-2.52,12.99),(1.16,.48,4.71),(0,0,s*25))
    box('fence','rim',(s*3.81,-1.45,11.47),(.5,3.63,9.96),side='cover')
    box('padded edge','boot',(s*3.81,.42,11.47),(.74,.63,10.32))
box('hazard','ink',(0,2.93,13.86),(4.53,.76,.21),front=('ink',12,2,'stripes'))
box('tray','ash',(0,-2.99,13.14),(3.51,.51,5.11))

start('T09','bins','六联储弹筒架','壁挂背面下沿')
box('pallet','iron',(0,4.1,2.34),(11.9,8.2,4.68),side='cover')
for x in (-3.86,0,3.86):
    for y in (2.22,5.97):
        spindle('container','belt',(x,y,5.16),3.49,1.29,axis='z',cap='plug')
for y in (.28,7.94):box('channel','rim',(0,y,4.86),(11.97,.52,1.51))

start('T10','console','吊篮设备托架','地板中心 · 台面高 12')
for s in sides:
    x=s*2.9
    box('shoe','iron',(x,.36,0),(1.92,.72,4.67))
    box('leg','rim',(x,5.96,0),(.91,11.24,1.37),front='cover')
    line('support','iron',(x,8.45,0),(x,11.64,2.85),.62)
box('shelf','iv',(0,11.54,1.38),(8.74,.92,5.46),top='cover')
box('bracket','iron',(0,14.14,-1.08),(7.26,5.34,.51),back='cover')
box('junction','gun',(0,9.86,.37),(5,2.32,2.72),front='switch',density=2.5)

import breech
breech.add_all()
