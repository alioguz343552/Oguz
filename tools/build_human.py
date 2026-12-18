#!/usr/bin/env python3
"""Uygulamadaki gerçekçi 3D erkek modelini MakeHuman verilerinden üretir.

MakeHuman temel modeli, hedef şekilleri, iskeleti ve göz modeli CC0 lisanslıdır
(https://github.com/makehumancommunity/makehuman).

Kullanım:
  python3 tools/build_human.py /yol/makehuman/makehuman/data
Çıktı: models/man.json, models/man.bin, models/eye.png
"""
import json, math, os, struct, sys
from collections import defaultdict

DATA = sys.argv[1]
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'models')
os.makedirs(OUT, exist_ok=True)
SCALE = 0.1  # MakeHuman birimi desimetre → metre


def read_obj(path):
    vs, vts, faces = [], [], []
    group = None
    for line in open(path):
        if line.startswith('v '):
            vs.append([float(x) for x in line.split()[1:4]])
        elif line.startswith('vt '):
            vts.append([float(x) for x in line.split()[1:3]])
        elif line.startswith('g '):
            group = line.split(None, 1)[1].strip()
        elif line.startswith('f '):
            idx = [p.split('/') for p in line.split()[1:]]
            faces.append((group, [int(p[0]) - 1 for p in idx], [int(p[1]) - 1 if len(p) > 1 and p[1] else -1 for p in idx]))
    return vs, vts, faces


def read_target(path):
    d = {}
    for line in open(path):
        if line.startswith('#') or not line.strip():
            continue
        p = line.split()
        d[int(p[0])] = [float(p[1]), float(p[2]), float(p[3])]
    return d


def apply(base, targets):
    out = [v[:] for v in base]
    for t, w in targets:
        for i, d in t.items():
            out[i][0] += d[0] * w; out[i][1] += d[1] * w; out[i][2] += d[2] * w
    return out


base, uvs, faces = read_obj(os.path.join(DATA, '3dobjs/base.obj'))
T = lambda n: read_target(os.path.join(DATA, 'targets', n))
race = [(T(f'macrodetails/{r}-male-young.target'), 1 / 3) for r in ('african', 'asian', 'caucasian')]
avg = apply(base, race)
# thin and heavy: MakeHuman's weight targets plus body measurements, so the change is easy to see
thin = apply(avg, [(T('macrodetails/universal-male-young-averagemuscle-minweight.target'), 1.0),
                   (T('measure/measure-waist-circ-decr.target'), 0.6), (T('measure/measure-hips-circ-decr.target'), 0.4),
                   (T('measure/measure-thigh-circ-decr.target'), 0.5), (T('measure/measure-upperarm-circ-decr.target'), 0.5),
                   (T('measure/measure-calf-circ-decr.target'), 0.3), (T('stomach/stomach-pregnant-decr.target'), 0.4),
                   (T('head/head-fat-decr.target'), 0.6)])
heavy = apply(avg, [(T('macrodetails/universal-male-young-averagemuscle-maxweight.target'), 1.0),
                    (T('measure/measure-waist-circ-incr.target'), 1.0), (T('measure/measure-hips-circ-incr.target'), 0.6),
                    (T('measure/measure-thigh-circ-incr.target'), 0.8), (T('measure/measure-upperarm-circ-incr.target'), 0.8),
                    (T('measure/measure-calf-circ-incr.target'), 0.5), (T('measure/measure-neck-circ-incr.target'), 0.8),
                    (T('measure/measure-bust-circ-incr.target'), 0.4), (T('measure/measure-wrist-circ-incr.target'), 0.4),
                    (T('stomach/stomach-pregnant-incr.target'), 0.75), (T('bodyshapes/bodyshapes-elvs-man-apple.target'), 0.6),
                    (T('head/head-fat-incr.target'), 0.9),
                    (T('cheek/l-cheek-volume-incr.target'), 0.6), (T('cheek/r-cheek-volume-incr.target'), 0.6)])
smile = apply(avg, [(T('mouth/mouth-angles-up.target'), 1.0)])
frown = apply(avg, [(T('mouth/mouth-angles-down.target'), 0.8)])
shapes = [avg, thin, heavy, smile, frown]
MORPHS = ['thin', 'heavy', 'smile', 'frown']
NS = len(shapes)

