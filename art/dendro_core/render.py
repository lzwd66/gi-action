from model import *
def view(yaw,pitch,W,H,S):
    a,b=np.radians([yaw,pitch])
    cam=np.array([np.sin(a)*np.cos(b),np.sin(b),-np.cos(a)*np.cos(b)])
    right=np.array([np.cos(a),0,np.sin(a)])
    mat=np.array([right,np.cross(cam,right),cam])
    depth=np.full((H,W),-1e6)
    pic=np.zeros((H,W,4),np.uint8)
    for p,u,v,n,grid in faces:
        if n@cam<.001:continue
        center=(mat@(p-[0,10,0]))*S+[W/2,H/2,0]
        h,w=grid.shape
        A=mat@np.stack((u,v),axis=1)*S
        corners=np.array([center+A@[i,j] for i in (0,w) for j in (0,h)])
        x,y=np.maximum(0,np.floor(corners.min(0)[:2]).astype(int))
        X,Y=np.minimum([W,H],np.ceil(corners.max(0)[:2]).astype(int))
        if X<=x or Y<=y:continue
        j,i=np.mgrid[y:Y,x:X]
        du,dv=np.linalg.inv(A[:2])@np.array([i.ravel()+.5-center[0],j.ravel()+.5-center[1]])
        du,dv=du.reshape(i.shape),dv.reshape(i.shape)
        z=center[2]+A[2,0]*du+A[2,1]*dv
        ok=(du>=0)&(du<w)&(dv>=0)&(dv<h)&(depth[j,i]<z)
        yy,xx=j[ok],i[ok]
        depth[yy,xx]=z[ok]
        color=grid[dv[ok].astype(int),du[ok].astype(int)]
        light=.79+.19*n[1]-.10*n[0]-.1*n[2]
        pic[yy,xx,:3]=np.clip(colors[color]*np.where(color>=7,1,light)[:,None],0,255)
        pic[yy,xx,3]=255
    return Image.fromarray(pic)
def render():
    W,H=1600,940
    j,i=np.mgrid[:H,:W]
    r=np.exp(-((i-470)**2+(j-480)**2)/145000)+.45*np.exp(-((i-1250)**2+(j-480)**2)/210000)
    bg=Image.fromarray((np.array([9,20,23])+r[:,:,None]*[23,43,29]).astype('uint8'))
    d=ImageDraw.Draw(bg)
    def text(x,y,s,size,c='#e1f0df',face='msyhbd.ttc'):
        d.text((x,y),s,font=ImageFont.truetype('C:/Windows/Fonts/'+face,size),fill=c,anchor='lm')
    text(85,65,'GI ACTION    /    DENDRO CORE',25,'#c4ee69','bahnschrift.ttf')
    text(85,124,'草原核',49)
    text(1240,70,'01   /   MODEL STUDY',22,'#a3baae','bahnschrift.ttf')
    d.line((937,160,937,838),fill='#426053',width=2)
    for x,y,s,yaw,pitch in [(470,475,30,25,18),(1140,315,12,0,0),(1400,315,12,90,0),(1270,675,15,25,63)]:
        shade=Image.new('L',bg.size)
        ImageDraw.Draw(shade).ellipse((x-6*s,y+9.6*s,x+6*s,y+11.1*s),150)
        bg.paste('#050c0b',(0,0,W,H),shade.filter(ImageFilter.GaussianBlur(s*.62)))
        obj=view(yaw,pitch,s*48,s*48,s*2).resize((24*s,24*s),Image.Resampling.LANCZOS)
        bg.paste(obj,(x-12*s,y-12*s),obj)
    text(1109,480,'正面',23)
    text(1371,480,'侧面',23)
    text(1238,862,'俯视',23)
    text(89,866,'高度   0.625 m',25,'#ceec97')
    text(320,867,'10 / 16    BLOCK',21,'#97af9c','bahnschrift.ttf')
    bg.save(ROOT/'preview.png')
if __name__=='__main__': render()
