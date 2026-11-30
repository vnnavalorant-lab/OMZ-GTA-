#!/usr/bin/env python3
"""
OMZ FBX -> .omzmodel converter (skinned mesh + baked skeletal animations).
Usage: python3 convert.py <animated.fbx> <out_dir> [--tex <png>] [--name <n>] [--tex-size N] [--target-tris N]
(by default the full mesh and the original texture resolution are kept)
"""
import sys, struct, os, argparse
import numpy as np
sys.path.insert(0, os.path.dirname(__file__))
from fbxparse import parse, find, arr

FBX_TICKS_PER_SEC = 46186158000
nm = lambda s: s.split('\x00')[0]

def rot_xyz(rx, ry, rz):
    rx, ry, rz = np.radians([rx, ry, rz])
    cx, sx, cy, sy, cz, sz = np.cos(rx), np.sin(rx), np.cos(ry), np.sin(ry), np.cos(rz), np.sin(rz)
    Rx = np.array([[1,0,0],[0,cx,-sx],[0,sx,cx]])
    Ry = np.array([[cy,0,sy],[0,1,0],[-sy,0,cy]])
    Rz = np.array([[cz,-sz,0],[sz,cz,0],[0,0,1]])
    return Rz @ Ry @ Rx   # FBX eEulerXYZ, column-vector convention

def local_matrix(t, r, s):
    M = np.eye(4)
    M[:3,:3] = rot_xyz(*r) @ np.diag(s)
    M[:3,3] = t
    return M

def mat_to_quat(R):
    # robust rotation-matrix -> quaternion (x,y,z,w), R must be pure rotation
    tr = np.trace(R)
    if tr > 0:
        S = np.sqrt(tr + 1.0) * 2
        w = 0.25 * S; x = (R[2,1]-R[1,2])/S; y = (R[0,2]-R[2,0])/S; z = (R[1,0]-R[0,1])/S
    elif R[0,0] > R[1,1] and R[0,0] > R[2,2]:
        S = np.sqrt(1.0 + R[0,0] - R[1,1] - R[2,2]) * 2
        w = (R[2,1]-R[1,2])/S; x = 0.25*S; y = (R[0,1]+R[1,0])/S; z = (R[0,2]+R[2,0])/S
    elif R[1,1] > R[2,2]:
        S = np.sqrt(1.0 + R[1,1] - R[0,0] - R[2,2]) * 2
        w = (R[0,2]-R[2,0])/S; x = (R[0,1]+R[1,0])/S; y = 0.25*S; z = (R[1,2]+R[2,1])/S
    else:
        S = np.sqrt(1.0 + R[2,2] - R[0,0] - R[1,1]) * 2
        w = (R[1,0]-R[0,1])/S; x = (R[0,2]+R[2,0])/S; y = (R[1,2]+R[2,1])/S; z = 0.25*S
    q = np.array([x,y,z,w]); return q/np.linalg.norm(q)

def load(fbx):
    r = parse(fbx)
    obj = find(r, 'Objects')[0]
    con = find(r, 'Connections')[0]
    by = {}
    for c in obj.children: by.setdefault(c.name, []).append(c)
    models = {m.props[0]: m for m in by['Model']}
    conns = [(c.props[0], c.props[1], c.props[2], c.props[3] if len(c.props) > 3 else None) for c in con.children]
    return r, obj, by, models, conns

def props70(node):
    return {p.props[0]: list(p.props[4:]) for p in find(node, 'Properties70')[0].children}

UV_WEIGHT = float(os.environ.get("OMZ_UV_WEIGHT", 24.0))

