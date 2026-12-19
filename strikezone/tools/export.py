import sys,struct; sys.path.insert(0,'/tmp/g')
from build import *
out=[]
for cls in range(4):
    for fr in range(9):
        P,p,n,pv,nv=make(cls,fr)
        V=np.concatenate([p,pv]); N=np.concatenate([n,nv]); C=np.concatenate([col,colv*0.3]); A=np.concatenate([alpha,np.full(len(pv),0.85)])
        I=np.concatenate([m0['idx'],mv['idx']+len(p)])
        v=np.concatenate([V,N,C,A[:,None]],axis=1).astype('>f4')
        out.append((len(V),I.astype('>u2'),v))
        print(cls,fr,len(V),end=' | ')
with open('/home/claude/mylauncher/strikezone/app/src/main/assets/bodies.bin','wb') as f:
    f.write(struct.pack('>ii',0x535A4D32,len(out)))
    for nv,I,v in out: f.write(struct.pack('>ii',nv,len(I))); f.write(v.tobytes()); f.write(I.tobytes())
