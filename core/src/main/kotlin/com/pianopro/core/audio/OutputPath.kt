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
         * ¿Ha ido atascada la salida en esta medida? [played] = muestras leídas en [elapsedMs] de reloj; [pending] = las que
         * tenía esperando, de un búfer de [buffer]: si le faltaban, la que no llega es la app, y cambiar de vía no arregla nada.
         */
        fun slow(played: Long, elapsedMs: Long, rate: Int, pending: Long, buffer: Int): Boolean =
            elapsedMs in WINDOW_MS..MAX_WINDOW_MS && pending * 2 >= buffer && played < MIN_PACE * rate * elapsedMs / 1000
    }
}
