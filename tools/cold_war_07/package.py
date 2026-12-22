"""Collect checked structures and print plates into portable archives."""
from pathlib import Path
import json, zipfile, csv, io
from collections import Counter
from structures import sites, state

ROOT=Path('art/cold_war_07')
PACK='DR_07_Java_1.20.1.zip'
def faction(a):
    if a.num[0]=='D':return '沙漠'
    if a.num[0]=='S':return '苏联'
    if a.num[0]=='X':return '特辑'
    return '北约'

def validate(a):
    g=set(a.b)
    todo=[g.pop()]
    while todo:
        x,y,z=todo.pop()
        for k in [(x-1,y,z),(x+1,y,z),(x,y-1,z),(x,y+1,z),(x,y,z-1),(x,y,z+1)]:
            if k in g:
                g.remove(k)
                todo.append(k)
    assert not g, (a.num,len(g),list(g)[:6])
    if a.num=='X01':
        assert not any((x,y,z) in a.b for x in range(15,33) for y in range(2,10) for z in range(31,48))
    if a.num=='D01':
        assert not any((x,y,z) in a.b for x in range(10,30) for y in range(2,11) for z in range(9,43))
    return dict(code=a.num,name=a.cn,style=faction(a),template='dr07:'+a.id,
                sizeXYZ=[a.w,a.h,a.d],nonAir=len(a.b),entranceXYZ=a.anchor[0],otherAccessXYZ=a.anchor[1:],
                locations=[dict(name=name,standXYZ=[x,y,z]) for name,x,y,z in a.points],
                concept=dict(title=a.tag,description=a.brief))

def readme(group,pack):
    contents=['# 07 号基地 · 冷战设施蓝图','',
    'Dragon Rise · Minecraft Java 1.20.1 · 全部使用原版方块。建筑按游戏场景设计。',
    '',
    '## 放置前',
    '',
    '**模板包含空气，会覆盖整个长方体范围内的原有方块。请在备份或空白测试世界中放置，避开自己的建筑。**',
    '',
    '尺寸按宽 × 深 × 高列出。西北底角为局部原点，向东为 +X，向上为 +Y，向南为 +Z。入口朝南。图纸上 Y 值表示人物脚部所在格。所有建筑都带两层地基，首层站位通常为 Y=2。',
    '',
    '## 三种使用方式','',
    '1. 使用数据包时，将内部的 `'+pack+'` 原样放进目标存档的 `datapacks` 文件夹。进入世界后执行 `/reload`，再用 `/datapack list enabled` 查看启用情况。外层收藏包需要先解压。',
    '2. 使用投影时，将 `litematic` 目录里的文件放进对应游戏实例的 `schematics` 目录，在兼容 1.20.1 的 Litematica 客户端中加载。投影文件可按层查看。',
    '3. 单独用原版结构文件时，把所需的 `.nbt` 放到存档的 `generated/dr07/structures` 目录，使用结构方块的加载模式，输入表中的结构名。也可在后续开发时把模板放进模组或数据包的目录 `data/dr07/structures`。','',
    '## 结构索引','',
    '| 系列 | 编号 | 建筑 | 宽 × 深 × 高 | 结构名 |','|---|---|---|---|---|']
    for a in group: contents.append(f'| {faction(a)} | {a.num} | {a.cn} | {a.w} × {a.d} × {a.h} | `dr07:{a.id}` |')
    contents+=['','## 放置命令','','站在与室内地坪等高的平地上，面朝北。命令会把建筑放到北侧，主入口正对玩家并相隔 3 格。每次选择一条，在不同空地使用。执行命令需要相应权限。','']
    for a in group:
        contents+=[f'**{a.num}　{a.cn}**','',f'`/place template dr07:{a.id} ~-{a.anchor[0][0]} ~-2 ~-{a.d+2}`','']
    contents+=['## 用作副本','','图纸上的数字对应五个建议站位。坐标、出入口和任务建议收录在 `sites.json`。安装数据包只提供结构模板，不自动生成建筑。容器为空，守军、任务触发、钥匙、掉落和重置逻辑留给后续副本系统。旗帜、车辆、货轨和设备为方块造景。',
    '','油罐、输送管道、雷达和钟面等为静态造景。新版本沿用原有结构 ID，更新数据包后，需要重新放置建筑才能看到变化。',
    '','`materials.csv` 按方块 ID 汇总非空气格数，含场地和地基。数量用于估算搭建用料。图纸是按模板生成的示意渲染，实际外观会受材质包、光照和生物群系影响。','']
    if any(a.num=='X01' for a in group):
        contents+=['### X01 草坡伪装机库','','南门连续净空为 18 × 8 格。顶部和两侧覆草，正俯视图中外露的硬地为南门前坪和东侧便门。建议把场地边缘与草原地形衔接。没有指定飞机型号，未校验具体载具的翼展和碰撞箱。','']
    if any(a.num.startswith('D') for a in group):
        contents+=['### D01–D09 沙漠系列','',
        '以浅灰色混凝土、磨制安山岩和平滑石表现钢筋混凝土的墙体、梁柱和预制板。屋檐、遮阳廊和加固肋均由实际方块构成。图纸中细小的模板孔和浇筑纹理仅用于示意。无需另装材质包。','',
        'D01 南侧入口连续净空 20 × 9 格，未按具体飞机测试翼展与碰撞箱。D08 的沉淀池中含水源方块，放置时请保留完整池壁。设备为静态造景。','',
        '建议把 D06 航站楼与 D01 机库并排，站前道路向东延伸到 D07 储油站。D05 军营和 D08 水塔适合放在后方，D09 的天线可作为远处的导航标志。各模板均可单独旋转、重新布置。','']
    return '\n'.join(contents)