# ---------- skeleton (reduced to the bones the app moves) ----------
skel = json.load(open(os.path.join(DATA, 'rigs/default.mhskel')))
joints = skel['joints']
def joint_pos(name, verts):
    ids = joints[name]
    return [sum(verts[i][k] for i in ids) / len(ids) for k in range(3)]

KEEP = ['root', 'spine05', 'spine04', 'spine03', 'spine02', 'spine01', 'neck01', 'neck02', 'neck03', 'head', 'jaw']
for s in ('L', 'R'):
    KEEP += [f'clavicle.{s}', f'shoulder01.{s}', f'upperarm01.{s}', f'upperarm02.{s}', f'lowerarm01.{s}', f'lowerarm02.{s}',
             f'wrist.{s}', f'pelvis.{s}', f'upperleg01.{s}', f'upperleg02.{s}', f'lowerleg01.{s}', f'lowerleg02.{s}', f'foot.{s}']
bones = skel['bones']
def kept(name):
    while name not in KEEP:
        name = bones[name]['parent']
    return name
order = [b for b in KEEP]
bidx = {b: i for i, b in enumerate(order)}
heads = {b: joint_pos(bones[b]['head'], avg) for b in order}
bone_out = []
for b in order:
    par = bones[b]['parent']
    par = kept(par) if par else None
    bone_out.append({'name': b, 'parent': bidx[par] if par else -1, 'head': [round(x * SCALE, 5) for x in heads[b]]})

# skin weights: merge removed bones into their kept parent, keep the 4 biggest
wfile = json.load(open(os.path.join(DATA, 'rigs/default_weights.mhw')))['weights']
vw = defaultdict(lambda: defaultdict(float))
for b, lst in wfile.items():
    k = bidx[kept(b)]
    for vi, w in lst:
        vw[vi][k] += w

# ---------- which faces to keep ----------
body_faces = [f for f in faces if f[0] == 'body']
eye_faces = [f for f in faces if f[0] in ('helper-l-eye', 'helper-r-eye')]

def dominant(vi):
    d = vw.get(vi)
    if not d:
        return None
    return order[max(d, key=d.get)]

SHIRT = {'spine04', 'spine03', 'spine02', 'spine01', 'clavicle.L', 'clavicle.R', 'shoulder01.L', 'shoulder01.R', 'neck01'}
SLEEVE = {'upperarm01.L', 'upperarm01.R'}
SHORTS = {'root', 'spine05', 'pelvis.L', 'pelvis.R', 'upperleg01.L', 'upperleg01.R'}
SHOES = {'foot.L', 'foot.R'}
eyeL = joint_pos('eye.L____head', avg); eyeR = joint_pos('eye.R____head', avg)
eye_y = (eyeL[1] + eyeR[1]) / 2; eye_z = (eyeL[2] + eyeR[2]) / 2
knee_y = heads['lowerleg01.L'][1]; thigh_y = heads['upperleg01.L'][1]
neck_y = heads['neck01'][1]
elbow_y = heads['lowerarm01.L'][1]; shoulder_y = heads['upperarm01.L'][1]
ankle_y = heads['foot.L'][1]

def centroid(f, verts):
    ids = f[1]
    return [sum(verts[i][k] for i in ids) / len(ids) for k in range(3)]

ARM = ('upperarm', 'lowerarm', 'wrist')
LEG = ('upperleg', 'lowerleg', 'foot')
HEADB = ('neck02', 'neck03', 'head', 'jaw')
def category(f):
    cats = []
    for vi in f[1]:
        d = dominant(vi) or 'root'
        cats.append('arm' if d.startswith(ARM) else 'leg' if d.startswith(LEG) else 'head' if d in HEADB else 'torso')
    return max(sorted(set(cats)), key=cats.count)

sh_pt = heads['upperarm01.L']; el_pt = heads['lowerarm01.L']
def arm_t(c):
    # 0 at the shoulder, 1 at the elbow
    sx = 1 if c[0] > 0 else -1
    a = [sh_pt[0] * sx, sh_pt[1], sh_pt[2]]; v = [el_pt[0] * sx - a[0], el_pt[1] - a[1], el_pt[2] - a[2]]
    L = sum(x * x for x in v)
    return sum((c[k] - a[k]) * v[k] for k in range(3)) / L

