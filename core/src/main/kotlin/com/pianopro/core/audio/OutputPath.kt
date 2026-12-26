package com.pianopro.core.audio

/**
 * Por dónde sale el sonido de la app. La vía rápida tiene menos retraso, pero en alguna tablet el sistema la lee a
 * una décima parte de su velocidad y no se oye nada: por eso solo se usa donde el retraso importa ([choose]) y se vigila ([slow]).
 */
enum class OutputPath(val label: String) {
    RAPIDA("rápida"), NORMAL("normal"), PROFUNDA("profunda");

    companion object {
        /** Por debajo de esta parte de la velocidad real, la salida va atascada. */
        const val MIN_PACE = 0.6
        /** Lo que tarda en arrancar una salida: hasta entonces no se mide. */
        const val WARMUP_MS = 1000L
        const val WINDOW_MS = 1000L
        /** Un hueco mayor entre medidas es que la app ha estado parada, no la salida. */
        private const val MAX_WINDOW_MS = 3000L

        /** [live] = tocar con la app como instrumento (orquesta, acompañador). [slow] = vías que ya han ido atascadas. */
        fun choose(live: Boolean, slow: Set<OutputPath>): OutputPath =
            entries.filter { live || it != RAPIDA }.let { l -> l.firstOrNull { it !in slow } ?: l.last() }

        /**
         * Texto para recordar entre arranques las vías atascadas de este sistema ([build]). Solo se guarda la rápida: si un día
         * fallaran las demás por algo pasajero, recordarlo dejaría al aparato sin su mejor salida para siempre.
         */
        fun note(slow: Set<OutputPath>, build: String): String = if (RAPIDA in slow) "$build|${RAPIDA.name}" else ""

        /** Lo guardado con [note], o nada si es de otra versión del sistema: tras una actualización se vuelve a probar. */
        fun recall(saved: String?, build: String): Set<OutputPath> = if (saved == "$build|${RAPIDA.name}") setOf(RAPIDA) else emptySet()

        /**
         * ¿Ha ido atascada la salida en esta medida? [played] = muestras leídas en [elapsedMs] de reloj; [pending] = las que
         * tenía esperando, de un búfer de [buffer]: si le faltaban, la que no llega es la app, y cambiar de vía no arregla nada.
         */
        fun slow(played: Long, elapsedMs: Long, rate: Int, pending: Long, buffer: Int): Boolean =
            elapsedMs in WINDOW_MS..MAX_WINDOW_MS && pending * 2 >= buffer && played < MIN_PACE * rate * elapsedMs / 1000
    }
}
