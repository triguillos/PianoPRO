"""Extrae instrumentos de un SoundFont (SF2) a un formato compacto (.psf) que lee PianoPRO."""
import sf2, struct, sys
from sf2 import s16

DEF = {8:13500, 21:-12000,22:0,23:-12000,24:0,25:-12000,26:-12000,27:-12000,28:-12000,29:0,30:-12000,
       33:-12000,34:-12000,35:-12000,36:-12000,37:0,38:-12000,56:100}
SIGNED = set(range(0,64)) - {41,43,44,53,54,57}
# Parámetros que se guardan como float, en este orden (unidades SF2 crudas; las convierte el lector Kotlin)
FLOATS = [48,51,52,56,17,8,9, 33,34,35,36,37,38,39,40, 25,26,27,28,29,30,31,32, 7,11, 21,22,5,10,13, 23,24,6, 16]

def val(z, op):
    v = z.get(op)
    if v is None: return None
    return s16(v) if op in SIGNED else v

GLOBAL = {}      # muestra -> (desplazamiento en muestras dentro de muestras.pcm, longitud)
GLOBAL_PCM = []

def global_sample(s, si, s0, s1):
    key = (si, s0, s1)
    if key not in GLOBAL:
        GLOBAL[key] = (len(GLOBAL_PCM), s1 - s0)
        GLOBAL_PCM.extend(s.smpl[s0:s1]); GLOBAL_PCM.extend([0]*8)
    return GLOBAL[key]

def extract(s, preset_index, out_path):
    regs = s.regions(preset_index)
    samples = []; sample_ids = {}; recs = []
    for pz, iz, _ in regs:
        kr = (0,127); vr=(0,127)
        for z in (pz, iz):
            if 43 in z: lo,hi = sf2.rng(z[43]); kr=(max(kr[0],lo),min(kr[1],hi))
            if 44 in z: lo,hi = sf2.rng(z[44]); vr=(max(vr[0],lo),min(vr[1],hi))
        if kr[0]>kr[1] or vr[0]>vr[1]: continue
        si = iz[53]; name,start,end,ls,le,rate,opitch,corr,link,typ = s.shdr[si]
        corr = corr if corr<128 else corr-256
        def off(fine, coarse): return (val(iz,fine) or 0) + 32768*(val(iz,coarse) or 0)
        st = start + off(0,4); en = end + off(1,12); ls2 = ls + off(2,45); le2 = le + off(3,50)
        # Cada muestra se guarda una sola vez en el banco común aunque la usen varias regiones o instrumentos
        if start <= st and en <= end: s0, s1 = start, end
        else: s0, s1 = st, en
        goff, glen = global_sample(s, si, s0, s1)
        if (goff, glen) not in sample_ids: sample_ids[(goff, glen)] = len(samples); samples.append((goff, glen))
        sid = sample_ids[(goff, glen)]
        base = st - s0      # posiciones relativas al principio de la muestra
        root = val(iz,58) if (val(iz,58) is not None and val(iz,58)>=0) else opitch
        mode = (val(iz,54) or 0) & 3
        excl = val(iz,57) or 0
        fl = []
        for op in FLOATS:
            v = val(iz,op); v = DEF.get(op,0) if v is None else v
            pv = val(pz,op)
            if pv is not None: v += pv
            if op == 52: v += corr
            fl.append(float(v))
        recs.append(struct.pack('<8B6i', kr[0],kr[1],vr[0],vr[1],root,mode,excl,0, sid,
                                base, base+(en-st), base+(ls2-st), base+(le2-st), rate) + struct.pack(f'<{len(FLOATS)}f',*fl))
    with open(out_path,'wb') as f:
        f.write(b'PSF2'); f.write(struct.pack('<HHI', len(FLOATS), len(recs), len(samples)))
        for goff, glen in samples: f.write(struct.pack('<ii', goff, glen))
        for r in recs: f.write(r)
    return len(recs), sum(l for _, l in samples)

if __name__ == '__main__':
    s = sf2.SF2(sys.argv[1]); idx = {(b,p):i for b,p,n,i in s.presets()}
    outdir = sys.argv[2]
    specs = sys.argv[3:]
    if len(specs) == 1 and specs[0].startswith('@'): specs = open(specs[0][1:]).read().split()
    for spec in specs:
        name, bp = spec.split('=')
        b,p = map(int, bp.split(':'))
        n, np_ = extract(s, idx[(b,p)], f'{outdir}/{name}.psf')
        print(name, n, 'regiones', round(np_*2/1024), 'KB')
    with open(f'{outdir}/muestras.pcm','wb') as f: f.write(struct.pack(f'<{len(GLOBAL_PCM)}h', *GLOBAL_PCM))
    print('muestras.pcm', round(len(GLOBAL_PCM)*2/1048576, 1), 'MB')