HEM_Y = thigh_y - 0.25          # shirt hangs a little below the hip joints
WAIST_Y = thigh_y + 1.0        # shorts' waistband (under the shirt)
LEG_Y = thigh_y - (thigh_y - knee_y) * 0.5
SHOE_Y = ankle_y + 0.45
def cloth(f):
    """Which clothes cover this face (a face can be under both shirt and shorts)."""
    c = centroid(f, avg); cat = category(f); out = set()
    if cat == 'torso':
        collar = neck_y - 0.35 - (0.35 if c[2] > 0.2 else 0)
        if HEM_Y < c[1] < collar:
            out.add('shirt')
        if LEG_Y < c[1] < WAIST_Y:
            out.add('shorts')
    elif cat == 'arm':
        if arm_t(c) < 0.4:
            out.add('shirt')
    elif cat == 'leg':
        if c[1] > HEM_Y:
            out.add('shirt')
        if c[1] > LEG_Y:
            out.add('shorts')
        if c[1] < SHOE_Y:
            out.add('shoe')
    return out

# head regions for hair, eyebrows and beard (offset copies of skin faces)
head_top = max(v[1] for v in avg)
def head_region(f):
    doms = [dominant(i) for i in f[1]]
    if not any(d in ('head', 'jaw', 'neck03', 'neck02') for d in doms):
        return None
    c = centroid(f, avg)
    x, y, z = c
    rel = y - eye_y
    ear = eye_z - 1.0 < z < eye_z - 0.4 and -0.55 < rel < 0.4 and abs(x) > 0.62
    if rel > 0.5 and (z < eye_z - 0.35 or rel > 0.52 + max(0, z - (eye_z - 0.6)) * 0.25):  # scalp, hairline over the forehead
        return 'hair'
    if z < eye_z - 0.7 and rel > -0.65 and (rel > 0.15 or abs(x) < 0.5 or z < eye_z - 1.05):  # back of the head down to the nape
        return 'hair'
    if abs(abs(x) - abs(eyeL[0])) < 0.26 and 0.13 < rel < 0.27 and z > eye_z - 0.05 and abs(x) > 0.07:
        return 'brow'
    if rel < -0.62 and z > eye_z - 0.95 and not (abs(x) < 0.24 and -1.05 < rel < -0.83):
        if all(d in ('head', 'jaw') for d in doms) and rel > -1.45:
            return 'beard'
    return None

regions = defaultdict(list)
extra = defaultdict(list)
for f in body_faces:
    cl = cloth(f)
    for c in cl:
        regions[c].append(f)
    if not cl:
        regions['skin'].append(f)
    h = head_region(f)
    if h:
        extra[h].append(f)

# ---------- vertex normals per shape (for offset layers) ----------
def normals(verts, flist):
    n = defaultdict(lambda: [0.0, 0.0, 0.0])
    for f in flist:
        ids = f[1]
        for k in range(len(ids)):
            a, b, c = verts[ids[k - 1]], verts[ids[k]], verts[ids[(k + 1) % len(ids)]]
            u = [a[i] - b[i] for i in range(3)]; v = [c[i] - b[i] for i in range(3)]
            cr = [u[1] * v[2] - u[2] * v[1], u[2] * v[0] - u[0] * v[2], u[0] * v[1] - u[1] * v[0]]
            for i in range(3):
                n[ids[k]][i] -= cr[i]
    for k, v in n.items():
        l = math.sqrt(sum(x * x for x in v)) or 1
        n[k] = [x / l for x in v]
    return n
norms = [normals(s, body_faces) for s in shapes]