def decimate(verts, indices, target_tris, max_error=1.0, passes=12):
    """Quadric edge-collapse (meshoptimizer) keeping UVs/normals as part of the error metric.
    Only removes vertices (never creates new ones), so skin weights stay valid per kept vertex.
    Runs several passes because seams/borders can make a single pass stall above the target."""
    import ctypes
    from meshoptimizer._loader import lib      # pip install meshoptimizer
    # The Python wrapper doesn't declare argtypes for this function, so declare them here.
    f = lib.meshopt_simplifyWithAttributes
    P = ctypes.c_void_p; Z = ctypes.c_size_t
    f.argtypes = [P, P, Z, P, Z, Z, P, Z, P, Z, P, Z, ctypes.c_float, ctypes.c_uint, ctypes.POINTER(ctypes.c_float)]
    f.restype = Z
    opts = int(os.environ.get("OMZ_SIMPLIFY_OPTIONS", 0))   # meshopt option flags (8 = Prune: do NOT use, it deletes whole mesh here)
    w = np.array([0.5, 0.5, 0.5, UV_WEIGHT, UV_WEIGHT], dtype=np.float32)
    start = len(indices) // 3
    err = ctypes.c_float(0.0)
    for it in range(passes):
        pos = np.ascontiguousarray([v[0] for v in verts], dtype=np.float32)
        attrs = np.ascontiguousarray([list(v[1]) + list(v[2]) for v in verts], dtype=np.float32)   # normal(3) + uv(2)
        idx = np.ascontiguousarray(indices, dtype=np.uint32)
        dst = np.zeros(len(idx), dtype=np.uint32)
        n = f(dst.ctypes.data, idx.ctypes.data, len(idx), pos.ctypes.data, len(pos), pos.strides[0],
              attrs.ctypes.data, attrs.strides[0], w.ctypes.data, len(w), None, target_tris * 3,
              max_error, opts, ctypes.byref(err))
        dst = dst[:n]
        used = np.unique(dst)
        remap = np.full(len(verts), -1, dtype=np.int64); remap[used] = np.arange(len(used))
        verts = [verts[i] for i in used]
        done = n // 3 <= target_tris * 1.02 or n >= len(idx) * 0.995
        indices = remap[dst].tolist()
        if done: break
    print(f"decimated: {start} -> {len(indices)//3} triangles, {len(verts)} vertices ({it+1} pass(es), last error {err.value:.5f})")
    return verts, indices

