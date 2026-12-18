"""Build the seed in a 0.5 model-unit voxel grid. Python 3 + Pillow + NumPy."""
from pathlib import Path
import json, math
import numpy as np
from PIL import Image,ImageDraw,ImageFont,ImageFilter
ROOT=Path(__file__).resolve().parent
palette="134538 20603b 358340 55a835 83ce31 abe432 d9f849 fff068 fffa9c ffffde".split()
colors=np.array([list(bytes.fromhex(c)) for c in palette])
bones={}
def box(b,x,y,z,w,h,d,shade):
    bones.setdefault(b,[]).append((x,y,z,w,h,d,shade))

# Faceted, stepped seed. Coordinates are measured from the bottom.
def flesh(x,y,z,face):
    u=min(abs(x),abs(z))
    t=abs(y-8)
    a=2*u+t
    c=9 if a<=2 else 8 if a<=4 else 7 if a<=5 else 6 if a<=7 else 5
    if y<=4:c=min(c,y+1)
    if y>=12:c=min(c,6)
    if face=='up':c=min(8,c+1)
    if face=='down':c=max(2,c-2)
    return c

for y,h,r,s in [(1,2,4,3),(3,2,5,3),(5,6,6,4),(11,2,5,3),(13,1,4,2),(14,1,2,2)]:
    box("seed",-r,y,-s,2*r,h,2*s,flesh)
    if r>s:
        for z in [-r,s]:box("seed",-s,y,z,2*s,h,r-s,flesh)

def leaf(x,y,z,face):
    a,b=sorted([abs(x),abs(z)])
    c=1+min(4,y//2)
    if a==b:c+=1
    if max(abs(x),abs(z))>=6 and y<8:c-=1
    if a<2 and y>2:c+=1
    if face=='up':c+=1
    if face=='down':c-=1
    return max(0,min(6,c))
box("calyx",-2,0,-2,4,1,4,leaf)
# Four diagonal sepals, each tip curls away from the seed.
for i,(sx,sz) in enumerate([(1,1),(-1,1),(-1,-1),(1,-1)]):
    b='sepal_'+str(i+1)
    for y,h,a,r in [(1,1,1,4),(2,2,2,5),(4,2,3,6),(6,2,4,6),(8,2,5,7),(10,1,6,7)]:
        box(b,a if sx>0 else -r,y,a if sz>0 else -r,r-a,h,r-a,leaf)
    for y,h,w,r in [(1,1,2,5),(2,1,3,5),(3,1,4,6),(4,1,4,6),(5,1,4,7),(6,1,3,7)]:
        for a in [-w,w-(1 if y>=5 else 2)] if y>=3 else [-w]:
            length=(1 if y>=5 else 2) if y>=3 else w*2
            x,z,dx,dz=a,-r,length,1
            for turn in range(i):x,z,dx,dz=-z-dz,x,dz,dx
            box('calyx',x,y,z,dx,h,dz,leaf)
# Crown leaves
def sprout(x,y,z,face):
    c=2+int((y-14)//2)+(face=='up')+(abs(z)<1 and y>15)
    return min(7, c if face!='down' else c-1)
for x,y,z,w,h,d in [(-1,15,-1,2,2,2),(-3,16,-2,2,2,4),(-5,17,-2,2,2,4),(-6,18,-1,1,2,2),
                     (1,15,-1,2,2,2),(3,16,-2,2,2,4),(5,17,-1,1,1,2)]:
    box('sprout',x,y,z,w,h,d,sprout)
# Partition intersecting pieces into disjoint solids before baking their UVs.
cells={}
for name in ['seed','calyx','sepal_1','sepal_2','sepal_3','sepal_4','sprout']:
    for x,y,z,w,h,d,shade in bones[name]:
        for i,j,k in np.ndindex(w,h,d):
            cells[(x+i,y+j,z+k)]=(name,shade)
surface=cells.copy()
bones={}
while cells:
    x,y,z=min(cells,key=lambda t:(t[1],t[2],t[0]))
    name,shade=cells[x,y,z]
    if name!='sprout':name='pod'
    def same(i,j,k):
        a=cells.get((x+i,y+j,z+k))
        return a and ((a[0]=='sprout')==(name=='sprout'))
    w=h=d=1
    while same(w,0,0):w+=1
    while all(same(i,0,d) for i in range(w)):d+=1
    while all(same(i,h,k) for i in range(w) for k in range(d)):h+=1
    for i,j,k in np.ndindex(w,h,d):del cells[x+i,y+j,z+k]
    box(name,x,y,z,w,h,d,shade)
# UV strips are shared by faces with identical texels.
tex=Image.new('RGBA',(64,64))
cache={}
tx=ty=th=0
def uv(p):
    global tx,ty,th
    h,w=p.shape
    key=(w,h,p.tobytes())
    if key not in cache:
        if tx+w>64:tx=0;ty+=th;th=0
        assert ty+h<=64
        tex.paste(Image.fromarray(colors[p].astype('uint8')),(tx,ty))
        cache[key]=dict(uv=[tx,ty],uv_size=[w,h])
        tx+=w;th=max(th,h)
    return cache[key]
faces=[]
geo=dict(description=dict(identifier='geometry.giaction.dendro_core',texture_width=64,texture_height=64,
    visible_bounds_width=1.4,visible_bounds_height=1.4,visible_bounds_offset=[0,.31,0]),bones=[dict(name='root',pivot=[0,0,0])])
for name,boxes in bones.items():
    cubes=[]
    geo['bones'].append(dict(name=name,parent='root',pivot=[0,7.5 if name=='sprout' else 0,0],cubes=cubes))
    for x,y,z,w,h,d,shader in boxes:
        sides={}
        cubes.append(dict(origin=[x/2,y/2,z/2],size=[w/2,h/2,d/2],uv=sides))
        for side,axis,sign,U,V in [('north',2,-1,1,-2),('south',2,1,-1,-2),('east',0,1,3,-2),
                                  ('west',0,-1,-3,-2),('up',1,1,1,-3),('down',1,-1,1,3)]:
            size=np.array([w,h,d])
            start=np.array([x,y,z])
            normal=np.eye(3,dtype=int)[axis]*sign
            if sign>0:start[axis]+=size[axis]
            u,v=[np.eye(3,dtype=int)[abs(k)-1]*np.sign(k) for k in (U,V)]
            start+=size*((u+v)<0)
            grid=np.empty((abs(size@v),abs(size@u)),dtype=np.uint8)
            visible=False
            for j,i in np.ndindex(grid.shape):
                pt=start+(i+.5)*u+(j+.5)*v
                key=tuple(np.floor(pt-.5*normal).astype(int))
                if tuple(np.floor(pt+.5*normal).astype(int)) not in surface:visible=True
                grid[j,i]=surface[key][1](*pt,side)
            if not visible:continue
            sides[side]=uv(grid)
            faces.append((start,u,v,normal,grid))
(ROOT/'dendro_core.geo.json').write_text(json.dumps({'format_version':'1.12.0','minecraft:geometry':[geo]},indent=2))
tex.save(ROOT/'dendro_core.png')
print(sum(len(b) for b in bones.values()),len(faces),ty+th)
