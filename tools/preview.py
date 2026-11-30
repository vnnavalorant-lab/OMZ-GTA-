import sys, struct, numpy as np
import matplotlib; matplotlib.use('Agg')
import matplotlib.pyplot as plt

def load(path):
    d = open(path,'rb').read(); o = 4
    nb, nv, ni, na = struct.unpack_from('<iiii', d, o); o += 16
    inv = np.zeros((nb,4,4)); 
    for k in range(nb):
        l = struct.unpack_from('<H', d, o)[0]; o += 2 + l
        o += 4
        inv[k] = np.array(struct.unpack_from('<16f', d, o)).reshape(4,4); o += 64
    P = np.zeros((nv,3)); N = np.zeros((nv,3)); UV = np.zeros((nv,2)); BI = np.zeros((nv,4),int); W = np.zeros((nv,4))
    for v in range(nv):
        f = struct.unpack_from('<8f', d, o); o += 32
        P[v]=f[:3]; N[v]=f[3:6]; UV[v]=f[6:]
        BI[v]=struct.unpack_from('<4B', d, o); o += 4
        W[v]=struct.unpack_from('<4f', d, o); o += 16
    I = np.frombuffer(d, '<i4', ni, o); o += 4*ni
    anims = {}
    for a in range(na):
        l = struct.unpack_from('<H', d, o)[0]; name = d[o+2:o+2+l].decode(); o += 2+l
        fps, nf = struct.unpack_from('<fi', d, o); o += 8
        fr = np.frombuffer(d, '<f4', nf*nb*7, o).reshape(nf, nb, 7); o += nf*nb*7*4
        anims[name] = (fps, fr)
    assert o == len(d), (o, len(d))
    return nb, inv, P, N, UV, BI, W, I, anims

def quat_mat(q):
    x,y,z,w = q
    return np.array([[1-2*(y*y+z*z), 2*(x*y-z*w), 2*(x*z+y*w)],
                     [2*(x*y+z*w), 1-2*(x*x+z*z), 2*(y*z-x*w)],
                     [2*(x*z-y*w), 2*(y*z+x*w), 1-2*(x*x+y*y)]])

def skin(model, frame):
    nb, inv, P, N, UV, BI, W, I, _ = model
    M = np.zeros((nb,4,4))
    for k in range(nb):
        G = np.eye(4); G[:3,:3] = quat_mat(frame[k,:4]); G[:3,3] = frame[k,4:]
        M[k] = G @ inv[k]
    out = np.zeros_like(P)
    Ph = np.c_[P, np.ones(len(P))]
    for j in range(4):
        out += W[:,j:j+1] * np.einsum('vij,vj->vi', M[BI[:,j]], Ph)[:, :3]
    return out

if __name__ == '__main__':
    m = load(sys.argv[1]); anims = m[8]
    rows = [('Idle_3', [0,100,200]), ('Walking',[0,8,16,24]), ('Running',[0,5,10,15]), ('Punch_Combo_1',[0,12,24,36,48,60])]
    fig, ax = plt.subplots(len(rows), 6, figsize=(18, 11))
    for r,(name, fs) in enumerate(rows):
        fps, fr = anims[name]
        for c in range(6):
            a = ax[r][c]; a.axis('off')
            if c >= len(fs): continue
            Pk = skin(m, fr[fs[c]])
            a.scatter(Pk[:,2], Pk[:,1], s=0.15, c='k')       # side view (z forward = right)
            a.set_xlim(-1,1); a.set_ylim(0,1.9); a.set_aspect('equal'); a.set_title(f"{name} f{fs[c]}", fontsize=8)
    plt.tight_layout(); plt.savefig(sys.argv[2], dpi=60)
    # bind-pose reproduction check: skin with identity => original positions?
    nb, inv, P = m[0], m[1], m[2]
    print("frames per anim:", {k:v[1].shape[0] for k,v in anims.items()})
    print("skinned bbox idle f0:", skin(m, anims['Idle_3'][1][0]).min(0).round(2), skin(m, anims['Idle_3'][1][0]).max(0).round(2))