# ---------- build meshes ----------
def build_mesh(groups, offset=0.0, with_uv=False, layer=None):
    """groups: list of (name, faces). Returns positions for 3 shapes, indices, skin data, group ranges."""
    remap = {}
    pos = [[] for _ in range(NS)]; uv = []; skin_i = []; skin_w = []
    idx = []; ranges = []; src = []
    for gname, flist in groups:
        start = len(idx)
        for f in flist:
            vids = []
            for corner, vi in enumerate(f[1]):
                key = (vi, f[2][corner] if with_uv else -1)
                if key not in remap:
                    remap[key] = len(pos[0])
                    src.append(vi)
                    for s in range(NS):
                        if layer:
                            pos[s].append([x * SCALE for x in layer[s][vi]]); continue
                        p = shapes[s][vi]
                        nrm = norms[s].get(vi, [0, 0, 0])
                        pos[s].append([(p[k] + nrm[k] * offset) * SCALE for k in range(3)])
                    if with_uv:
                        t = uvs[f[2][corner]]
                        uv.append(t)
                    w = sorted(vw.get(vi, {bidx['root']: 1.0}).items(), key=lambda x: -x[1])[:4]
                    tot = sum(x[1] for x in w) or 1
                    skin_i.append([x[0] for x in w] + [0] * (4 - len(w)))
                    skin_w.append([x[1] / tot for x in w] + [0] * (4 - len(w)))
                vids.append(remap[key])
            for k in range(1, len(vids) - 1):
                idx += [vids[0], vids[k], vids[k + 1]]
        ranges.append({'name': gname, 'start': start, 'count': len(idx) - start})
    return {'pos': pos, 'uv': uv, 'skin_i': skin_i, 'skin_w': skin_w, 'idx': idx, 'groups': ranges, 'src': src}

def fade_edges(m, flist, power=2.5):
    """Soft edges for hair, beard and eyebrows: vertices on the edge of the patch become see-through."""
    inside = defaultdict(int)
    for f in flist:
        for v in f[1]:
            inside[v] += 1
    total = defaultdict(int)
    for f in body_faces:
        for v in f[1]:
            if v in inside:
                total[v] += 1
    m['rgba'] = []
    for v in m['src']:
        fr = inside[v] / total[v]
        a = max(0.0, min(1.0, (fr - 0.5) * power))
        m['rgba'].append([255, 255, 255, round(a * 255)])


skin_verts = set(v for f in regions['skin'] for v in f[1])

def edge_verts(flist):
    inside = defaultdict(int)
    for f in flist:
        for v in f[1]:
            inside[v] += 1
    total = defaultdict(int)
    for f in body_faces:
        for v in f[1]:
            if v in inside:
                total[v] += 1
    return set(v for v in inside if inside[v] < total[v])

def shell(flist, offset, iters, rings=2, pin=None, floor_off=0.0):
    """Cloth layer: the body surface smoothed (hides skin detail) and pushed out along the normal.
    Edges that meet bare skin stay on the skin so there is no gap."""
    vs = sorted(set(v for f in flist for v in f[1]))
    nb = defaultdict(set)
    for f in flist:
        ids = f[1]
        for k in range(len(ids)):
            nb[ids[k]].add(ids[k - 1]); nb[ids[k - 1]].add(ids[k])
    pinned = pin if pin is not None else set(v for v in vs if v in skin_verts)
    # distance in rings from the pinned edge → how far the cloth stands off the skin
    ring = {v: 0 for v in pinned}; frontier = list(pinned); r = 0
    while frontier and r < rings:
        r += 1; nxt = []
        for v in frontier:
            for u in nb[v]:
                if u not in ring:
                    ring[u] = r; nxt.append(u)
        frontier = nxt
    out = []
    for sh in shapes:
        P = {v: sh[v][:] for v in vs}
        for _ in range(iters):
            Q = {}
            for v in vs:
                if v in pinned:
                    Q[v] = P[v]; continue
                m = [sum(P[u][k] for u in nb[v]) / len(nb[v]) for k in range(3)]
                Q[v] = [P[v][k] * 0.4 + m[k] * 0.6 for k in range(3)]
            P = Q
        N = normals(P, flist)
        res = {}
        for v in vs:
            w = floor_off + (1 - floor_off) * ring.get(v, rings) / rings
            res[v] = [P[v][k] + N[v][k] * offset * w for k in range(3)]
        out.append(res)
    return out

