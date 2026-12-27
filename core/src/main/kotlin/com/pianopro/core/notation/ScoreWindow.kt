package com.pianopro.core.notation

/**
 * Un sistema de la partitura dibujada (los pentagramas que suenan a la vez), en dp desde arriba: lo que ocupa de verdad, con líneas
 * adicionales, dedos y pedal ([top] a [bottom]), y dónde están sus pentagramas ([staffTop] a [staffBottom]).
 */
data class SystemBox(val top: Int, val staffTop: Int, val staffBottom: Int, val bottom: Int) {
    val height get() = bottom - top
}

/** Partitura dentro de una ventana (tutor): cuánto mide, a qué tamaño se dibuja y dónde se coloca para que el sistema que suena se vea entero. */
object ScoreWindow {
    /** Aire por encima y por debajo del sistema. */
    const val MARGIN = 4
    /** Por debajo de este tamaño las notas no se leen bien a la distancia del atril. */
    const val MIN_ZOOM = 0.55

    /** Los sistemas que manda la página: «arriba,pentagrama,fin del pentagrama,abajo» separados por «;». */
    fun parse(s: String): List<SystemBox> = s.split(';').mapNotNull { r ->
        val v = r.split(',').mapNotNull { it.trim().toIntOrNull() }
        if (v.size == 4 && v[3] > v[0]) SystemBox(v[0], v[1], v[2], v[3]) else null
    }

    private fun need(boxes: List<SystemBox>) = (boxes.maxOfOrNull { it.height } ?: 0) + 2 * MARGIN

    /**
     * Alto de la ventana: el de siempre ([usual]) si cabe en [room], y más si algún sistema lo necesita. Con el tamaño ya en el
     * mínimo puede pasar de [room]: antes de cortar el pentagrama, se desplaza la pantalla.
     */
    fun height(boxes: List<SystemBox>, room: Int, usual: Int): Int =
        if (boxes.isEmpty()) usual else maxOf(need(boxes), minOf(usual, room))

    /** Tamaño al que hay que volver a dibujar para que el sistema más alto quepa en [room], o null si ya vale así. */
    fun smallerZoom(boxes: List<SystemBox>, zoom: Double, room: Int): Double? {
        val tall = boxes.maxOfOrNull { it.height } ?: return null
        if (need(boxes) <= room || zoom <= MIN_ZOOM) return null
        val z = Math.floor(zoom * (room - 2 * MARGIN) / tall * 100) / 100
        return z.coerceIn(MIN_ZOOM, maxOf(MIN_ZOOM, zoom - 0.01))
    }

    /** Desplazamiento de la ventana para ver entero el sistema del cursor, que va de [cursorTop] a [cursorTop] + [cursorHeight]. */
    fun scroll(boxes: List<SystemBox>, cursorTop: Int, cursorHeight: Int): Int {
        val mid = cursorTop + cursorHeight / 2
        val b = boxes.minByOrNull { Math.abs((it.staffTop + it.staffBottom) / 2 - mid) }
        return maxOf(0, (b?.top ?: (cursorTop - MARGIN)) - MARGIN)
    }
}
