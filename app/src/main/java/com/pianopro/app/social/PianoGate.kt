package com.pianopro.app.social

/**
 * «Puerta» del micrófono en la llamada: se cierra en cuanto suena el piano (lo tocado aquí o lo que llega del otro)
 * y se vuelve a abrir cuando lleva un momento en silencio. Así por la llamada solo va la voz y no el piano,
 * que el otro ya oye en su propio piano por MIDI (sin retraso) y que por el micro le llegaría repetido y tarde.
 *
 * Se decide con las notas MIDI, no escuchando el sonido: no añade ningún retraso ni a las notas ni a la voz.
 * Con el pedal pisado el sonido dura más, así que se espera un poco más antes de abrir.
 */
class PianoGate(private val onChange: (open: Boolean) -> Unit) {
    /** Teclas pulsadas: fuente (0 = este piano, 1 = el del otro) * 128 + nota. */
    private val held = HashSet<Int>()
    private val pedal = BooleanArray(2)
    @Volatile private var lastActivityMs = 0L
    @Volatile private var open = true
    @Volatile private var running = true

    private val timer = Thread({
        try {
            while (running) {
                Thread.sleep(40)
                val quiet = synchronized(held) { held.isEmpty() }
                val tail = if (pedal[0] || pedal[1]) PEDAL_TAIL_MS else TAIL_MS
                if (!open && quiet && System.currentTimeMillis() - lastActivityMs > tail) set(true)
            }
        } catch (_: InterruptedException) {}
    }, "PianoPRO-puerta-micro").apply { isDaemon = true; start() }

    fun noteOn(source: Int, pitch: Int) {
        synchronized(held) { held += source * 128 + pitch }
        lastActivityMs = System.currentTimeMillis()
        if (open) set(false)          // al momento: la primera nota ya no entra por el micro
    }

    fun noteOff(source: Int, pitch: Int) {
        synchronized(held) { held -= source * 128 + pitch }
        lastActivityMs = System.currentTimeMillis()
    }

    fun pedal(source: Int, down: Boolean) {
        pedal[source] = down
        lastActivityMs = System.currentTimeMillis()
    }

    /** Lo que suena del otro se ha cortado (fin de sesión, conexión perdida): se olvidan sus teclas. */
    fun clearSource(source: Int) {
        synchronized(held) { held.removeAll { it / 128 == source } }
        pedal[source] = false
    }

    private fun set(o: Boolean) { open = o; runCatching { onChange(o) } }

    fun close() { running = false; timer.interrupt() }

    companion object {
        /** Silencio que hace falta (tras soltar la última tecla) para volver a abrir el micro. */
        const val TAIL_MS = 450L
        const val PEDAL_TAIL_MS = 1500L
    }
}
