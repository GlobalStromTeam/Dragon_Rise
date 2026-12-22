"""Extract actual roof, natural edge, and elevation data from the test-world chunks."""
from audit import *
from PIL import ImageColor
PALETTE=dict(axon.RGB)
PALETTE.update({'water':(62,132,167),'air':(0,0,0),'grass_block':(126,152,80),'grass':(120,146,72),
 'tall_grass':(143,161,82),'seagrass':(53,128,141),'sand':(222,197,148),'dirt':(134,103,77)})
def color(s):
    if 'water' in s or 'kelp' in s or 'seagrass' in s:return PALETTE['water']
    if s.endswith('leaves'):return (82,117,58)
    if s.endswith('grass') or 'flower' in s or 'fern' in s:return PALETTE['grass']
    return PALETTE.get(s,(130,142,89))
def plot(c):
    name=c['name']
    x,z,x2,z2=c['boundsXZ']
    ext=16
    w=300+ext*2
    h=256+ext*2
    img=np.zeros((h,w,3),dtype=float)
    elev=np.zeros((h,w),dtype=int)
    base=max(c['heights'])+46
    for j in range(h):
        for i in range(w):
            l,k=i+x-ext,j+z-ext
            t=base
            while t>=25:
                s=reader.block(l,t,k)
                if s not in ('air','cave_air','void_air'):break
                t-=1
            elev[j,i]=t
            img[j,i]=color(s)
    dy,dx=np.gradient(elev)
    shade=np.clip(1+.09*dx+.115*dy,.55,1.3)
    # Cast short shadows toward the southeast to reveal the roof lines.
    shadow=np.zeros_like(elev,dtype=float)
    for n in range(1,13):
        shadow[n:,n:]=np.maximum(shadow[n:,n:],elev[:-n,:-n]-elev[n:,n:]-n*1.45)
    shade*=np.where(shadow>0,.80,1.)
    img=(img*shade[:,:,None]).clip(0,255).astype('uint8')
    p=Image.fromarray(img).resize((w*6,h*6),Image.Resampling.NEAREST)
    p.save(OUT/'maps'/(name+'.png'))
    p.thumbnail((820,730),Image.Resampling.LANCZOS)
    p.save(WORK/(name+'_map.png'))
    print(name,'finished',flush=True)
if __name__=='__main__':
    (OUT/'maps').mkdir(exist_ok=True)
    reader.ROOT=WORK/('world'+sys.argv[1])/'world'
    for c in json.loads((OUT/'generation.json').read_text(encoding='utf8')):
        reader.chunk.cache_clear()
        plot(c)
