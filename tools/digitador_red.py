"""Entrena la red del digitador (FingerNet.kt) con lo que vuelca el test FingeringNetDump (con NET_ALL=1). Necesita numpy y torch.

  python digitador_red.py DATOS SALIDA.bin [--block K] [--skip lista.txt] [--hidden 64] [--first 96] [--epochs 36] [--drop 0.4] [--seed 0]

Sin --block usa todas las obras de dev. Con --block K deja fuera ese bloque y dice cuánto acierta la red sola en él.
--skip: nombres de obras que tampoco se usan (las que repiten música del bloque que se mide).

La red lee cada mano entera, nota a nota: una capa con lo que ve de cada nota y dos lectores GRU, uno en cada sentido. Da seis
opiniones de cinco dedos: una sin saber nada más y otra por cada dedo que pueda llevar la nota anterior.
"""
import argparse, os, struct, sys
import numpy as np, torch, torch.nn as nn
from torch.nn.functional import cross_entropy

WINDOW = 96


def before(x):
    """De qué nota depende cada una: en un acorde, la vecina hacia el pulgar; si no, la más cercana de lo anterior."""
    y = np.round(x[:, 14] * 24 + 64); k = np.round(x[:, 17] * 2); p = np.full(len(y), -1); now = []; last = []
    for i in range(len(y)):
        if k[i] > 0: p[i] = i - 1; now.append(i); continue
        last, now = now, [i]
        if last: p[i] = min(last, key=lambda j: abs(y[j] - y[i]))
    return p


def load(path):
    """Una entrada por mano: nombre, bloque, lo que se ve, dedos (0 = sin escribir), densidad de dedos y dedo anterior (0 = no se sabe)."""
    b = open(path, 'rb').read(); i = 0; out = []
    while i < len(b):
        n = struct.unpack_from('>H', b, i)[0]; name = b[i + 2:i + 2 + n].decode(); i += 2 + n
        block, rows, dim = struct.unpack_from('>bii', b, i); i += 9
        a = np.frombuffer(b, np.dtype([('y', 'i1'), ('near', '>f4'), ('x', '>f4', dim)]), rows, i); i += a.nbytes
        x = a['x'].astype('f'); y = a['y'].astype('i8')
        for hand in (x[:, 0] > .5, x[:, 0] <= .5):
            if not (y[hand] > 0).any(): continue
            p = before(x[hand]); out.append((name, block, x[hand], y[hand], a['near'][hand].astype('f'), np.where(p >= 0, y[hand][np.maximum(p, 0)], 0)))
    return out


class Net(nn.Module):
    def __init__(self, inputs, first, hidden, drop):
        super().__init__()
        self.a = nn.Linear(inputs, first); self.g = nn.GRU(first, hidden, batch_first=True, bidirectional=True)
        self.o = nn.Linear(2 * hidden + first, 30); self.d = nn.Dropout(drop)

    def forward(self, x):
        a = self.d(torch.relu(self.a(x))); g, _ = self.g(a)
        return self.o(self.d(torch.cat([g, a], -1)))


