"""Generate an eight-unit crystal shard and its single grayscale atlas."""
import math, json
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw, ImageFont, ImageFilter
ROOT=Path(__file__).resolve().parent
tex=Image.new('RGBA',(64,64))
faces=[]
bones=[dict(name='root',pivot=[0,0,0])]
cache={}
tx=ty=row=0
def uv(g):
    global tx,ty,row
    h,w=g.shape
    key=w,h,g.tobytes()
    if key not in cache:
        if tx+w>64:ty+=row;tx=row=0
        assert ty+h<=64
        tex.paste(Image.fromarray(g).convert('RGBA'),(tx,ty))
        cache[key]=dict(uv=[tx,ty],uv_size=[w,h])
        tx+=w;row=max(row,h)
    return cache[key]
def box(bone,center,dim,angle,shader):
    x,y,z=center
    origin=np.array(center)-np.array(dim)/2
    axis=1 if angle[1] else 2
    a=np.radians(angle[axis])
    R=np.eye(3)
    i,j=(axis+1)%3,(axis+2)%3
    R[i,i]=R[j,j]=math.cos(a)
    R[j,i]=math.sin(a);R[i,j]=-math.sin(a)
    sides={}
    simple=lambda ar:[round(float(x),6) for x in ar]
    bone['cubes'].append(dict(origin=simple(origin),size=simple(dim),pivot=center,rotation=angle,uv=sides))
    for side,k,sign,U,V in [('north',2,-1,1,-2),('south',2,1,-1,-2),('east',0,1,3,-2),
                           ('west',0,-1,-3,-2),('up',1,1,1,-3),('down',1,-1,1,3)]:
        n=np.eye(3)[k]*sign
        u,v=[np.eye(3)[abs(t)-1]*np.sign(t) for t in (U,V)]
        w,h=abs(u@dim),abs(v@dim)
        W,H=max(1,round(w*4)),max(1,round(h*4))
        g=np.array([[shader(side,(i+.5)/W,(j+.5)/H) for i in range(W)] for j in range(H)],dtype=np.uint8)
        sides[side]=uv(g)
        p=center+R@(n*dim[k]/2-u*w/2-v*h/2)
        faces.append((p,R@u*w/W,R@v*h/H,R@n,g))
def group(name,center):
    b=dict(name=name,parent='root',pivot=center,cubes=[])
    bones.append(b)
    return b
core=group('prism',[0,4,0])
# Horizontal diamond sections form a sharp ridge at all four compass points.
for y,h,r in [(0,.5,.32),(.5,.5,.62),(1,.5,.97),(1.5,.5,1.29),(2,.5,1.61),(2.5,.5,1.94),(3,2,2.21),(5,.5,1.94),(5.5,.5,1.61),(6,.5,1.29),(6.5,.5,.97),(7,.5,.62),(7.5,.5,.32)]:
    def crystal(side,u,v):
        if side=='up':return 249 if u+v<1 else 221
        if side=='down':return 103 if u+v<1 else 132
        # Alternating bright and dark facets. The reflected bands continue across tiers.
        bright=side in ('north','south')
        t=y+h*(1-v)
        d=1-u if bright else u
        value=(192 if bright else 111)+int((t-4)*8)
        if d<.13:value+=28
        if d>.84:value-=18
        if t>3.4+d*1.8:value+=28
        if t<3.4-d*1.5:value+=26
        if t<1.25:value+=35
        if 1.8<t+.95*d<2.1:value+=46
        if 5.25<t-1.55*d<5.65:value+=34
        # Inset kite, stepped rim and fine glints along each longitudinal ridge.
        f=abs(t-4)/1.85+d*2.45
        if f<.56:value=255
        elif f<.90:value=243 if bright else 210
        elif f<1.18:value=126 if bright else 78
        elif f<1.36:value=238
        if d<.09 and f>1.4:value=246
        if abs(t-4)<.15 and d<.72:value=250
        return max(60,min(value,255))
    box(core,[0,y+h/2,0],[r*math.sqrt(2),h,r*math.sqrt(2)],[0,45,0],crystal)
def jewel(side,u,v):
    if side=='up':return 255
    if side=='down':return 125
    if side in ('east','west'):return 170
    return (255 if u<v else 218) if u+v<1 else (180 if u<v else 130)
for name,x,y,z,w in [('left',-3.04,5.22,-.12,.8),('right',3.04,2.78,.12,.8)]:
    b=group(name,[x,y,z])
    box(b,[x,y,z],[w,w,w],[0,0,45],jewel)
desc=dict(identifier='geometry.giaction.crystal_shard',texture_width=64,texture_height=64,
          visible_bounds_width=1.1,visible_bounds_height=1.1,visible_bounds_offset=[0,.25,0])
if __name__=='__main__':
    (ROOT/'crystal_shard.geo.json').write_text(json.dumps({'format_version':'1.12.0','minecraft:geometry':[dict(description=desc,bones=bones)]},indent=2))
    tex.save(ROOT/'crystal_shard.png')
    print(len(faces)//6,ty+row)
