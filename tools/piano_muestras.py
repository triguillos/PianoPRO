"""Prepara el banco del piano de la app (assets/piano) a partir de Salamander Grand Piano V3.

Uso:  python tools/piano_muestras.py <carpeta con los .flac> app/src/main/assets/piano
Necesita numpy y ffmpeg. Muestras: https://github.com/sfzinstruments/SalamanderGrandPiano (carpeta Samples),
una cada tres semitonos (A0, C1, D#1, F#1... C8), con las capas de fuerza de LAYERS. En la carpeta de entrada la
almohadilla del nombre puede ser «#» o «s» (Ds1v4.flac).

Salida:
  piano.ogg  todas las muestras seguidas, en estéreo a 48 kHz. Empieza con un chasquido de sincronía en SYNC,
             para que la app compruebe que el descodificador no ha movido nada.
  piano.txt  por muestra: tecla, última fuerza (velocity) de su capa, inicio, duración (en muestras) y ganancia.
"""
import os, subprocess, sys
import numpy as np

RATE = 48000
SYNC = 4800
GAP = 4800
# (capa de Salamander, última velocity MIDI con la que suena, cuánto se recorta su duración)
LAYERS = [(4, 45, 0.7), (8, 72, 0.85), (11, 98, 1.0), (14, 127, 1.0)]
NAMES = ["A", "C", "Ds", "Fs"]


def level(key):
    """Nivel al que se igualan las muestras (con la ganancia del índice): los agudos, más flojos, como en el piano."""
    return float(np.interp(key, [21, 72, 108], [0.1, 0.1, 0.05]))


def balance(x, key):
    """Los micrófonos dejan alguna nota muy a un lado y su vecina al otro: se acerca cada una a su sitio en el teclado
    (graves un poco a la izquierda, agudos a la derecha)."""
    l, r = np.sqrt((x[: RATE * 2 // 5] ** 2).mean(axis=0))
    now = 20 * np.log10(l / r)
    fix = 0.75 * (np.interp(key, [21, 64, 108], [3.5, 0, -3.5]) - now)
    x[:, 0] *= 10 ** (fix / 40)
    x[:, 1] *= 10 ** (-fix / 40)
    return x


def load(folder, name, layer):
    for n in (name, name.replace("s", "#")):
        p = os.path.join(folder, f"{n}v{layer}.flac")
        if os.path.exists(p):
            raw = subprocess.run(["ffmpeg", "-v", "error", "-i", p, "-f", "f32le", "-ar", str(RATE), "-ac", "2", "-"],
                                 check=True, capture_output=True).stdout
            return np.frombuffer(raw, dtype="<f4").reshape(-1, 2).copy()
    raise SystemExit(f"Falta {name}v{layer}.flac")


def seconds(key):
    """Los graves duran más que los agudos."""
    return float(np.interp(key, [21, 60, 84, 108], [8.5, 6.5, 4.0, 2.0]))


def trim(x, dur):
    """Quita el silencio inicial (para que la nota responda al instante) y apaga el final poco a poco."""
    env = np.abs(x).max(axis=1)
    peak = env[: RATE // 2].max()
    on = max(0, int(np.argmax(env > peak * 0.03)) - 48)
    x = x[on : on + int(dur * RATE)]
    x[:24] *= np.linspace(0, 1, 24)[:, None]
    n = int(len(x) * 0.45)
    x[-n:] *= (0.5 + 0.5 * np.cos(np.linspace(0, np.pi, n)))[:, None]
    return x


def main(src, dst):
    os.makedirs(dst, exist_ok=True)
    pcm = [np.zeros((SYNC, 2), "f4"), np.full((1, 2), 0.9, "f4"), np.zeros((GAP, 2), "f4")]
    pos = SYNC + 1 + GAP
    rows = []
    for i in range(30):
        key = 21 + 3 * i
        name = f"{NAMES[i % 4]}{(key - 12) // 12}"
        for layer, vel_hi, cut in LAYERS:
            x = balance(trim(load(src, name, layer), seconds(key) * cut), key)
            rms = float(np.sqrt((x[: RATE * 2 // 5] ** 2).mean()))
            g = 0.85 / float(np.abs(x).max())
            pcm += [x * g, np.zeros((GAP, 2), "f4")]
            rows.append(f"{key} {vel_hi} {pos} {len(x)} {level(key) / (rms * g):.4f}")
            pos += len(x) + GAP
    pcm.append(np.zeros((RATE, 2), "f4"))
    allpcm = np.concatenate(pcm)
    with open(os.path.join(dst, "piano.txt"), "w", newline="\n") as f:
        f.write(f"PIANO1 {RATE} {SYNC} {pos}\n" + "\n".join(rows) + "\n")
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ar", str(RATE), "-ac", "2", "-i", "-",
                    "-c:a", "libvorbis", "-q:a", "4", os.path.join(dst, "piano.ogg")], input=allpcm.astype("<f4").tobytes(), check=True)
    print(f"{len(rows)} muestras, {pos / RATE:.0f} s")


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
