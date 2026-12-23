"""Mano articulada estándar sobre un teclado real, con el esfuerzo de cada articulación aprendido de las digitaciones de pianistas.

Huesos (metacarpo, falange proximal, media, distal y yema, en mm): Buryanov y Kotiuk, «Proportions of hand segments», Int. J. Morphol.
28(3):755-758, 2010, tabla I (radiografías de 66 adultos). Límites de giro: Bullock, Borràs y Dollar, «Assessing assumptions in kinematic
hand models: a review», BioRob 2012 (MCP: 90° de flexión, 30° de extensión y 30° de abanico; IFP algo más de 90°, IFD algo menos).
Sin fuente publicada, estimados: dónde nace cada metacarpo, el abanico de la palma, la postura neutra de partida y los límites de la base del pulgar.
"""
import math, struct, sys, time
import numpy as np, torch, torch.nn as nn, torch.nn.functional as F
R = math.pi / 180
BONES = {1: (46.22, 31.57, 21.67 + 5.67), 2: (68.12, 39.78, 22.38, 15.82 + 3.84), 3: (64.60, 44.63, 26.33, 17.40 + 3.95),
         4: (58.00, 41.37, 25.65, 17.30 + 3.95), 5: (53.69, 32.74, 18.11, 15.96 + 3.73)}
CARPAL = 25.0                                   # de la muñeca al nacimiento de los metacarpos (estimado)
FAN = {2: -16.0, 3: 0.0, 4: 13.0, 5: 25.0}      # abanico de los metacarpos, en grados (estimado: da una palma de unos 80 mm)
CMC = (-22.0, 18.0, -12.0)                      # base del pulgar desde la muñeca (estimado)
WHITE = 23.5; BLACK_W = 13.7
_a = (3 * WHITE - 2 * BLACK_W) / 3; _b = (4 * WHITE - 3 * BLACK_W) / 4; _f = 3 * WHITE
CEN = [11.75, _a + BLACK_W / 2, 35.25, 2 * _a + 1.5 * BLACK_W, 58.75, 82.25, _f + _b + BLACK_W / 2, 105.75, _f + 2 * _b + 1.5 * BLACK_W, 129.25, _f + 3 * _b + 2.5 * BLACK_W, 152.75]
BL = {1, 3, 6, 8, 10}
keyx = lambda p: p // 12 * 7 * WHITE + CEN[p % 12]
YR = ((8.0, 48.0), (58.0, 95.0)); ZK = (0.0, 12.0)   # dónde se puede tocar (mm desde el borde) y altura: blanca, negra
GX = torch.arange(-104., 105., 8.); GY = torch.tensor([10., 30., 50., 72.]); GW = torch.tensor([-14., 0., 14.]) * R
P = len(GY) * len(GW)
RX = torch.arange(-264., 265., 4.)              # tecla respecto a la mano


