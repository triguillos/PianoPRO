import struct, sys
def chunks(data, off, end):
    while off < end:
        cid = data[off:off+4]; sz = struct.unpack_from('<I', data, off+4)[0]
        yield cid, off+8, sz
        off += 8 + sz + (sz & 1)
class SF2:
    def __init__(s, path):
        d = open(path,'rb').read(); s.d=d
        assert d[:4]==b'RIFF'
        s.sub={}
        for cid,o,sz in chunks(d,12,len(d)):
            if cid==b'LIST':
                t=d[o:o+4]
                for c2,o2,sz2 in chunks(d,o+4,o+sz): s.sub[c2]=(o2,sz2)
        o,sz=s.sub[b'smpl']; s.smpl=memoryview(d)[o:o+sz].cast('h')
        def recs(name,fmt):
            o,sz=s.sub[name]; n=struct.calcsize(fmt); return [struct.unpack_from(fmt,d,o+i*n) for i in range(sz//n)]
        s.phdr=recs(b'phdr','<20sHHHIII'); s.pbag=recs(b'pbag','<HH'); s.pgen=recs(b'pgen','<HH')
        s.inst=recs(b'inst','<20sH'); s.ibag=recs(b'ibag','<HH'); s.igen=recs(b'igen','<HH')
        s.shdr=recs(b'shdr','<20sIIIIIBbHH')
    def name(s,b): return b.split(b'\0')[0].decode('latin1')
    def presets(s):
        return [(p[2],p[1],s.name(p[0]),i) for i,p in enumerate(s.phdr[:-1])]
    def _zones(s,bags,gens,a,b):
        zs=[]
        for bi in range(a,b):
            g0=bags[bi][0]; g1=bags[bi+1][0]
            z={}
            for gi in range(g0,g1):
                op,amt=gens[gi]; z[op]=amt
            zs.append(z)
        return zs
    def regions(s, pi):
        p=s.phdr[pi]; pz=s._zones(s.pbag,s.pgen,p[3],s.phdr[pi+1][3])
        pglob={} 
        if pz and 41 not in pz[0]: pglob=pz.pop(0)
        out=[]
        for z in pz:
            if 41 not in z: continue
            pzz=dict(pglob); pzz.update(z)
            ii=z[41]; inst=s.inst[ii]
            iz=s._zones(s.ibag,s.igen,inst[1],s.inst[ii+1][1])
            iglob={}
            if iz and 53 not in iz[0]: iglob=iz.pop(0)
            for zz in iz:
                if 53 not in zz: continue
                r=dict(iglob); r.update(zz)
                out.append((pzz,r,s.name(inst[0])))
        return out
def s16(v): return v-65536 if v>=32768 else v
def rng(v): return (v&255, v>>8)
