import sys; sys.path.insert(0,'/tmp/g')
from glb import *
D='/home/claude/touhid-hz/shooter-asset-library/assets/weapons/'
def load(name):
    g=G(D+name+'.glb'); parts=[]
    for ni,n in enumerate(g.n):
        if 'mesh' not in n: continue
        m=g.j['meshes'][n['mesh']]; M=trs(n)
        for p in m['primitives']:
            a=p['attributes']; pos=g.acc(a['POSITION']).astype(float); nor=g.acc(a['NORMAL']).astype(float) if 'NORMAL' in a else None
            idx=g.acc(p['indices']).reshape(-1).astype(int) if 'indices' in p else np.arange(len(pos))
            pos=pos@M[:3,:3].T+M[:3,3]
            parts.append((n.get('name'),pos,nor,idx))
    return parts
if __name__=='__main__':
    for nm in sys.argv[1:]:
        ps=load(nm); allp=np.concatenate([p[1] for p in ps]); print(nm,allp.min(0),allp.max(0))
        for name,pos,nor,idx in ps:
            print('  ',name,len(pos),pos.min(0).round(3),pos.max(0).round(3), 'nor' if nor is not None else 'NO NORMALS')