class Mano(nn.Module):
    def __init__(s, scale=1.0, artic=True):
        super().__init__(); s.scale = scale
        # Por dedo: abanico, flexión MCP, flexión IFP (el pulgar: giro, elevación y doblez). Peso (log) y postura neutra
        s.lw = nn.Parameter(torch.tensor([[1.5, .5, .0]] + [[2.0, .3, .3]] * 4))
        s.neutral = nn.Parameter(torch.tensor([[-38., 14., 14.], [0., 28., 42.], [0., 30., 45.], [0., 30., 45.], [0., 26., 38.]]) * R)
        s.h = nn.Parameter(torch.tensor(5.2)); s.force = nn.Parameter(torch.zeros(5, 2)); s.wx = nn.Parameter(torch.tensor([1.5, 1.0, 0.5])); s.dtx = nn.Parameter(torch.tensor([0.6, 0.4, 0.4]))
        s.same = nn.Parameter(torch.tensor([1.5, 0.3])); s.lyaw = nn.Parameter(torch.tensor(0.5)); s.lim = nn.Parameter(torch.tensor(1.0)); s.chord = nn.Parameter(torch.zeros(5))

    def angles(s, f, rx, col):
        """Ángulos de las articulaciones del dedo f para llegar a una tecla: rx de la mano a la tecla; devuelve [rx, P, 3] y lo que falta para llegar."""
        k = s.scale; h = s.h * 10 * k; b = BONES[f]
        reach = k * (CARPAL + 64.6 + 58)         # de la muñeca a la yema del 3 en reposo, hacia dentro
        gy = GY.repeat_interleave(len(GW)); gw = GW.repeat(len(GY))
        lo, hi = YR[col]
        if f == 1: bx, by, bz = (k * v for v in CMC); links = [k * v for v in b]
        else:
            m = k * (CARPAL + b[0]); a = FAN[f] * R; bx, by, bz = m * math.sin(a), m * math.cos(a), 0.0; links = [k * v for v in b[1:]]
        c, sn = torch.cos(gw), torch.sin(gw)
        wx, wy = -sn * reach, gy - c * reach     # muñeca respecto a (centro de la mano, borde de las blancas)
        Bx = wx + c * bx + sn * by; By = wy - sn * bx + c * by
        vx = rx[:, None] - Bx[None]
        L = sum(links); rest = L * (.88 if f == 1 else .72)
        vy = torch.minimum(torch.maximum(By[None] + torch.sqrt((rest ** 2 - vx ** 2).clamp(min=1.)) * .9, torch.tensor(lo)), torch.tensor(hi)) - By[None]
        hh = h + bz - ZK[col]
        r = torch.sqrt(vx ** 2 + vy ** 2 + 1.); D = torch.sqrt(r ** 2 + hh ** 2)
        # Doblez que deja la yema a esa distancia (las dos últimas falanges se doblan a la vez, 3 a 2)
        t = torch.linspace(0, 110 * R, 56); q = t * (.6 if f == 1 else 2 / 3)
        if f == 1: x = links[0] + links[1] * torch.cos(q) + links[2] * torch.cos(q + t); z = links[1] * torch.sin(q) + links[2] * torch.sin(q + t)
        else: x = links[0] + links[1] * torch.cos(t) + links[2] * torch.cos(t + q); z = links[1] * torch.sin(t) + links[2] * torch.sin(t + q)
        d = torch.sqrt(x ** 2 + z ** 2); phi = torch.atan2(z, x)
        i = (torch.searchsorted(-d, -D.detach().contiguous())).clamp(1, 55)
        w = ((d[i - 1] - D) / (d[i - 1] - d[i])).clamp(0, 1)
        bend = t[i - 1] + w * (t[i] - t[i - 1]); ph = phi[i - 1] + w * (phi[i] - phi[i - 1])
        away = ((D - d[0]).clamp(min=0) + (d[-1] - D).clamp(min=0)) / 10
        flex = torch.atan2(hh, r) - ph
        yaw = torch.atan2(vx, vy) - gw[None] - (0 if f == 1 else FAN[f] * R * .55)
        return torch.stack([yaw, flex, bend], -1), away

    def table(s):
        """Esfuerzo de tocar con cada dedo una tecla según dónde está la mano: [dedo, color, rx, P]."""
        out = []
        for f in range(1, 6):
            for col in (0, 1):
                a, away = s.angles(f, RX, col); w = s.lw[f - 1].exp(); d = a - s.neutral[f - 1]
                e = (w * (d / (15 * R)) ** 2 * .15).sum(-1)
                lim = [(-75, 35), (-25, 55), (-15, 80)] if f == 1 else [(-16, 16), (-30, 90), (0, 100)]
                for j, (lo, hi) in enumerate(lim): e = e + s.lim.exp() * ((F.relu(a[..., j] - hi * R) + F.relu(lo * R - a[..., j])) / (8 * R)) ** 2 * .3
                e = e + s.lim.exp() * away ** 2
                out.append(e.clamp(max=60) * 1.0 + s.force[f - 1, col])
        return torch.stack(out).view(5, 2, len(RX), P)

    def move(s, dx, dt):
        """Coste de llevar la mano: a lo ancho [..., X, X] y, a la vez, hacia dentro y girando [..., P, P]; con prisa cuesta más."""
        g = torch.exp(-s.dtx[:, None] * torch.log(dt.clamp(.05, 1.5) / .25)[None]) * s.wx.exp()[:, None]
        u = (dx[:, None, None] + GX[None, None] - GX[None, :, None]) / 60
        mx = g[0][:, None, None] * (torch.sqrt(1 + u ** 2) - 1) * 2
        gy = GY.repeat_interleave(len(GW)); gw = GW.repeat(len(GY))
        mp = g[1][:, None, None] * ((gy[None] - gy[:, None]) / 40)[None] ** 2 + g[2][:, None, None] * ((gw[None] - gw[:, None]) / (20 * R))[None] ** 2
        return mx, mp

    def unary(s, tab, rel, col, mask, combos):
        """[B, S, X, P]: esfuerzo de cada estado. rel [B,N] tecla respecto al centro del acorde, col, mask; combos [B,S,N] (0..4, -1 = no hay)."""
        B, N = rel.shape
        pos = (rel[:, :, None] - GX - RX[0]) / 4; pos = pos.clamp(0, len(RX) - 1.001); i = pos.long(); w = (pos - i)[..., None]
        cols = col[:, :, None].expand_as(i); T = tab.permute(1, 2, 3, 0)    # color, rx, P, dedo
        e = T[cols, i] * (1 - w[..., None]) + T[cols, i + 1] * w[..., None]  # B N X P dedo
        S = combos.shape[1]; idx = combos.clamp(min=0).permute(0, 2, 1)[:, :, None, None, :].expand(B, N, len(GX), P, S)
        v = torch.gather(e, 4, idx) * mask[:, :, None, None, None]
        return v.sum(1).permute(0, 3, 1, 2) - s.lyaw.exp() * 0 + (s.lyaw.exp() * .1 * (GW.repeat(len(GY)) / (14 * R)) ** 2)

    def forward(s, b, extra=None, constrain=False):
        """log Z de cada ventana; b = lote con todo relleno. extra [B,T,S] se resta (sirve para sacar las probabilidades)."""
        tab = s.table(); B, T = b['dt'].shape; al = None; tot = 0
        for t in range(T):
            ok = b['valid'][:, t] & (b['lab'][:, t] if constrain else True)    # B S
            u = -s.unary(tab, b['rel'][:, t], b['col'][:, t], b['mask'][:, t], b['comb'][:, t])
            if extra is not None: u = u + extra[:, t][:, :, None, None]
            u = u.masked_fill(~ok[:, :, None, None], -1e4)
            if t == 0: al = u; continue
            mx, mp = s.move(b['dx'][:, t], b['dt'][:, t])
            m = lse2(al, mx)                              # B S X P : la mano ya ha llegado a su nuevo sitio
            m = torch.logsumexp(m[:, :, :, :, None] - mp[:, None, None], 3)
            g = torch.exp(-s.same[1] * torch.log(b['dt'][:, t].clamp(.05, 1.5) / .25)) * s.same[0].exp()
            tr = -b['same'][:, t] * g[:, None, None]      # B Sa Sb
            m = torch.logsumexp(m[:, :, None] + tr[:, :, :, None, None], 1) + u
            live = b['live'][:, t]
            al = torch.where(live[:, None, None, None], m, al)
        return torch.logsumexp(al.flatten(1), 1)


