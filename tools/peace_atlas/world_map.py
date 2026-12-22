"""Draw an overhead map from the saved blocks, with scaled town/camp footprints."""
from pathlib import Path
import json
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFont

import check_world as reader
from camps import axon

BASE = Path("art/peace_atlas")
LABELS = {"market":("非洲 · 热带草原","红土城","#ebaf85"),
          "oasis":("中东 · 沙漠","枣井城","#ebc879"),
          "elms":("欧洲 · 平原","榆钟城","#84d2be")}
COLORS=dict(axon.RGB)
COLORS.update(water=(61,135,166),grass=(132,158,81),grass_block=(116,149,74),
              sand=(227,205,156),tall_grass=(137,161,82),dirt=(133,103,77))
VOID={"air","cave_air","void_air"}


def topdown(c):
    cx,cy,cz=c["camp"]
    heights=np.zeros((168,200))
    rgb=np.zeros((168,200,3))
    for j in range(168):
        for i in range(200):
            for y in range(cy+33,cy-36,-1):
                name=reader.block(cx-100+i,y,cz-84+j)
                if name not in VOID:
                    heights[j,i]=y
                    rgb[j,i]=COLORS.get(name,(86,120,61) if name.endswith("leaves") else (142,149,95))
                    break
    dy,dx=np.gradient(heights)
    shade=np.clip(1+.095*dx+.125*dy,.57,1.28)
    for n in range(1,14):
        cast=(heights[:-n,:-n]-heights[n:,n:]-n*1.48)>0
        shade[n:,n:][cast]=np.minimum(shade[n:,n:][cast],.78-.012*(14-n))
    image=np.clip(rgb*shade[:,:,None],0,255).astype("uint8")
    return Image.fromarray(image).resize((600,504),Image.Resampling.NEAREST)


def make(n):
    reader.ROOT=Path("build/city300")/("world"+n)/"world"
    results=json.loads((BASE/"worldgen.json").read_text(encoding="utf8"))
    page=Image.new("RGB",(1944,1000),"#102c3b")
    draw=ImageDraw.Draw(page)
    def text(x,y,s,size,color="#f4f5ef",font="msyh",anchor="lt"):
        ext=".ttc" if "msyh" in font else ".ttf"
        draw.text((x,y),s,fill=color,font=ImageFont.truetype("C:/Windows/Fonts/"+font+ext,size),anchor=anchor)
    text(48,34,"维和营地  /  自然生成实测",46,font="msyhbd")
    text(1896,48,"JAVA 1.20.1    /    FORGE 47.4.0    /    SEED 0",25,"#a8c8d1","consolab","rt")
    draw.line((48,109,1896,109),fill="#416371",width=2)
    for ix,slug in enumerate(("market","oasis","elms")):
        c=next(c for c in results["camps"] if c["style"]==slug)
        x=48+624*ix
        title,town,accent=LABELS[slug]
        text(x,137,title,31,accent,"msyhbd")
        text(x+600,145,"/drcity camp "+slug,22,"#dce9ed","consola","rt")
        reader.chunk.cache_clear()
        page.paste(topdown(c),(x,198))
        tx,tz=c["town"]
        cx,_,cz=c["camp"]
        dx,dz=cx-tx,cz-tz
        # North is up. Scale both projected bounding boxes and their spacing
        # together to fit the locator inset, leaving out the earthwork fringe.
        u,v=min(-150,dx-84),min(-128,dz-68)
        w,h=max(150,dx+84),max(128,dz+68)
        scale=min(228/(w-u),138/(h-v))
        ax=x+125-scale*(u+w)/2
        az=806-scale*(v+h)/2
        def plot(px,pz):
            return (round(ax+px*scale),round(az+pz*scale))
        draw.line((*plot(0,0),*plot(dx,dz)),fill="#c6e0e6",width=2)
        draw.rectangle((*plot(-150,-128),*plot(150,128)),fill="#365565",outline="#85aab7",width=2)
        draw.rectangle((*plot(dx-84,dz-68),*plot(dx+84,dz+68)),fill=accent)
        text(*plot(0,0),"城",19,"#eef6fa","msyhbd","mm")
        text(*plot(dx,dz),"营",18,"#163441","msyhbd","mm")
        text(x+264,736,"距"+town+"  "+str(round(c["distance"]))+" 格",29,"#f4f5ef","msyhbd")
        text(x+264,794,f"X {cx}   Z {cz}",22,"#cde2e8","consola")
        text(x+264,841,f"{c['checkedBlocks']:,} 个方块核对一致",21,"#a8c8d1")
        print(slug,c["camp"],flush=True)
    draw.line((48,913,1896,913),fill="#416371",width=2)
    text(48,943,"上方为北  ·  俯视图取自测试存档，含营地外侧过渡地形。下方按比例标出城市和营地主体的相对位置。",21,"#b7d1da")
    text(1896,943,"DRAGON RISE    /    2.1.0",23,"#b7d1da","consolab","rt")
    page.save(BASE/"CampWorld.png")


if __name__=="__main__":
    make(sys.argv[1])
