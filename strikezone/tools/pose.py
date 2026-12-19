import sys; sys.path.insert(0,'/tmp/g')
from skin import *
I3=np.eye(3)
def Rw(W,i): M=W[i][:3,:3]; return M/np.linalg.norm(M[:,0])
def pos(W,n): return W[idx[n]][:3,3].copy()
def unit(v): return v/(np.linalg.norm(v)+1e-12)
def rot_between(a,b):
    a=unit(a); b=unit(b); c=float(a@b)
    if c>0.999999: return I3.copy()
    if c<-0.999999:
        ax=unit(np.cross(a,[1,0,0]) if abs(a[0])<0.9 else np.cross(a,[0,1,0])); return axang(ax,np.pi)
    v=np.cross(a,b); s=np.linalg.norm(v); k=np.array([[0,-v[2],v[1]],[v[2],0,-v[0]],[-v[1],v[0],0]])
    return I3+k+k@k*((1-c)/(s*s))
def axang(ax,th):
    ax=unit(ax); k=np.array([[0,-ax[2],ax[1]],[ax[2],0,-ax[0]],[-ax[1],ax[0],0]]); return I3+np.sin(th)*k+(1-np.cos(th))*(k@k)
class Pose:
    def __init__(s): s.L=[m.copy() for m in rest]; s.W=world(s.L)
    def upd(s): s.W=world(s.L)
    def set_world_rot(s,n,Rnew):
        j=idx[n]; p=g.par.get(j); Rp=Rw(s.W,p) if p is not None else I3
        ls=np.linalg.norm(s.L[j][:3,0]); s.L[j][:3,:3]=(Rp.T@Rnew)*ls; s.upd()
    def rotate(s,n,Rd): s.set_world_rot(n,Rd@Rw(s.W,idx[n]))
    def aim(s,n,child,target_dir):
        cur=pos(s.W,child)-pos(s.W,n); s.rotate(n,rot_between(cur,target_dir))
    def ik_arm(s,side,Tw,pole):
        a,f,h=[f'mixamorig:{side}{x}' for x in ('Arm','ForeArm','Hand')]
        S=pos(s.W,a); E=pos(s.W,f); H=pos(s.W,h); l1=np.linalg.norm(E-S); l2=np.linalg.norm(H-E)
        d=np.linalg.norm(Tw-S); d=min(d,l1+l2-1e-3); u=unit(Tw-S); Tw=S+u*d
        aa=(l1*l1-l2*l2+d*d)/(2*d); hh=np.sqrt(max(l1*l1-aa*aa,1e-8)); pv=pole-(pole@u)*u
        E2=S+u*aa+unit(pv)*hh
        s.aim(a,f,E2-S); s.aim(f,h,Tw-pos(s.W,f))
    def hand_basis(s,side):
        h=f'mixamorig:{side}Hand'; R=Rw(rest_world,idx[h]); m1=pos(rest_world,f'mixamorig:{side}HandMiddle1')-pos(rest_world,h)
        fl=R.T@unit(m1); nl=R.T@np.array([0,-1.0,0]); return fl,nl
    def set_hand(s,side,fdes,ndes):
        fl,nl=s.hand_basis(side); nl=unit(nl-(nl@fl)*fl); nd=unit(ndes-(ndes@unit(fdes))*unit(fdes)); fd=unit(fdes)
        Bl=np.stack([fl,nl,np.cross(fl,nl)],axis=1); Bd=np.stack([fd,nd,np.cross(fd,nd)],axis=1)
        s.set_world_rot(f'mixamorig:{side}Hand',Bd@Bl.T)
        return fd,nd
    def curl(s,side,fd,nd,angles,thumb=0.0):
        ax=unit(np.cross(fd,nd))
        for fn in ('Index','Middle','Ring','Pinky'):
            for k,ang in zip((1,2,3),angles):
                n=f'mixamorig:{side}Hand{fn}{k}'; s.rotate(n,axang(ax,np.radians(ang)))
        for k,ang in zip((1,2,3),(thumb*0.5,thumb,thumb*0.8)): s.rotate(f'mixamorig:{side}HandThumb{k}',axang(ax,np.radians(ang)))
rest_world=world(rest)
# ---- анимация
def anim_sample(name,t):
    a=[x for x in g.j['animations'] if x['name']==name][0]; out={}
    for ch in a['channels']:
        sm=a['samplers'][ch['sampler']]; ts=g.acc(sm['input']).reshape(-1); vs=g.acc(sm['output']); path=ch['target']['path']; nd=ch['target']['node']
        T=ts[-1]; tt=t%T if T>0 else 0; k=np.searchsorted(ts,tt,side='right')-1; k=min(max(k,0),len(ts)-2); f=(tt-ts[k])/(ts[k+1]-ts[k]+1e-12)
        if path=='rotation':
            q0,q1=vs[k].astype(float),vs[k+1].astype(float)
            if q0@q1<0: q1=-q1
            q=q0*(1-f)+q1*f; out[(nd,path)]=q/np.linalg.norm(q)
        else: out[(nd,path)]=vs[k]*(1-f)+vs[k+1]*f
    return out,float(ts[-1])
def walk_duration(): return anim_sample('Walk',0)[1]
LEGN=['Hips','LeftUpLeg','LeftLeg','LeftFoot','LeftToeBase','RightUpLeg','RightLeg','RightFoot','RightToeBase']
def apply_legs(P,t):
    smp,_=anim_sample('Walk',t)
    for n in LEGN:
        i=idx['mixamorig:'+n]; M=P.L[i]; tr=smp.get((i,'translation')); q=smp.get((i,'rotation'))
        if q is not None: M[:3,:3]=q2m(q)*np.linalg.norm(M[:3,0])
        if tr is not None and n=='Hips': M[:3,3]=tr
    P.upd()