def lse2(al, mx):
    """log Σ_x exp(al[B,S,x,P] - mx[B,x,X]) con productos de matrices."""
    c = al.amax(2, keepdim=True); return torch.log(torch.einsum('bsxp,bxy->bsyp', torch.exp(al - c), torch.exp(-mx)) + 1e-30) + c


import itertools
COMB = {n: list(itertools.combinations(range(5), n)) for n in range(1, 6)}


def read(path):
    b = open(path, 'rb').read(); i = 0; out = []
    def u(f):
        nonlocal i; v = struct.unpack_from('>' + f, b, i); i += struct.calcsize('>' + f); return v
    while i < len(b):
        n, = u('H'); nm = b[i:i + n].decode(); i += n; u('d'); u('iii'); u('?')
        for _ in range(u('i')[0]): u('dii')
        ts = [u('dd') for _ in range(u('i')[0])]; ns = [u('idd?b') for _ in range(u('i')[0])]
        out.append((nm, ts, ns))
    return out


def jhash(s):
    h = 0
    for c in s.encode('utf-16-be')[1::2] if s.isascii() else [ord(c) for c in s]: h = (31 * h + c) & 0xffffffff
    return h - (1 << 32) if h >> 31 else h


block = lambda nm: (jhash(nm.split('~')[0]) // 5) % 4


def seconds(ts):
    ts = sorted(t for t in ts if t[1] > 0)
    if not ts: return lambda x: x * .6
    at = [0.]
    for a, b in zip(ts, ts[1:]): at.append(at[-1] + (b[0] - a[0]) * 60 / a[1])
    def f(x):
        i = max([k for k, t in enumerate(ts) if t[0] <= x + 1e-9] or [0]); return at[i] + (x - ts[i][0]) * 60 / ts[i][1]
    return f


def events(piece):
    """Por mano: [(segundo, [(tecla en coordenadas de mano derecha, negra, dedo, índice)])]"""
    nm, ts, ns = piece; sec = seconds(ts); out = []
    for right in (True, False):
        q = sorted((n[1], n[0], n[4], k) for k, n in enumerate(ns) if n[3] == right); ev = []
        for st, p, fg, k in q:
            if ev and st - ev[-1][0] <= .06: ev[-1][1].append((p, fg, k))
            else: ev.append((st, [(p, fg, k)]))
        res = []
        for st, l in ev:
            seen = {}; [seen.setdefault(p, (p, fg, k)) for p, fg, k in l]; l = sorted(seen.values(), reverse=not right)
            res.append((sec(st), [((keyx(p) if right else -keyx(p)), int(p % 12 in BL), fg, k, p) for p, fg, k in l]) if len(l) <= 5 else None)
        out.append(res)
    return out


def windows(pieces, L=40):
    """Trozos de hasta L acontecimientos con algún dedo escrito."""
    out = []
    for pi, pc in enumerate(pieces):
        for h, ev in enumerate(events(pc)):
            run = []
            for e in ev + [None]:
                if e is None or len(run) == L or (run and e[0] - run[-1][0] > 3):
                    if sum(n[2] > 0 for x in run for n in x[1]) >= 2: out.append((pi, h, run))
                    run = []
                if e is not None: run.append(e)
    return out


def batch(ws):
    T = max(len(w[2]) for w in ws); B = len(ws); S = max(len(COMB[len(e[1])]) for w in ws for e in w[2]); N = max(len(e[1]) for w in ws for e in w[2])
    z = lambda *a, d=torch.float32: torch.zeros(*a, dtype=d)
    b = dict(rel=z(B, T, N), col=z(B, T, N, d=torch.long), mask=z(B, T, N), comb=z(B, T, S, N, d=torch.long), valid=z(B, T, S, d=torch.bool), lab=z(B, T, S, d=torch.bool),
             dt=torch.ones(B, T), dx=z(B, T), same=z(B, T, S, S), live=z(B, T, d=torch.bool))
    for i, (_, _, ev) in enumerate(ws):
        pc = None
        for t, (s, l) in enumerate(ev):
            c = (l[0][0] + l[-1][0]) / 2; n = len(l); cs = COMB[n]
            for k, x in enumerate(l): b['rel'][i, t, k] = x[0] - c; b['col'][i, t, k] = x[1]; b['mask'][i, t, k] = 1
            b['comb'][i, t, :len(cs), :n] = torch.tensor(cs); b['valid'][i, t, :len(cs)] = True; b['live'][i, t] = True
            good = [all(x[2] <= 0 or x[2] - 1 == g[k] for k, x in enumerate(l)) for g in cs]
            b['lab'][i, t, :len(cs)] = torch.tensor(good if any(good) else [True] * len(cs))
            if t:
                b['dt'][i, t] = s - ev[t - 1][0]; b['dx'][i, t] = c - pc; pl = ev[t - 1][1]
                M = [[sum(1. for k, g in enumerate(ga) for j, q in enumerate(gb) if g == q and pl[k][4] != l[j][4]) / max(len(l), 1)
                      + 1.5 * sum(1. for k, g in enumerate(ga) for j, q in enumerate(gb) if g != q and pl[k][4] == l[j][4]) / max(len(l), 1) for gb in cs] for ga in COMB[len(pl)]]
                b['same'][i, t, :len(M), :len(cs)] = torch.tensor(M)
            pc = c
        for t in range(len(ev), T): b['valid'][i, t, 0] = True; b['lab'][i, t, 0] = True
    return b


def marginals(m, b):
    ex = torch.zeros(b['valid'].shape, requires_grad=True); m(b, ex).sum().backward(); return ex.grad


def evaluate(m, ws, bs=48):
    ok = n = 0
    for p in m.parameters(): p.requires_grad_(False)
    for i in range(0, len(ws), bs):
        w = ws[i:i + bs]; g = marginals(m, batch(w))
        for k, (_, _, ev) in enumerate(w):
            for t, (_, l) in enumerate(ev):
                c = COMB[len(l)][int(g[k, t, :len(COMB[len(l)])].argmax())]
                for j, x in enumerate(l):
                    if x[2] > 0: n += 1; ok += c[j] == x[2] - 1
    for p in m.parameters(): p.requires_grad_(True)
    return 100 * ok / max(n, 1), n


def save(m, path):
    with open(path, 'w', newline='\n') as o:
        for n, v in m.state_dict().items():
            if n not in ('same', 'chord'): o.write(n + '\t' + '\t'.join(f'{float(x):.4f}' for x in v.flatten()) + '\n')


def main():
    # digitador_mano.py BLOQUE|a VUELTAS HILOS PARTE datos.bin hand.tsv [repetidas.txt] (los datos, como los lee read())
    K = sys.argv[1]; EP = int(sys.argv[2]); th = int(sys.argv[3]); frac = float(sys.argv[4]); torch.set_num_threads(th); torch.manual_seed(0); rng = np.random.default_rng(0)
    D = [d for d in read(sys.argv[5]) if not d[0].startswith('test-')]; skip = set(open(sys.argv[7]).read().split()) if len(sys.argv) > 7 else set()
    tr = windows([d for d in D if K == 'a' or block(d[0]) != int(K) and d[0] not in skip and d[0].split('~')[0] not in skip]); va = windows([d for d in D if K != 'a' and block(d[0]) == int(K)])
    rng.shuffle(va); va = va[:240]; m = Mano(); opt = torch.optim.Adam(m.parameters(), 2e-2); t0 = time.time(); print('ventanas', len(tr), len(va), flush=True)
    if K != 'a': print('sin aprender', evaluate(m, va), flush=True)
    for ep in range(EP):
        idx = rng.permutation(len(tr))[:int(len(tr) * frac)]; idx = sorted(idx, key=lambda i: max(len(e[1]) for e in tr[i][2]) * 1000 + len(tr[i][2])); bt = [idx[i:i + 32] for i in range(0, len(idx), 32)]; rng.shuffle(bt); tot = nn_ = 0
        for g in opt.param_groups: g['lr'] = 2e-2 * (1 - ep / EP) + 2e-3
        for ix in bt:
            b = batch([tr[i] for i in ix]); lab = sum(x[2] > 0 for i in ix for e in tr[i][2] for x in e[1]); loss = (m(b) - m(b, constrain=True)).sum() / lab
            opt.zero_grad(); loss.backward(); nn.utils.clip_grad_norm_(m.parameters(), 1.); opt.step(); tot += float(loss) * lab; nn_ += lab
        print(ep, f'{tot / nn_:.4f}', f'{time.time() - t0:.0f}s', evaluate(m, va) if K != 'a' else '', flush=True); save(m, sys.argv[6])
    for k, v in m.named_parameters(): print(k, np.round(v.detach().numpy() / (R if k == 'neutral' else 1), 2).tolist())


if __name__ == '__main__': main()
