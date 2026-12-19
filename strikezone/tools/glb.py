import json,struct,io,numpy as np
from PIL import Image
CT={5120:np.int8,5121:np.uint8,5122:np.int16,5123:np.uint16,5125:np.uint32,5126:np.float32}
NC={'SCALAR':1,'VEC2':2,'VEC3':3,'VEC4':4,'MAT4':16,'MAT3':9}
class G:
    def __init__(s,path):
        f=open(path,'rb').read(); l=struct.unpack('<I',f[12:16])[0]; s.j=json.loads(f[20:20+l]); s.b=f[20+l+8:]
        s.n=s.j['nodes']; s.par={}
        for i,n in enumerate(s.n):
            for c in n.get('children',[]): s.par[c]=i
    def acc(s,i):
        a=s.j['accessors'][i]; bv=s.j['bufferViews'][a['bufferView']]; dt=CT[a['componentType']]; nc=NC[a['type']]
        off=bv.get('byteOffset',0)+a.get('byteOffset',0); cnt=a['count']; st=bv.get('byteStride',0)
        isz=np.dtype(dt).itemsize*nc
        if st and st!=isz:
            raw=np.frombuffer(s.b,dtype=np.uint8,count=st*cnt,offset=off).reshape(cnt,st)[:,:isz].copy()
            return raw.view(dt).reshape(cnt,nc)
        return np.frombuffer(s.b,dtype=dt,count=cnt*nc,offset=off).reshape(cnt,nc)
    def image(s,i):
        im=s.j['images'][i]; bv=s.j['bufferViews'][im['bufferView']]; o=bv.get('byteOffset',0)
        return Image.open(io.BytesIO(s.b[o:o+bv['byteLength']])).convert('RGB')
def trs(n):
    if 'matrix' in n: return np.array(n['matrix'],dtype=np.float64).reshape(4,4).T
    t=n.get('translation',[0,0,0]); q=n.get('rotation',[0,0,0,1]); sc=n.get('scale',[1,1,1])
    return compose(t,q,sc)
def q2m(q):
    x,y,z,w=q; n=np.sqrt(x*x+y*y+z*z+w*w); x,y,z,w=x/n,y/n,z/n,w/n
    return np.array([[1-2*(y*y+z*z),2*(x*y-z*w),2*(x*z+y*w)],[2*(x*y+z*w),1-2*(x*x+z*z),2*(y*z-x*w)],[2*(x*z-y*w),2*(y*z+x*w),1-2*(x*x+y*y)]])
def compose(t,q,s):
    M=np.eye(4); M[:3,:3]=q2m(q)*np.array(s)[None,:]; M[:3,3]=t; return M