def inventory(group):
    stream=io.StringIO()
    w=csv.writer(stream)
    w.writerow(['系列','编号','设施','方块 ID','非空气格数'])
    for a in group:
        for m,n in Counter(state(v)[0] for v in a.b.values()).most_common():
            w.writerow([faction(a),a.num,a.cn,'minecraft:'+m,n])
    return stream.getvalue().encode('utf-8-sig')

def pack_all():
    allsites=sites()
    with zipfile.ZipFile(ROOT/PACK) as z:
        assert z.testzip() is None
        assert len(z.namelist())==len(allsites)+1
        for a in allsites:
            assert z.read('data/dr07/structures/'+a.id+'.nbt')==(ROOT/'nbt'/(a.id+'.nbt')).read_bytes()
    groups=[('Desert',[a for a in allsites if faction(a)=='沙漠']),
            ('NATO',[a for a in allsites if faction(a)=='北约']),
            ('USSR',[a for a in allsites if faction(a)=='苏联']),
            ('Airfield',[a for a in allsites if a.num in ('S06','S07','N06','N07')]),
            ('X01',[a for a in allsites if a.num=='X01']),('Collection',allsites)]
    for name,group in groups:
        full=name=='Collection'
        pname=PACK if full else 'DR07_'+name+'_datapack.zip'
        buf=io.BytesIO()
        with zipfile.ZipFile(buf,'w',zipfile.ZIP_DEFLATED) as z:
            z.writestr('pack.mcmeta',json.dumps({'pack':{'pack_format':15,'description':'Dragon Rise | 07 • '+name+' • Java 1.20.1'}}))
            for a in group: z.write(ROOT/'nbt'/(a.id+'.nbt'),'data/dr07/structures/'+a.id+'.nbt')
        files={'README.md': readme(group,pname).encode(),'materials.csv': inventory(group),
               'sites.json': json.dumps([validate(a) for a in group],ensure_ascii=False,indent=2).encode(),
               pname:(ROOT/PACK).read_bytes() if full else buf.getvalue()}
        if full:
            for k,v in files.items():
                if k!=pname: (ROOT/k).write_bytes(v)
        if name=='Desert':
            (ROOT/pname).write_bytes(files[pname])
            extra=['DESERT.png','DR07_Desert.pdf']
        elif full:
            extra=['DR07.png','NATO.png','USSR.png','DESERT.png','X01_roof.png','DR07.pdf']
        else:
            extra=[dict(X01='X01_roof').get(name,name)+'.png']
        for a in group: extra.extend([f'nbt/{a.id}.nbt',f'litematic/{a.id}.litematic',f'plates/{a.id}.png'])
        path=ROOT/('DR07_'+name+'.zip')
        with zipfile.ZipFile(path,'w',zipfile.ZIP_DEFLATED,compresslevel=3) as z:
            for k,v in files.items():z.writestr(k,v)
            for k in extra:z.write(ROOT/k,k)
        with zipfile.ZipFile(path) as z:
            assert z.testzip() is None
            with zipfile.ZipFile(io.BytesIO(z.read(pname))) as inner:
                assert inner.testzip() is None and len(inner.namelist())==len(group)+1
                for a in group:assert inner.read('data/dr07/structures/'+a.id+'.nbt')==z.read('nbt/'+a.id+'.nbt')
        print(path.name,path.stat().st_size)
    print('cells',sum(a.w*a.d*a.h for a in allsites),'non-air',sum(len(a.b) for a in allsites))

if __name__=='__main__':pack_all()
