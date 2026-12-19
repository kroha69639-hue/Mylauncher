import numpy as np
def write_bin(path,P,N,C,A,idx,extra=None):
    # non-indexed triangles, stride 10 little endian
    v=np.concatenate([P[idx],N[idx],C[idx],A[idx][:,None]],axis=1).astype(np.float32); open(path,'wb').write(v.tobytes())
