import struct, zlib, sys

class Node:
    __slots__=("name","props","children")
    def __init__(s,n): s.name=n; s.props=[]; s.children=[]

def read_prop(d,o):
    t=chr(d[o]); o+=1
    if t=='Y': return struct.unpack_from('<h',d,o)[0],o+2
    if t=='C': return d[o]!=0,o+1
    if t=='I': return struct.unpack_from('<i',d,o)[0],o+4
    if t=='F': return struct.unpack_from('<f',d,o)[0],o+4
    if t=='D': return struct.unpack_from('<d',d,o)[0],o+8
    if t=='L': return struct.unpack_from('<q',d,o)[0],o+8
    if t in 'fdilb':
        n,enc,clen=struct.unpack_from('<III',d,o); o+=12
        raw=d[o:o+clen]; o+=clen
        if enc==1: raw=zlib.decompress(raw)
        fmt={'f':'f','d':'d','i':'i','l':'q','b':'?'}[t]
        sz=struct.calcsize(fmt)
        return ('arr',fmt,n,raw),o
    if t in 'SR':
        n=struct.unpack_from('<I',d,o)[0]; o+=4
        raw=d[o:o+n]; o+=n
        return (raw.decode('latin1') if t=='S' else raw),o
    raise ValueError(t)

def read_node(d,o):
    end,np,pl,nl=struct.unpack_from('<IIIB',d,o); o+=13
    if end==0: return None,o
    name=d[o:o+nl].decode(); o+=nl
    n=Node(name)
    for _ in range(np):
        p,o=read_prop(d,o); n.props.append(p)
    while o<end:
        c,o=read_node(d,o)
        if c is None: break
        n.children.append(c)
    return n,end

def parse(path):
    d=open(path,'rb').read()
    o=27
    root=Node('root')
    while o<len(d):
        n,o=read_node(d,o)
        if n is None: break
        root.children.append(n)
    return root

def arr(p):
    import numpy as np
    _,fmt,n,raw=p
    return np.frombuffer(raw,dtype={'f':'<f4','d':'<f8','i':'<i4','q':'<i8','?':'?'}[fmt])
def find(n,name): return [c for c in n.children if c.name==name]
