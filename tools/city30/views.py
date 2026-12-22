from cities import *
from PIL import Image
from draw import axon
from concurrent.futures import ProcessPoolExecutor
axon.RGB[I]=(206,210,201)
def render(r):
    a=make(r)
    im=axon.render(a,31)
    (OUT/'views').mkdir(exist_ok=True,parents=True)
    im.save(OUT/'views'/(a.id+'.png'))
    im.thumbnail((1140,840),Image.Resampling.LANCZOS)
    cover=Image.new('RGB',im.size,'#efefe5')
    cover.paste(im,(0,0),im)
    cover.save(WORK/(a.id+'_small.png'))
    return a.id,im.size
if __name__=='__main__':
    import sys
    WORK.mkdir(exist_ok=True,parents=True)
    with ProcessPoolExecutor(3) as pool:
        for resp in pool.map(render,sys.argv[1:] or 'MEA'):print(resp)