def shoe_shell(flist):
    """Sneaker: each foot is wrapped in a rounded box (hides the toes), with a flat sole."""
    vs = sorted(set(v for f in flist for v in f[1]))
    base = shell(flist, 0.0, 3, rings=3)
    out = []
    for si, sh in enumerate(shapes):
        res = {}
        for side in (1, -1):
            sv = [v for v in vs if sh[v][0] * side > 0]
            lo = [min(sh[v][k] for v in sv) for k in range(3)]
            hi = [max(sh[v][k] for v in sv) for k in range(3)]
            top = SHOE_Y
            floor = lo[1] - 0.12
            c = [(lo[0] + hi[0]) / 2, floor + (ankle_y + 0.2 - floor) * 0.36, (lo[2] + hi[2]) / 2 + 0.05]
            ax = [(hi[0] - lo[0]) / 2 + 0.06, (ankle_y + 0.2 - floor) * 0.5, (hi[2] - lo[2]) / 2 + 0.1]
            for v in sv:
                p0 = base[si][v]
                d = [p0[k] - c[k] for k in range(3)]
                l = math.sqrt(sum(x * x for x in d)) or 1
                d = [x / l for x in d]
                pw = 3.6
                t = sum(abs(d[k] / ax[k]) ** pw for k in range(3)) ** (-1 / pw)
                q = [c[k] + d[k] * t for k in range(3)]
                toe = max(0.0, min(1.0, (q[2] - c[2]) / ax[2]))
                q[1] = floor + (q[1] - floor) * (1 - 0.4 * toe * toe)
                q[1] = max(q[1], floor)
                # blend back to the leg towards the shoe's top edge
                w = max(0.0, min(1.0, (top - p0[1]) / 0.25))
                res[v] = [q[k] * w + p0[k] * (1 - w) for k in range(3)]
        out.append(res)
    return out

meshes = {
    'body': build_mesh([('skin', regions['skin'])]),
    'shirt': build_mesh([('shirt', regions['shirt'])], layer=shell(regions['shirt'], 0.07, 4)),
    'shorts': build_mesh([('shorts', regions['shorts'])], layer=shell(regions['shorts'], 0.05, 4)),
    'shoes': build_mesh([('shoe', regions['shoe'])], layer=shoe_shell(regions['shoe'])),
    'hair': build_mesh([('hair', extra['hair'])], layer=shell(extra['hair'], 0.16, 2, rings=4, pin=edge_verts(extra['hair']), floor_off=0.25)),
    'brows': build_mesh([('brow', extra['brow'])], offset=0.012),
    'beard': build_mesh([('beard', extra['beard'])], offset=0.02),
}
for k, r in (('hair', 'hair'), ('brows', 'brow'), ('beard', 'beard')):
    fade_edges(meshes[k], extra[r], 2.0 if k == 'brows' else 2.5)
# shoes: white upper, grey sole
sm = meshes['shoes']; fl = min(p[1] for p in sm['pos'][0])
sm['rgba'] = [[70, 70, 74, 255] if p[1] < fl + 0.022 else [255, 255, 255, 255] for p in sm['pos'][0]]

# eyes: the high-poly eye proxy fitted onto the body with its .mhclo file
def load_proxy(dirn, name):
    vs, vts, pf = read_obj(os.path.join(DATA, dirn, name + '.obj'))
    refs = []; scales = {}
    in_verts = False
    for line in open(os.path.join(DATA, dirn, name + '.mhclo')):
        p = line.split()
        if not p or p[0].startswith('#'):
            continue
        if p[0] in ('x_scale', 'y_scale', 'z_scale'):
            scales[p[0][0]] = (int(p[1]), int(p[2]), float(p[3]))
        elif p[0] == 'verts':
            in_verts = True
        elif in_verts and len(p) == 9:
            refs.append(([int(x) for x in p[:3]], [float(x) for x in p[3:6]], [float(x) for x in p[6:9]]))
        elif in_verts and p[0] in ('weights', 'delete_verts'):
            in_verts = False
    return vs, vts, pf, refs, scales

def fit(refs, scales, verts):
    sc = []
    for ax, k in (('x', 0), ('y', 1), ('z', 2)):
        a, b, ref = scales[ax]
        sc.append(abs(verts[a][k] - verts[b][k]) / ref)
    out = []
    for ids, ws, off in refs:
        out.append([sum(verts[ids[j]][k] * ws[j] for j in range(3)) + off[k] * sc[k] for k in range(3)])
    return out

