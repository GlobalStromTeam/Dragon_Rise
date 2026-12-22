"""Original 1.20.1 structure templates and shared low-density structure set."""
from cities import *
import export as ex
import json,zipfile,csv,shutil,sys
from package import validate
from contextlib import redirect_stdout
from io import StringIO
DEPTH=5
BIOMES={'M':['desert'],'E':['plains','sunflower_plains'],'A':['savanna']}
def grounded(t):
    a=deepcopy(t)
    a.b={(x,y+DEPTH,z):v for (x,y,z),v in a.b.items()}
    a.box(0,0,0,95,DEPTH-1,79,S)
    for y in range(DEPTH):
        a.wall(0,y,0,95,y,79,{'M':SB,'E':'stone_bricks','A':P}[a.r])
    return a
def put(name,obj):
    f=RES/name
    f.parent.mkdir(parents=True,exist_ok=True)
    f.write_text((obj if isinstance(obj,str) else json.dumps(obj,ensure_ascii=False,indent=2))+'\n',encoding='utf8')
def message(s,c='gold'):return 'tellraw @s '+json.dumps({'text':s,'color':c},ensure_ascii=False)
def registry(samples):
    ids=[]
    for a in samples:
        slug=a.id
        ids.append('drcity:'+slug)
        put(f'tags/worldgen/biome/has_structure/{slug}.json',dict(replace=False,values=['minecraft:'+v for v in BIOMES[a.r]]))
        put(f'worldgen/structure/{slug}.json',dict(type='minecraft:jigsaw',biomes='#drcity:has_structure/'+slug,
              step='surface_structures',spawn_overrides={},start_pool='drcity:'+slug,size=1,terrain_adaptation='beard_thin',
              start_height={'absolute':-DEPTH-1},project_start_to_heightmap='WORLD_SURFACE_WG',max_distance_from_center=80,use_expansion_hack=False))
        put(f'worldgen/template_pool/{slug}.json',dict(name='drcity:'+slug,fallback='minecraft:empty',
                elements=[dict(weight=1,element=dict(element_type='minecraft:single_pool_element',location='drcity:'+slug,
                projection='rigid',processors='minecraft:empty'))]))
        z=32 if a.r=='A' else 48
        # The place command is opt-in, never scheduled. Record only a successful placement.
        cmd=f'place template drcity:{slug} ~-48 ~-7 ~-{z}'
        put(f'functions/place/{slug}.mcfunction','\n'.join([
            'data modify storage drcity:sites ok set value 0b',
            f'execute as @s[type=minecraft:player] at @s if dimension minecraft:overworld if loaded ~-48 ~ ~-{z} if loaded ~47 ~ ~{79-z} if loaded ~47 ~ ~-{z} if loaded ~-48 ~ ~{79-z} if entity @s[y=-56,dy=343] store success storage drcity:sites ok byte 1 run '+cmd,
            f'execute if data storage drcity:sites {{ok:1b}} run data modify storage drcity:sites {slug} set from entity @s Pos',
            'execute if data storage drcity:sites {ok:1b} run '+message(a.cn+'已放置，已记录主世界站位。','green'),
            'execute unless data storage drcity:sites {ok:1b} run '+message('未放置。请在主世界的空地上执行，并确认周围区块已加载、高度合适。','red')]))
        info='tellraw @s '+json.dumps([{'text':a.cn+' · 最近一次手动放置  ','color':'aqua'},{'nbt':slug,'storage':'drcity:sites','color':'white'}],ensure_ascii=False)
        put('functions/find/'+slug+'.mcfunction','\n'.join([
            f'execute if data storage drcity:sites {slug} run '+info,
            f'execute in minecraft:overworld run locate structure drcity:{slug}']))
    put('tags/worldgen/structure/towns.json',dict(replace=False,values=ids))
    put('worldgen/structure_set/towns.json',dict(
        placement=dict(type='minecraft:random_spread',spacing=96,separation=60,salt=16420319,frequency=0.25,frequency_reduction_method='default',
        exclusion_zone={'other_set':'minecraft:villages','chunk_count':7}),structures=[dict(structure=n,weight=1) for n in ids]))
    put('functions/find.mcfunction','execute in minecraft:overworld run locate structure #drcity:towns')
    put('functions/last.mcfunction','\n'.join([
        'execute unless data storage drcity:sites oasis unless data storage drcity:sites elms unless data storage drcity:sites market run '+message('没有手动放置记录。用 /function drcity:find 查找自然生成的小城。')]+[
        f'execute if data storage drcity:sites {a.id} run tellraw @s '+json.dumps([{'text':a.cn+' · 主世界  ','color':'gold'},{'nbt':a.id,'storage':'drcity:sites'}],ensure_ascii=False) for a in samples]))
def pack():
    with zipfile.ZipFile(OUT/PACK,'w',zipfile.ZIP_DEFLATED) as z:
        z.writestr('pack.mcmeta',json.dumps(dict(pack=dict(pack_format=15,description='Dragon Rise • Three rare cities / Java 1.20.1'))))
        for f in sorted(RES.rglob('*')):
            if f.is_file():z.write(f,'data/drcity/'+f.relative_to(RES).as_posix())
def main():
    for f in [OUT/'nbt',OUT/'litematic',RES/'structures',WORK]:f.mkdir(exist_ok=True,parents=True)
    ex.OUT=OUT
    reg=json.loads((ex.WORK/'generated/reports/blocks.json').read_text(encoding='utf8'))
    samples=cities()
    registry(samples)
    rows=[]
    for a in samples:
        validate(a)
        t=deepcopy(a)
        t.points.extend(t.checks)
        with redirect_stdout(StringIO()):walk=ex.walk(t)
        c=grounded(a)
        if len(sys.argv)==1 or a.r in sys.argv[1:]:
            ex.write(c,reg)
            ex.verify(c,reg)
            shutil.copyfile(OUT/'nbt'/(a.id+'.nbt'),RES/'structures'/(a.id+'.nbt'))
        rows.append(dict(name=a.cn,id='drcity:'+a.id,biomes=BIOMES[a.r],sizeXYZ=[c.w,c.h,c.d],
            buildings=len(a.rooms),nonAir=len(c.b),walkable=walk,documentedPoints=[dict(name=n,xyz=[x,y+DEPTH,z]) for n,x,y,z in a.points],
            otherChecks=[dict(name=n,xyz=[x,y+DEPTH,z]) for n,x,y,z in a.checks]))
    (OUT/'cities.json').write_text(json.dumps(rows,ensure_ascii=False,indent=2),encoding='utf8')
    pack()
    print('OK',OUT/PACK)
if __name__=='__main__':main()
