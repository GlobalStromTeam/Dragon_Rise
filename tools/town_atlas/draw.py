from towns import *
from PIL import Image,ImageColor
import axon
from concurrent.futures import ProcessPoolExecutor
extra=dict(cut_sandstone='d4b785',packed_mud='ae7a55',granite='a47363',polished_granite='af7961',cyan_concrete='22818a',pumpkin='d17b27',melon='97a443',bookshelf='956a43',hay_block='d7a635',acacia_leaves='74833f',acacia_log='605548',oak_leaves='50733f',oak_log='634c36',acacia_slab='a85a38',red_sandstone='bd5933',brick_stairs='a7553c',dark_prismarine_slab='436360',dark_prismarine_stairs='3c5c59',yellow_terracotta='d28e37',light_blue_concrete='3589a6',orange_concrete='d46b22',green_wool='718839',blue_wool='345176',white_wool='eee7d5',dark_oak_wood='543a29',yellow_wool='f3b63d',lime_terracotta='768744',waxed_cut_copper='ba7051',waxed_cut_copper_slab='be7151',waxed_weathered_cut_copper_slab='619084',light_gray_wool='aaa99f',quartz_block='e7e2d9',black_wool='252830',dark_prismarine='3b5a55',cobblestone='777977',oak_slab='be975c',lime_concrete='6e9a35',brown_wool='785341',waxed_exposed_cut_copper_slab='a3775c')
axon.RGB.update({k:ImageColor.getrgb('#'+v) for k,v in extra.items()})
old=axon.volumes
def parts(m,p):
    if m.endswith('_stairs') and p.get('facing') in ('west','east'):
        dx=.5 if p['facing']=='east' else 0
        return [(0,0,0,1,.5,1),(dx,.5,0,dx+.5,1,1)]
    return old(m,p)
axon.volumes=parts
def draw(a):
    TEMP.mkdir(exist_ok=True,parents=True)
    missing={axon.key(m)[0] for m in a.b.values()}-axon.RGB.keys()
    assert not missing,(a.num,missing)
    img=axon.render(a,49 if a.w==45 else 47)
    img.save(TEMP/(a.num+'.png'))
    img.thumbnail((960,730),Image.Resampling.LANCZOS)
    test=Image.new('RGB',img.size,'#173343')
    test.paste(img,(0,0),img)
    test.save(TEMP/(a.num+'_small.png'))
    return a.num
if __name__=='__main__':
    import sys
    with ProcessPoolExecutor(4) as pool:
        for k in pool.map(draw,[a for a in atlas() if len(sys.argv)==1 or a.num in sys.argv[1:]]):print(k,flush=True)
