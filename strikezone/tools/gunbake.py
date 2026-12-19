import sys,struct; sys.path.insert(0,'/tmp/g')
from gun import *
from dump import write_bin
GROUP={'Black':0,'Black2':0,'DarkMetal':0,'Metal':1,'LightMetal':1,'Wood':2,'DarkWood':2}
GRIPG=2
def bake(name,length,gripC):
    ps=load(name); allp=np.concatenate([p[1] for p in ps]); L=allp[:,0].max()-allp[:,0].min(); s=length/L
    gp=np.concatenate([p[1] for p in ps if GROUP[p[0]]==GRIPG])[:,:2]
    C=gp.mean(0); u,sv,vt=np.linalg.svd(gp-C,full_matrices=False); ax=vt[0]
    if ax[1]>0: ax=-ax                   # ось хвата вниз
    # угол: направление вниз (dx,dy) в плоскости x(вперёд)-y(вверх); наш z' = -x
    dy=ax[1]; dz=-ax[0]; tilt=np.degrees(np.arctan2(-dz,-dy)); proj=(gp-C)@ax; glen=(proj.max()-proj.min())*s
    # перпендикуляр к оси — глубина хвата
    perp=np.array([-ax[1],ax[0]]); gdep=((gp-C)@perp); gdep=(gdep.max()-gdep.min())*s
    gw=(np.concatenate([p[1] for p in ps if GROUP[p[0]]==GRIPG])[:,2]); gw=(gw.max()-gw.min())*s
    # центр хвата -> gripC (y,z) в кадре оружия
    V=[];Nn=[];I=[];off=0
    for name_,pos,nor,idx in ps:
        gx,gy,gz=pos[:,0],pos[:,1],pos[:,2]
        P=np.stack([gz*s,(gy-C[1])*s+gripC[0],-(gx-C[0])*s+gripC[1]],1)
        N=np.stack([nor[:,2],nor[:,1],-nor[:,0]],1)
        V.append(np.concatenate([P,N,np.zeros((len(P),3)),np.full((len(P),1),GROUP[name_]/10.0)],1)); I.append(idx+off); off+=len(P)
    V=np.concatenate(V); I=np.concatenate(I)
    # верх хвата и центр
    d=np.array([0.0,-np.cos(np.radians(tilt)),-np.sin(np.radians(tilt))]); cen=np.array([0,gripC[0],gripC[1]])
    top=cen-d*(glen/2)
    info=dict(tilt=tilt,len=glen,w=gw,d=gdep,top_y=top[1],top_z=top[2],s=s)
    # дуло: макс по -z
    mz=V[:,2].argmin(); info['muzzle']=(V[mz,1],V[mz,2])
    return V,I,info
PAL={0:(0.14,0.14,0.16),1:(0.55,0.58,0.62),2:(0.34,0.2,0.1)}
if __name__=='__main__':
    for nm,ln,gc in (('q-guns50-pistol-1',0.19,(-0.03,0.03)),('q-guns50-revolver-1',0.21,(-0.03,0.03))):
        V,I,info=bake(nm,ln,gc); print(nm,{k:(np.round(v,3) if not isinstance(v,tuple) else np.round(v,3)) for k,v in info.items()}, len(V),len(I)//3)
        C=np.array([PAL[int(round(a*10))] for a in V[:,9]]); write_bin('/tmp/h/'+nm[-8:].replace('-','')+'.bin',V[:,:3],V[:,3:6],C,np.ones(len(V)),I)

# ---- экспорт: группы: 0 тёмный, 1 корпус(body), 2 дерево, 3 акцент
MAPS={'q-guns50-pistol-1':{'Black':1,'Black2':0,'DarkMetal':0,'Metal':3,'DarkWood':2},
      'q-guns50-revolver-1':{'Metal':1,'LightMetal':3,'Wood':2}}
def export():
    import gun as G_
    out=[];infos=[]
    for nm,ln,gc in (('q-guns50-pistol-1',0.19,(-0.03,0.03)),('q-guns50-revolver-1',0.21,(-0.03,0.03))):
        g=G_.load(nm); allp=np.concatenate([p[1] for p in g]); 
        V,I,info=bake(nm,ln,gc)
        # перекодировать группы по MAPS: в bake группа шла из GROUP по имени материала; пересчитаем
        off=0
        for name_,pos,nor,idx in g:
            V[off:off+len(pos),6]=MAPS[nm][name_]; off+=len(pos)
        V[:,7]=0; V[:,8]=0; V[:,9]=1.0
        out.append((V.astype('>f4'),I.astype('>u2'))); infos.append((nm,info))
    with open('/home/claude/mylauncher/strikezone/app/src/main/assets/guns.bin','wb') as f:
        f.write(struct.pack('>ii',0x535A4732,len(out)))
        for V,I in out: f.write(struct.pack('>ii',len(V),len(I))); f.write(V.tobytes()); f.write(I.tobytes())
    for nm,i in infos: print(nm,{k:(np.round(v,4).tolist()) for k,v in i.items()})
