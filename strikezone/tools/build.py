import sys; sys.path.insert(0,'/tmp/g')
from pose import *
from dump import *
m0=load_prim(0); mv=load_prim(1)
col0=sample(m0['uv']); colv=sample(mv['uv'])
lum=col0@np.array([0.3,0.55,0.15])
tint=(col0[:,0]>col0[:,2]*1.25)&(lum>0.30)
col=col0.copy(); gr=np.clip(0.30+0.9*lum,0.3,0.95)
col[tint]=gr[tint,None]
alpha=np.where(tint,0.99,1.0)
def unit3(*a): return unit(np.array(a,float))
# цели: (P_R, правая f,n, левая P_L,f,n, curlR, curlL)
PR={0:(0.07,1.36,-0.38),1:(0.13,1.25,-0.10),2:(0.13,1.25,-0.10),3:(0.17,1.20,-0.25)}
def targets(cls):
    pr=np.array(PR[cls]); 
    if cls==0:  return pr,unit3(0,-0.2,-1),unit3(-1,0,0), pr+np.array([-0.065,0,0]),unit3(0,-0.2,-1),unit3(1,0,0)
    if cls==1:  # Vector: передняя рукоять
        return pr,unit3(0,-0.35,-1),unit3(-1,0,0.2), pr+np.array([-0.04,-0.06,-0.265]),unit3(0.3,-0.2,-1),unit3(1,-0.3,0)
    if cls==2:  return pr,unit3(0,-0.35,-1),unit3(-1,0,0.2), pr+np.array([-0.03,-0.07,-0.30]),unit3(0.05,0.1,-1),unit3(0.35,1,0)
    return pr,unit3(0,-0.1,-1),unit3(-0.7,0.5,0), np.array([-0.26,0.95,-0.05]),unit3(0,-1,-0.1),unit3(1,0,0)
def make(cls,frame):
    P=Pose()
    if frame<8: apply_legs(P,frame/8*walk_duration())
    pr,fR,nR,pl,fL,nL=targets(cls)
    for side,pc,f,n,pole,crl in (('Right',pr,fR,nR,np.array([0.5,-1,0.5]),(60,75,50)),('Left',pl,fL,nL,np.array([-0.5,-1,0.5]),(60,75,50) if cls!=3 else (20,25,15))):
        tw=pc-0.08*f; P.ik_arm(side,tw,pole); fd,nd=P.set_hand(side,f,n); 
        # подтянуть запястье после поворота кисти
        tw=pc-0.08*fd; P.ik_arm(side,tw,pole); fd,nd=P.set_hand(side,f,n)
        P.curl(side,fd,nd,crl,thumb=25 if cls!=3 or side=='Right' else 10)
    p,n=skin(m0,0,P.W); pv,nv=skin(mv,1,P.W)
    return P,p,n,pv,nv
if __name__=='__main__':
    cls=int(sys.argv[1]); fr=int(sys.argv[2])
    P,p,n,pv,nv=make(cls,fr)
    allp=np.concatenate([p,pv]); alln=np.concatenate([n,nv]); allc=np.concatenate([col,colv*0.3]); alla=np.concatenate([alpha,np.full(len(pv),0.85)])
    idxs=np.concatenate([m0['idx'],mv['idx']+len(p)])
    write_bin('/tmp/h/sol.bin',allp+np.array([0.15,0,-0.3]),alln,allc,np.where(alla<0.9,1.0,alla),idxs)
    print('ok',p.min(0),p.max(0))
