"""Isometric plates and dimensionally accurate flat editing copies."""
from blocks import *
from draw import axon
from PIL import Image
from nbtlib import List,Compound,Int,String,Long,LongArray
import litemapy,sys
axon.RGB[I]=(206,210,201)
def model(a):
    for x in range(WIDTH):
        for z in range(LENGTH):
            if (x,1,z) not in a.b:
                a.put(x,1,z,SA if a.r=='M' else GR)
            a.put(x,0,z,SS if a.r=='M' else S)
def export_lite(a,reg):
    pal=ex.native_palette(a,reg)
    keys={v:i for i,v in enumerate([AIR]+sorted(set(a.b.values())))}
    h=a.h
    array=np.zeros((h,LENGTH,WIDTH),np.uint8)
    tiles=List[Compound]()
    for (x,y,z),m in a.b.items():
        array[y,z,x]=keys[m]
        if m.startswith(('barrel','blast_furnace')):
            tiles.append(Compound(id=String('minecraft:'+state(m)[0]),Items=List[Compound](),**ex.xyz(x,y,z)))
    bits=max(2,(len(keys)-1).bit_length())
    raw=np.unpackbits(array.reshape((-1,1)),axis=1,bitorder='little')[:,:bits]
    vals=np.packbits(raw,bitorder='little')
    vals=np.pad(vals,(0,(-len(vals))%8)).view('<i8')
    size=ex.xyz(WIDTH,h,LENGTH)
    chunk=Compound(Position=ex.xyz(0,0,0),Size=size,BlockStatePalette=pal,BlockStates=LongArray(vals),TileEntities=tiles,
                   Entities=List[Compound](),PendingBlockTicks=List[Compound](),PendingFluidTicks=List[Compound]())
    meta=Compound(Name=String(a.cn+' / 300'),Author=String('Dragon Rise'),Description=String('Flat planning copy, terrain grading requires Forge.'),
        RegionCount=Int(1),TotalVolume=Int(array.size),TotalBlocks=Int(len(a.b)),EnclosingSize=size,TimeCreated=Long(ex.STAMP),TimeModified=Long(ex.STAMP))
    root=Compound(Version=Int(6),SubVersion=Int(1),MinecraftDataVersion=Int(3465),Metadata=meta,Regions=Compound({a.id:chunk}))
    path=OUT/'litematic'/(a.id+'.litematic')
    path.write_bytes(ex.data(root))
    view=litemapy.Schematic.load(str(path)).regions[a.id]
    assert len(view.tile_entities)==len(tiles)
    for (x,y,z),m in list(a.b.items())[::173]:assert view[x,y,z].to_nbt()==pal[keys[m]]
def run(r,reg):
    a=build(r)
    model(a)
    print(a.id,'model',len(a.b),flush=True)
    export_lite(a,reg)
    print(a.id,'lite',flush=True)
    missing={axon.key(m)[0] for m in a.b.values()}-axon.RGB.keys()
    assert not missing,missing
    im=axon.render(a,11)
    im.save(OUT/'views'/(a.id+'.png'))
    im.thumbnail((1120,800),Image.Resampling.LANCZOS)
    preview=Image.new('RGB',im.size,'#f4f3e9')
    preview.paste(im,(0,0),im)
    preview.save(WORK/(a.id+'.png'))
    print(a.id,'rendered',flush=True)
if __name__=='__main__':
    for n in ['views','litematic']:(OUT/n).mkdir(exist_ok=True,parents=True)
    reg=json.loads((ex.WORK/'generated/reports/blocks.json').read_text(encoding='utf8'))
    for r in (sys.argv[1:] or 'MEA'):run(r,reg)
