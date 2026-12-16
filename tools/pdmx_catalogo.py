# Prepara el catálogo de partituras libres PDMX para el buscador de PianoPRO.
#
# Entrada (carpeta pdmx/, descargada de https://zenodo.org/records/15571083):
#   PDMX.csv y mid.tar.gz
# Salida (carpeta pdmx/catalogo/):
#   catalogo.tsv.gz  -> una línea por partitura (ver COLUMNAS)
#   pdmx-NNN.zip     -> los MIDI, 500 por fichero; la entrada se llama <n>.mid
#
# Solo entran las partituras del subconjunto «no_license_conflict» (dominio público o CC0 sin dudas de licencia)
# y «deduplicated» (una versión de cada canción), y se descartan las que casi nadie ha visto.
#
# Uso: python -I tools/pdmx_catalogo.py pdmx
import csv, gzip, io, math, os, sys, tarfile, zipfile

POR_ZIP = 500
COLUMNAS = ["n", "titulo", "autor", "piano", "dificultad", "compases", "segundos", "popularidad", "licencia", "genero"]


def limpio(s):
    s = (s or "").replace("\t", " ").replace("\n", " ").strip()
    return "" if s == "NA" else s


def main(carpeta):
    filas = []
    with open(os.path.join(carpeta, "PDMX.csv"), encoding="utf-8", errors="replace") as f:
        for r in csv.DictReader(f):
            if r["subset:no_license_conflict"] != "True" or r["subset:deduplicated"] != "True" or r["mid"] == "NA":
                continue
            fav, vistas, nota = int(float(r["n_favorites"] or 0)), int(float(r["n_views"] or 0)), float(r["rating"] or 0)
            if fav < 1 and vistas < 40 and nota <= 0:
                continue
            try:
                progs = [int(p) for p in r["tracks"].split("-") if p != ""]
            except ValueError:
                progs = []
            piano = 1 if progs and all(0 <= p <= 7 for p in progs) and len(progs) <= 2 else 0
            titulo = limpio(r["title"]) or limpio(r["song_name"]) or "Sin título"
            autor = limpio(r["composer_name"]) or limpio(r["artist_name"])
            pop = round(math.log10(1 + vistas) + 2 * math.log10(1 + fav) + nota / 2, 2)
            filas.append(dict(mid=r["mid"][2:], titulo=titulo, autor=autor, piano=piano,
                              dificultad=limpio(r["complexity"]) or "0", compases=limpio(r["song_length.bars"]) or "0",
                              segundos=str(int(float(r["song_length.seconds"] or 0))), popularidad=pop,
                              licencia="CC0" if r["license"] == "cc-zero" else "DP", genero=limpio(r["genres"])))
    # Las más populares primero: así los ficheros más pedidos quedan juntos
    filas.sort(key=lambda x: -x["popularidad"])
    por_ruta = {}
    for i, x in enumerate(filas):
        x["n"] = i
        por_ruta[x["mid"]] = i
    salida = os.path.join(carpeta, "catalogo")
    os.makedirs(salida, exist_ok=True)
    datos = {}
    with tarfile.open(os.path.join(carpeta, "mid.tar.gz")) as t:
        for m in t:
            if m.isfile() and m.name in por_ruta:
                datos[por_ruta[m.name]] = t.extractfile(m).read()
    filas = [x for x in filas if x["n"] in datos]
    # renumerar por si falta algún MIDI
    nuevos = {}
    for i, x in enumerate(filas):
        nuevos[i] = datos[x["n"]]
        x["n"] = i
    for z in range(0, len(filas), POR_ZIP):
        with zipfile.ZipFile(os.path.join(salida, "pdmx-%03d.zip" % (z // POR_ZIP)), "w", zipfile.ZIP_DEFLATED) as zf:
            for i in range(z, min(z + POR_ZIP, len(filas))):
                zf.writestr("%d.mid" % i, nuevos[i])
    buf = io.StringIO()
    buf.write("\t".join(COLUMNAS) + "\n")
    for x in filas:
        buf.write("\t".join(str(x[c]) for c in COLUMNAS) + "\n")
    with gzip.open(os.path.join(salida, "catalogo.tsv.gz"), "wb", 9) as g:
        g.write(buf.getvalue().encode("utf-8"))
    print(len(filas), "partituras,", (len(filas) + POR_ZIP - 1) // POR_ZIP, "zips,", sum(x["piano"] for x in filas), "de piano")


if __name__ == "__main__":
    main(sys.argv[1])