def train(D, first, hidden, epochs, drop, seed, lr=3e-3, batch=32, smooth=.05):
    torch.manual_seed(seed); r = np.random.default_rng(seed); count = {}
    for d in D: count[d[0]] = count.get(d[0], 0) + (d[3] > 0).sum()
    # Una obra larga pesa más que una corta, pero no en proporción; y las zonas con pocos dedos escritos (los raros), menos
    weight = [(d[3] > 0) * count[d[0]] ** -.3 * d[4] for d in D]; mean = np.mean(np.concatenate([w[d[3] > 0] for w, d in zip(weight, D)]))

    def cut():
        out = []
        for d, w in zip(D, weight):
            for s in range(-int(r.integers(0, WINDOW)) if len(w) > WINDOW else 0, len(w), WINDOW):
                q = slice(max(0, s), s + WINDOW)
                if (w[q] > 0).any(): out.append((d[2][q], d[3][q], w[q] / mean, d[5][q]))
        return out

    net = Net(D[0][2].shape[1], first, hidden, drop); steps = int(epochs * (len(cut()) // batch + 1) * 1.1)
    opt = torch.optim.AdamW(net.parameters(), lr, weight_decay=1e-2); plan = torch.optim.lr_scheduler.OneCycleLR(opt, lr, total_steps=steps + 1, pct_start=.1)
    for _ in range(epochs):
        seqs = cut(); order = r.permutation(len(seqs))
        for i in range(0, len(order), batch):
            b = [seqs[j] for j in order[i:i + batch]]; m = max(len(s[1]) for s in b)
            pad = lambda k, t: torch.from_numpy(np.stack([np.concatenate([s[k], np.zeros((m - len(s[k]), *s[k].shape[1:]), s[k].dtype)]) for s in b]).astype(t))
            z = net(pad(0, 'f')).reshape(-1, 30); y = pad(1, 'i8').reshape(-1); w = pad(2, 'f').reshape(-1); p = pad(3, 'i8').reshape(-1)
            k = torch.nonzero(w > 0)[:, 0]; k2 = k[p[k] > 0]
            loss = (cross_entropy(z[k, :5], y[k] - 1, reduction='none', label_smoothing=smooth) * w[k]).sum() / len(k)
            loss = loss + (cross_entropy(z[k2, 5:].reshape(-1, 5, 5)[torch.arange(len(k2)), p[k2] - 1], y[k2] - 1, reduction='none', label_smoothing=smooth) * w[k2]).sum() / max(1, len(k2))
            opt.zero_grad(); loss.backward(); nn.utils.clip_grad_norm_(net.parameters(), 1.); opt.step(); plan.step()
    return net.eval()


def save(net, path):
    s = {k: v.numpy().astype('f') for k, v in net.state_dict().items()}; layers = [('a.weight', 'a.bias')]
    for d in ('', '_reverse'): layers += [(f'g.weight_{k}_l0{d}', f'g.bias_{k}_l0{d}') for k in ('ih', 'hh')]
    layers.append(('o.weight', 'o.bias'))
    with open(path, 'wb') as o:
        o.write(struct.pack('>i', len(layers)))
        for w, b in layers:
            m = s[w].T; k = float(np.abs(m).max()) / 32767
            o.write(struct.pack('>iif', *m.shape, k)); o.write(np.round(m / k).astype('>i2').tobytes()); o.write(s[b].astype('>f4').tobytes())


if __name__ == '__main__':
    p = argparse.ArgumentParser(); p.add_argument('data'); p.add_argument('out'); p.add_argument('--block', type=int); p.add_argument('--skip')
    p.add_argument('--hidden', type=int, default=64); p.add_argument('--first', type=int, default=96); p.add_argument('--epochs', type=int, default=36)
    p.add_argument('--drop', type=float, default=.4); p.add_argument('--seed', type=int, default=0); p.add_argument('--threads', type=int, default=2)
    a = p.parse_args(); torch.set_num_threads(a.threads); D = load(a.data); skip = set(open(a.skip).read().split()) if a.skip else set()
    T = [d for d in D if d[1] != a.block and d[0] not in skip]
    net = train(T, a.first, a.hidden, a.epochs, a.drop, a.seed); save(net, a.out)
    if a.block is not None:
        ok = n = 0
        with torch.no_grad():
            for d in D:
                if d[1] == a.block: q = d[3] > 0; ok += int((net(torch.from_numpy(d[2])[None])[0, :, :5].argmax(1).numpy()[q] + 1 == d[3][q]).sum()); n += int(q.sum())
        print(ok, n, f'{ok / n:.4f}')
    else: print('obras', len({d[0] for d in T}), 'dedos', sum(int((d[3] > 0).sum()) for d in T), 'bytes', os.path.getsize(a.out))