evs, evts, efaces, erefs, escales = load_proxy('eyes/high-poly', 'high-poly')
eye_shapes = [fit(erefs, escales, s) for s in shapes]
eye_mesh = {'pos': [[] for _ in range(NS)], 'uv': [], 'skin_i': [], 'skin_w': [], 'idx': [], 'groups': []}
remap = {}
for f in efaces:
    if all(evts[t][0] > 0.8 and evts[t][1] < 0.2 for t in f[2]):
        continue  # clear cornea layer: maps to the blue spot of the texture, not needed
    vids = []
    for corner, vi in enumerate(f[1]):
        key = (vi, f[2][corner])
        if key not in remap:
            remap[key] = len(eye_mesh['pos'][0])
            for s in range(NS):
                eye_mesh['pos'][s].append([c * SCALE for c in eye_shapes[s][vi]])
            eye_mesh['uv'].append(evts[f[2][corner]])
            b = bidx['head']
            eye_mesh['skin_i'].append([b, 0, 0, 0]); eye_mesh['skin_w'].append([1, 0, 0, 0])
        vids.append(remap[key])
    for k in range(1, len(vids) - 1):
        eye_mesh['idx'] += [vids[0], vids[k], vids[k + 1]]
eye_mesh['groups'] = [{'name': 'eye', 'start': 0, 'count': len(eye_mesh['idx'])}]
meshes['eyes'] = eye_mesh

# ---------- write binary ----------
blob = bytearray(); meta = {'bones': bone_out, 'meshes': {}, 'license': 'CC0 (MakeHuman)', 'morphs': MORPHS, 'deltaScale': 1e-4, 'eyeY': round(eye_y * SCALE, 4), 'footY': 0}
def add(fmt, arr):
    while len(blob) % 4:
        blob.append(0)
    off = len(blob)
    blob.extend(struct.pack('<%d%s' % (len(arr), fmt), *arr))
    return off
meta['footY'] = round(min(p[1] for m in meshes.values() for p in m['pos'][0]), 4)
for name, m in meshes.items():
    n = len(m['pos'][0])
    flat = lambda a: [x for v in a for x in v]
    base_p = flat(m['pos'][0])
    e = {'count': n, 'groups': m['groups'], 'pos': add('f', base_p)}
    for k, mn in enumerate(MORPHS):
        d = [max(-32767, min(32767, round((a - b) * 1e4))) for a, b in zip(flat(m['pos'][k + 1]), base_p)]
        e[mn] = add('h', d)
    e.update({
         'skinIndex': add('B', flat(m['skin_i'])), 'skinWeight': add('B', [min(255, round(w * 255)) for w in flat(m['skin_w'])]),
         'index': add('H' if n < 65536 else 'I', m['idx']), 'indexCount': len(m['idx']), 'index32': n >= 65536})
    if m['uv']:
        e['uv'] = add('f', flat(m['uv']))
    if m.get('rgba'):
        e['rgba'] = add('B', flat(m['rgba']))
    meta['meshes'][name] = e
open(os.path.join(OUT, 'man.bin'), 'wb').write(blob)
json.dump(meta, open(os.path.join(OUT, 'man.json'), 'w'), separators=(',', ':'))
try:
    from PIL import Image
    Image.open(os.path.join(DATA, 'eyes/materials/brown_eye.png')).convert('RGB').resize((256, 256), Image.LANCZOS).save(os.path.join(OUT, 'eye.jpg'), quality=88)
except Exception as ex:
    print('eye texture skipped', ex)
print('bones', len(bone_out), {k: (v['count'], v['indexCount'] // 3) for k, v in meta['meshes'].items()}, 'bytes', len(blob))
print('regions', {k: len(v) for k, v in regions.items()}, 'extra', {k: len(v) for k, v in extra.items()})
print('height m', round((max(v[1] for v in avg) - min(v[1] for v in avg)) * SCALE, 3), 'eye_y', round(eye_y * SCALE, 3), 'min y', round(min(v[1] for v in avg) * SCALE, 3))
