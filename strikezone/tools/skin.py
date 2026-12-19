from glb import *
import numpy as np
P='/home/claude/mrdoob/three.js/examples/models/gltf/Soldier.glb'
g=G(P)
nodes=g.n; N=len(nodes); name=[n.get('name') for n in nodes]; idx={n:i for i,n in enumerate(name)}
def world(local):  # local: list of 4x4
    W=[None]*N
    def rec(i):
        if W[i] is not None: return W[i]
        p=g.par.get(i); W[i]=(rec(p)@local[i]) if p is not None else local[i]; return W[i]
    for i in range(N): rec(i)
    return W
rest=[trs(n) for n in nodes]
def load_prim(mi):
    p=g.j['meshes'][mi]['primitives'][0]; a=p['attributes']
    return dict(pos=g.acc(a['POSITION']).astype(np.float64),nor=g.acc(a['NORMAL']).astype(np.float64),uv=g.acc(a['TEXCOORD_0']).astype(np.float64),
        jt=g.acc(a['JOINTS_0']).astype(int),wt=g.acc(a['WEIGHTS_0']).astype(np.float64),idx=g.acc(p['indices']).reshape(-1).astype(int))
def skin_data(si):
    s=g.j['skins'][si]; return s['joints'],g.acc(s['inverseBindMatrices']).reshape(-1,4,4).transpose(0,2,1).astype(np.float64)
def skin(mesh,si,W):
    joints,ibm=skin_data(si)
    M=np.stack([W[j]@ibm[k] for k,j in enumerate(joints)])           # (J,4,4)
    jt,wt=mesh['jt'],mesh['wt']; pos=mesh['pos']; nor=mesh['nor']
    A=np.einsum('nk,nkab->nab',wt,M[jt])                               # blended matrix per vertex
    p=np.einsum('nab,nb->na',A[:,:3,:3],pos)+A[:,:3,3]
    n=np.einsum('nab,nb->na',A[:,:3,:3],nor); n/=np.linalg.norm(n,axis=1,keepdims=True)+1e-9
    return p,n
tex=np.asarray(g.image(1)).astype(np.float64)/255.0
def sample(uv):
    h,w,_=tex.shape; x=uv[:,0]*w-0.5; y=uv[:,1]*h-0.5
    x0=np.floor(x).astype(int); y0=np.floor(y).astype(int); fx=(x-x0)[:,None]; fy=(y-y0)[:,None]
    def t(xx,yy): return tex[np.clip(yy,0,h-1),np.clip(xx,0,w-1)]
    return (t(x0,y0)*(1-fx)*(1-fy)+t(x0+1,y0)*fx*(1-fy)+t(x0,y0+1)*(1-fx)*fy+t(x0+1,y0+1)*fx*fy)