def convert(fbx, outdir, tex=None, tex_size=0, fps=30, name='omz', target_tris=0, max_error=1.0):
    r, obj, by, models, conns = load(fbx)
    parent = {a: b for t, a, b, _ in conns if t == 'OO' and a in models and b in models}
    # ---- skeleton: only bones that have a skin cluster
    clusters = [d for d in by['Deformer'] if d.props[2] == 'Cluster']
    cl_bone = {}
    for t, a, b, _ in conns:
        if t == 'OO' and b in {c.props[0] for c in clusters} and a in models:
            cl_bone[b] = a        # cluster <- bone  (bone is source)
    # FBX connects Cluster -> Bone as OO(bone? ) ; handle both directions
    cl_ids = {c.props[0]: c for c in clusters}
    bone_cluster = {}
    for t, a, b, _ in conns:
        if t != 'OO': continue
        if a in cl_ids and b in models: bone_cluster[b] = cl_ids[a]
        if b in cl_ids and a in models: bone_cluster[a] = cl_ids[b]
    bone_ids = [i for i in models if i in bone_cluster]
    # order: parents before children
    ordered, seen = [], set()
    def visit(i):
        if i in seen or i not in bone_cluster: return
        if i in parent and parent[i] in bone_cluster: visit(parent[i])
        seen.add(i); ordered.append(i)
    for i in bone_ids: visit(i)
    idx_of = {i: k for k, i in enumerate(ordered)}
    names = [nm(models[i].props[1]) for i in ordered]
    par = [idx_of.get(parent.get(i), -1) for i in ordered]
    nb = len(ordered)
    print("bones:", nb)

    # armature (parent of root bone) global transform
    root_parent = parent[ordered[0]]
    pp = props70(models[root_parent])
    arm = local_matrix(pp['Lcl Translation'], pp['Lcl Rotation'], pp['Lcl Scaling'])

    # ---- animation curves
    curve_by_id = {c.props[0]: c for c in by['AnimationCurve']}
    node_by_id = {c.props[0]: c for c in by['AnimationCurveNode']}
    layer_ids = {c.props[0] for c in by['AnimationLayer']}
    stack_nodes = [s for s in by['AnimationStack']]
    # curve -> node (OP "d|X")
    node_curves = {}   # node id -> {'X':curve,...}
    node_target = {}   # node id -> (model id, 'Lcl Translation')
    node_layer = {}
    layer_stack = {}
    for t, a, b, p in conns:
        if t == 'OP' and a in curve_by_id and b in node_by_id:
            node_curves.setdefault(b, {})[p.split('|')[-1]] = curve_by_id[a]
        elif t == 'OP' and a in node_by_id and b in models:
            node_target[a] = (b, p)
        elif t == 'OO' and a in node_by_id and b in layer_ids:
            node_layer[a] = b
        elif t == 'OO' and a in layer_ids and b in {s.props[0] for s in stack_nodes}:
            layer_stack[a] = b

    def keys(curve):
        kt = arr(find(curve, 'KeyTime')[0].props[0]).astype(np.float64) / FBX_TICKS_PER_SEC
        kv = arr(find(curve, 'KeyValueFloat')[0].props[0]).astype(np.float64)
        return kt, kv

    def bind_global():
        G = [None]*nb
        for k, i in enumerate(ordered):
            p = props70(models[i])
            L = local_matrix(p['Lcl Translation'], p['Lcl Rotation'], p['Lcl Scaling'])
            G[k] = (arm if par[k] < 0 else G[par[k]]) @ L
        return G
    Grest = bind_global()
    # inverse bind from clusters (TransformLink is row-major/row-vector -> transpose)
    invbind = np.zeros((nb, 4, 4))
    maxerr = 0
    for k, i in enumerate(ordered):
        TL = arr(find(bone_cluster[i], 'TransformLink')[0].props[0]).reshape(4,4).T
        err = np.abs(TL - Grest[k]).max(); maxerr = max(maxerr, err)
        # Armature scale (0.01) is dropped from the baked bone matrices (pure rotation+translation in metres),
        # so remove it from the inverse bind as well: G' * (S * inv(TL)) == G * inv(TL)
        sa = np.linalg.norm(arm[:3,0]); S4 = np.diag([sa, sa, sa, 1.0])
        invbind[k] = S4 @ np.linalg.inv(TL)
    print("rest pose check (max |TransformLink - computed global|): %.6f" % maxerr)

    # ---- facing: 'headfront' bone sits in front of the head bone
    hf = names.index('headfront'); hd = names.index('mixamorig:Head')
    fwd = Grest[hf][:3,3] - Grest[hd][:3,3]; fwd[1] = 0
    ang = np.arctan2(fwd[0], fwd[2])        # angle of forward vector from +Z about +Y
    print("character forward vector (x,z):", np.round(fwd[[0,2]],4), " yaw-from-+Z (deg): %.1f" % np.degrees(ang))
    c, s = np.cos(-ang), np.sin(-ang)
    Rfix = np.eye(4); Rfix[0,0]=c; Rfix[0,2]=s; Rfix[2,0]=-s; Rfix[2,2]=c   # rotate about Y by -ang

    # ---- sample animations
    anims = []
    for st in stack_nodes:
        sname = nm(st.props[1]); sid = st.props[0]
        nodes = [n for n, l in node_layer.items() if layer_stack.get(l) == sid]
        chans = {}  # model id -> {'Lcl Translation': [3 x (t,v)], ...}
        tmax = 0
        for n in nodes:
            mid, prop = node_target[n]
            cs = node_curves.get(n, {})
            ch = []
            for ax in 'XYZ':
                if ax in cs:
                    kt, kv = keys(cs[ax]); tmax = max(tmax, kt.max()); ch.append((kt, kv))
                else: ch.append(None)
            chans.setdefault(mid, {})[prop] = ch
        nframes = int(round(tmax * fps)) + 1
        frames = np.zeros((nframes, nb, 7), dtype=np.float32)
        for f in range(nframes):
            t = f / fps
            G = [None]*nb
            for k, i in enumerate(ordered):
                p = props70(models[i])
                vals = {}
                for prop in ('Lcl Translation', 'Lcl Rotation', 'Lcl Scaling'):
                    v = list(p[prop])
                    ch = chans.get(i, {}).get(prop)
                    if ch:
                        for a in range(3):
                            if ch[a] is not None: v[a] = float(np.interp(t, ch[a][0], ch[a][1]))
                    vals[prop] = v
                L = local_matrix(vals['Lcl Translation'], vals['Lcl Rotation'], vals['Lcl Scaling'])
                G[k] = (arm if par[k] < 0 else G[par[k]]) @ L
            for k in range(nb):
                M = Rfix @ G[k]
                R = M[:3,:3]
                sc = np.cbrt(abs(np.linalg.det(R)))
                q = mat_to_quat(R / sc)
                frames[f, k, :4] = q; frames[f, k, 4:] = M[:3,3]
        anims.append((sname, frames))
        hip = frames[:, 0, 4:]
        print(f"anim {sname:16s} frames={nframes:3d} length={tmax:.3f}s hips drift xz=({hip[-1,0]-hip[0,0]:+.3f},{hip[-1,2]-hip[0,2]:+.3f}) hips y range=({hip[:,1].min():.3f},{hip[:,1].max():.3f})")

    # ---- mesh
    geom = by['Geometry'][0]
    V = arr(find(geom, 'Vertices')[0].props[0]).reshape(-1,3)
    PI = arr(find(geom, 'PolygonVertexIndex')[0].props[0])
    def layer(name, dname, iname):
        n = find(geom, name)[0]
        mp = nm(find(n, 'MappingInformationType')[0].props[0])
        rf = nm(find(n, 'ReferenceInformationType')[0].props[0])
        d = arr(find(n, dname)[0].props[0])
        ix = arr(find(n, iname)[0].props[0]) if rf == 'IndexToDirect' else None
        return mp, rf, d, ix
    nmp, nrf, ND, NI = layer('LayerElementNormal', 'Normals', 'NormalsIndex')
    ump, urf, UD, UI = layer('LayerElementUV', 'UV', 'UVIndex')
    ND = ND.reshape(-1,3); UD = UD.reshape(-1,2)
    print("normals:", nmp, nrf, " uv:", ump, urf)
    # polygons -> triangles (corner = index into PI)
    tris = []; poly = []
    for ci, v in enumerate(PI):
        poly.append(ci)
        if v < 0:
            for j in range(1, len(poly)-1): tris.append((poly[0], poly[j], poly[j+1]))
            poly = []
    corner_cp = np.where(PI < 0, ~PI, PI)
    def corner_attr(mp, D, I, ci):
        if mp == 'ByPolygonVertex': return D[I[ci]] if I is not None else D[ci]
        if mp == 'ByVertice': cp = corner_cp[ci]; return D[I[cp]] if I is not None else D[cp]
        raise ValueError(mp)
    # skin weights per control point
    infl = [[] for _ in range(len(V))]
    for k, i in enumerate(ordered):
        cl = bone_cluster[i]
        ix = arr(find(cl, 'Indexes')[0].props[0]) if find(cl, 'Indexes') else []
        wt = arr(find(cl, 'Weights')[0].props[0]) if find(cl, 'Weights') else []
        for a, w in zip(ix, wt): infl[a].append((float(w), k))
    uniq = {}; verts = []; indices = []
    for tri in tris:
        for ci in tri:
            cp = int(corner_cp[ci])
            n = corner_attr(nmp, ND, NI, ci); uv = corner_attr(ump, UD, UI, ci)
            key = (cp, round(float(n[0]),4), round(float(n[1]),4), round(float(n[2]),4), round(float(uv[0]),5), round(float(uv[1]),5))
            j = uniq.get(key)
            if j is None:
                j = len(verts); uniq[key] = j
                top = sorted(infl[cp], reverse=True)[:4]
                tw = sum(w for w, _ in top) or 1.0
                top = [(w/tw, b) for w, b in top] + [(0.0, 0)] * (4 - len(top))
                verts.append((V[cp], n, (float(uv[0]), 1.0 - float(uv[1])), top))
            indices.append(j)
    print("unique vertices:", len(verts), " triangles:", len(indices)//3)
    unweighted = sum(1 for v in verts if v[3][0][0] == 0)
    print("vertices without weights:", unweighted)
    if target_tris and len(indices)//3 > target_tris:
        verts, indices = decimate(verts, indices, target_tris, max_error)

    # ---- write binary (little endian)
    os.makedirs(outdir, exist_ok=True)
    out = bytearray()
    out += b'OMZ1'
    out += struct.pack('<iiii', nb, len(verts), len(indices), len(anims))
    def wstr(s):
        b = s.encode('utf8'); return struct.pack('<H', len(b)) + b
    for k in range(nb):
        out += wstr(names[k]); out += struct.pack('<i', par[k])
        out += struct.pack('<16f', *invbind[k].flatten())      # row-major 4x4, column-vector convention
    for p, n, uv, top in verts:
        out += struct.pack('<3f3f2f', *p, *n, *uv)
        out += struct.pack('<4B', *[b for _, b in top])
        out += struct.pack('<4f', *[w for w, _ in top])
    out += struct.pack('<%di' % len(indices), *indices)
    for sname, frames in anims:
        out += wstr(sname); out += struct.pack('<fi', float(fps), frames.shape[0])
        out += frames.astype('<f4').tobytes()
    path = os.path.join(outdir, name + '.omzmodel')
    open(path, 'wb').write(out)
    print("wrote", path, len(out)//1024, "KB")

    if tex:
        from PIL import Image
        import shutil
        Image.MAX_IMAGE_PIXELS = None
        tp = os.path.join(outdir, name + '.png')
        im = Image.open(tex)
        if not tex_size:
            # keep the original texture untouched (full resolution, lossless)
            if im.format == 'PNG' and im.mode == 'RGBA':
                shutil.copyfile(tex, tp)
            else:
                im.convert('RGBA').save(tp, optimize=True)
            print("wrote", tp, im.size, os.path.getsize(tp)//1024, "KB (original resolution)")
        else:
            im = im.convert('RGBA').resize((tex_size, tex_size), Image.LANCZOS)
            im.save(tp, optimize=True)
            print("wrote", tp, os.path.getsize(tp)//1024, "KB")
    return dict(names=names, par=par, invbind=invbind, verts=verts, indices=indices, anims=anims)

if __name__ == '__main__':
    ap = argparse.ArgumentParser()
    ap.add_argument('fbx'); ap.add_argument('out')
    ap.add_argument('--tex'); ap.add_argument('--tex-size', type=int, default=0, help='resize texture to NxN (0 = keep original resolution)')
    ap.add_argument('--name', default='omz', help='output file base name')
    ap.add_argument('--target-tris', type=int, default=0, help='decimate to about this many triangles (0 = keep all)')
    ap.add_argument('--max-error', type=float, default=1.0, help='decimation error cap (relative to model size); lower = safer, may stop above target')
    a = ap.parse_args()
    convert(a.fbx, a.out, a.tex, a.tex_size, name=a.name, target_tris=a.target_tris, max_error=a.max_error)
