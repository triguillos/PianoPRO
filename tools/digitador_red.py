"""Entrena la red del digitador (FingerNet.kt) con lo que vuelca el test FingeringNetDump. Solo necesita numpy.

  python digitador_red.py DATOS SALIDA.bin [--block K] [--skip lista.txt] [--hidden 64] [--epochs 25] [--drop 0.5] [--seed 0]

Sin --block usa todas las obras de dev. Con --block K deja fuera ese bloque y dice cuánto acierta la red sola en él.
--skip: nombres de obras que tampoco se usan (las que repiten música del bloque que se mide).
"""
import argparse, os, struct
os.environ.setdefault('OPENBLAS_NUM_THREADS', '1')
import numpy as np


def load(path):
    b = open(path, 'rb').read(); i = 0; out = []
    while i < len(b):
        n = struct.unpack_from('>H', b, i)[0]; name = b[i + 2:i + 2 + n].decode(); i += 2 + n
        block, rows, dim = struct.unpack_from('>bii', b, i); i += 9
        a = np.frombuffer(b, np.dtype([('y', 'i1'), ('near', '>f4'), ('x', '>f4', dim)]), rows, i); i += a.nbytes
        out.append((name, block, a['x'].astype('f'), a['y'].astype('i8'), a['near'].astype('f')))
    return out


def softmax(z):
    z = np.exp(z - z.max(1, keepdims=True)); return z / z.sum(1, keepdims=True)


def forward(P, a):
    for l in range(0, len(P), 2):
        a = a @ P[l] + P[l + 1]
        if l < len(P) - 2: a = np.maximum(a, 0)
    return softmax(a)


def train(X, y, w, hidden, epochs, drop, seed, lr=2e-3, l2=1e-4, smooth=.05, batch=256):
    r = np.random.default_rng(seed); size = [X.shape[1], *hidden, 5]; n = len(y)
    P = [p for a, b in zip(size, size[1:]) for p in (r.normal(0, np.sqrt(2 / a), (a, b)).astype('f'), np.zeros(b, 'f'))]
    M = [np.zeros_like(p) for p in P]; V = [np.zeros_like(p) for p in P]
    Y = np.full((n, 5), smooth / 5, 'f'); Y[np.arange(n), y - 1] += 1 - smooth
    t = 0; total = epochs * -(-n // batch); L = len(size) - 1
    for _ in range(epochs):
        order = r.permutation(n)
        for i in range(0, n, batch):
            b = order[i:i + batch]; a = [X[b]]; keep = []
            for l in range(L):
                z = a[-1] @ P[2 * l] + P[2 * l + 1]
                if l < L - 1:
                    k = ((r.random(z.shape, dtype='f') > drop) / (1 - drop)).astype('f'); z = np.maximum(z, 0) * k; keep.append(k)
                a.append(z)
            d = (softmax(a[-1]) - Y[b]) * w[b][:, None] / len(b); G = [None] * len(P)
            for l in range(L - 1, -1, -1):
                G[2 * l] = a[l].T @ d + l2 * P[2 * l]; G[2 * l + 1] = d.sum(0)
                if l: d = (d @ P[2 * l].T) * (a[l] > 0) * keep[l - 1]
            t += 1; rate = lr * min(1, t / 200) * .5 * (1 + np.cos(np.pi * t / total)) + 1e-5
            for j in range(len(P)):
                M[j] = .9 * M[j] + .1 * G[j]; V[j] = .999 * V[j] + .001 * G[j] ** 2
                P[j] = P[j] - (rate * (M[j] / (1 - .9 ** t)) / (np.sqrt(V[j] / (1 - .999 ** t)) + 1e-8)).astype('f')
    return P


def save(P, path):
    with open(path, 'wb') as o:
        o.write(struct.pack('>i', len(P) // 2))
        for l in range(0, len(P), 2):
            s = float(np.abs(P[l]).max()) / 32767
            o.write(struct.pack('>iif', *P[l].shape, s)); o.write(np.round(P[l] / s).astype('>i2').tobytes()); o.write(P[l + 1].astype('>f4').tobytes())


if __name__ == '__main__':
    p = argparse.ArgumentParser(); p.add_argument('data'); p.add_argument('out'); p.add_argument('--block', type=int); p.add_argument('--skip')
    p.add_argument('--hidden', default='64'); p.add_argument('--epochs', type=int, default=25); p.add_argument('--drop', type=float, default=.5); p.add_argument('--seed', type=int, default=0)
    p.add_argument('--l2', type=float, default=1e-4); p.add_argument('--weight', type=float, default=.3); p.add_argument('--near', type=float, default=1.)
    a = p.parse_args(); D = load(a.data); skip = set(open(a.skip).read().split()) if a.skip else set()
    T = [d for d in D if d[1] != a.block and d[0] not in skip]
    # Una obra larga pesa más que una corta, pero no en proporción: si no, mandarían tres libros de estudios
    w = np.concatenate([np.full(len(d[3]), len(d[3]) ** -a.weight, 'f') * d[4] ** a.near for d in T])
    P = train(np.concatenate([d[2] for d in T]), np.concatenate([d[3] for d in T]), (w / w.mean()).astype('f'), [int(h) for h in a.hidden.split('x')], a.epochs, a.drop, a.seed, l2=a.l2)
    save(P, a.out)
    if a.block is not None:
        V = [d for d in D if d[1] == a.block]; ok = sum(int((forward(P, d[2]).argmax(1) + 1 == d[3]).sum()) for d in V); n = sum(len(d[3]) for d in V)
        print(ok, n, f'{ok / n:.4f}')
    else: print('obras', len(T), 'dedos', len(w), 'bytes', os.path.getsize(a.out))
