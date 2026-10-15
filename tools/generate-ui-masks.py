"""Generate antialiased nine-slice geometry masks; no baked colors or animation frames.
Minecraft stretches the center/edges, so a scrollbar never tiles the end caps.
"""
import json, math
from pathlib import Path
from PIL import Image

out=Path(__file__).resolve().parents[1]/'src/main/resources/assets/sanctuary_orbs/textures/gui/sprites/glass'
out.mkdir(parents=True,exist_ok=True)
for radius in range(1,11):
    size=radius*2+4
    for border in (False,True):
        im=Image.new('RGBA',(size*4,size*4))
        pixels=[]
        for y in range(size*4):
            for x in range(size*4):
                qx=abs((x+.5)/4-size/2)-(size/2-radius)
                qy=abs((y+.5)/4-size/2)-(size/2-radius)
                distance=math.hypot(max(qx,0),max(qy,0))+min(max(qx,qy),0)-radius
                alpha=max(0,min(1,.5-distance*4))
                if border: alpha*=max(0,min(1,(distance+1)*4+.5))
                pixels.append((255,255,255,round(alpha*255)))
        im.putdata(pixels)
        file=out/f'{"border" if border else "fill"}_{radius}.png'
        im.save(file)
        file.with_suffix('.png.mcmeta').write_text(json.dumps({'gui':{'scaling':{
            'type':'nine_slice','width':size,'height':size,'border':radius+1,'stretch_inner':True
        }}})+'\n')

