from model import *
def view(yaw,pitch,W,H,S,tint):
    a,b=np.radians([yaw,pitch])
    cam=np.array([np.sin(a)*np.cos(b),np.sin(b),-np.cos(a)*np.cos(b)])
    right=np.array([np.cos(a),0,np.sin(a)])
    mat=np.array([right,np.cross(cam,right),cam])
    depth=np.full((H,W),-1e6)
    pic=np.zeros((H,W,4),np.uint8)
    for p,u,v,n,grid in faces:
        if n@cam<.001:continue
        center=(mat@(p-[0,4,0]))*S+[W/2,H/2,0]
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
        light=.94+.06*n[1]-.05*n[0]-.02*n[2]
        pic[yy,xx,:3]=np.clip(color[:,None]*light*np.array(tint)/255,0,255)
        pic[yy,xx,3]=255
    return Image.fromarray(pic)

def render():
    W,H=1600,960
    j,i=np.mgrid[:H,:W]
    r=np.exp(-((i-394)**2+(j-436)**2)/132000)
    bg=Image.fromarray((np.array([13,17,24])+r[:,:,None]*[34,39,48]).astype('uint8'))
    d=ImageDraw.Draw(bg)
    def text(x,y,s,size,c='#edf2f8',face='msyhbd.ttc',anchor='lm'):
        d.text((x,y),s,font=ImageFont.truetype('C:/Windows/Fonts/'+face,size),fill=c,anchor=anchor)
    text(74,65,'GI ACTION    /    CRYSTALLIZE',25,'#aab9c9','bahnschrift.ttf')
    text(74,124,'结晶晶片',48)
    text(865,79,'元素染色预览',25)
    text(1324,82,'01    /    TINTS',20,'#aab9c9','bahnschrift.ttf')
    d.line((780,68,780,893),fill='#414953',width=2)
    d.line((856,498,1520,498),fill='#343e4b')
    def draw(x,y,s,tint,a=14,b=15):
        shadow=Image.new('L',bg.size)
        ImageDraw.Draw(shadow).ellipse((x-s*2,y+4.16*s,x+s*2,y+4.54*s),205)
        bg.paste('#020407',(0,0,W,H),shadow.filter(ImageFilter.GaussianBlur(.22*s)))
        obj=view(a,b,s*20,s*20,s*2,list(bytes.fromhex(tint))).resize((10*s,10*s),Image.Resampling.LANCZOS)
        bg.paste(obj,(x-5*s,y-5*s),obj)
    draw(401,477,76,'ffffff',12,14)
    for k,(ch,en,color) in enumerate([('火','PYRO','ef7938'),('水','HYDRO','4cc2f1'),('雷','ELECTRO','af8ec1'),('冰','CRYO','9fd6e3')]):
        x,y=1018+342*(k%2),273+k//2*402
        draw(x,y,34,color)
        text(x-56,y+183,ch,24,'#'+color)
        text(x-16,y+185,en,21,'#'+color,'bahnschrift.ttf')
    text(75,875,'纯灰度',24)
    text(208,877,'64 x 64 px',22,'#aab9c9','bahnschrift.ttf')
    text(510,875,'高度   0.50 m',24)
    bg.save(ROOT/'preview.png')
if __name__=='__main__':render()
