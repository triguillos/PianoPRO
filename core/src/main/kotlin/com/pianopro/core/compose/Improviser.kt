package com.pianopro.core.compose

import kotlin.random.Random

/**
 * Improvisación sin fin: la app toca sola, sección a sección, en el estilo elegido. Cada vuelta del tema
 * (A A B A') sube un poco la intensidad; de vez en cuando modula, cambia la figura de la izquierda o
 * estrena un tema nuevo, para que no se repita. Se le puede cambiar el estilo, la tonalidad o la energía
 * mientras suena: el cambio entra en la sección siguiente.
 *
 * Todo en pulsos de negra contados desde el principio de la improvisación.
 */
class Improviser(style: ComposeStyle, private val fixedKey: Key? = null, seed: Long = System.nanoTime()) {

    /** Un trozo listo para tocar. */
    data class Chunk(val notes: List<N>, val chords: List<HSpan>, val from: Double, val to: Double, val section: String, val key: Key, val style: ComposeStyle)

    private val rnd = Random(seed)
    var style: ComposeStyle = style; private set
    private var key: Key = fixedKey ?: Composer.chooseKey(style, ComposeRequest(), rnd)
    private var writer = PieceWriter(style, key, rnd)
    /** Pulso global en que empieza el escritor actual. */
    private var base = 0.0
    private var queue = ArrayDeque<Char>()
    private var cycle = 0
    private var pendingStyle: ComposeStyle? = null
    private var pendingKey: Key? = null
    /** 0 tranquilo, 1 normal, 2 intenso. */
    var energyLevel = 1
    var position = 0.0; private set

    init { queue.addLast('I') }

    fun changeStyle(s: ComposeStyle) { pendingStyle = s }
    fun changeKey(k: Key?) { pendingKey = k ?: Composer.chooseKey(style, ComposeRequest(), rnd) }

    private fun planCycle() {
        cycle++
        // Una vuelta: A A B A', a veces con puente; cada dos vueltas, novedad
        val c = mutableListOf('A', 'A', 'B', 'R')
        if (cycle % 3 == 0) c.add(3, 'C')
        queue.addAll(c)
    }

    private fun renew(newStyle: ComposeStyle?, newKey: Key?) {
        if (newStyle != null) style = newStyle
        if (newKey != null) key = newKey
        base += writer.cursor
        writer = PieceWriter(style, key, rnd)
    }

    /** La sección siguiente. */
    fun next(): Chunk {
        if (queue.isEmpty()) {
            // Novedades al empezar cada vuelta (salvo la primera)
            val ps = pendingStyle; val pk = pendingKey
            pendingStyle = null; pendingKey = null
            when {
                ps != null || pk != null -> renew(ps, pk ?: if (ps != null && fixedKey == null) Composer.chooseKey(ps, ComposeRequest(), rnd) else null)
                cycle >= 1 && cycle % 2 == 0 && fixedKey == null -> {
                    // Modulación: un tono arriba, a la dominante o al relativo
                    val k = rnd.pickW(key.shift(2) to 1.0, key.dominant() to 1.0, key.relative().copy(scale = if (key.minor) Scale.MAYOR else style.scales.firstOrNull { it.minorish } ?: Scale.MENOR) to 0.8)
                    renew(null, k)
                }
                cycle >= 1 && cycle % 3 == 0 -> { writer.newTheme(); renew(null, null) }
            }
            planCycle()
        } else if (pendingStyle != null || pendingKey != null) {
            val ps = pendingStyle; val pk = pendingKey
            pendingStyle = null; pendingKey = null
            renew(ps, pk ?: if (ps != null && fixedKey == null) Composer.chooseKey(ps, ComposeRequest(), rnd) else null)
            queue.clear(); planCycle()
        }
        val kind = queue.removeFirst()
        writer.energy = energyLevel - 1 + minOf(2, cycle / 2)
        val from = writer.cursor
        writer.section(kind, queue.firstOrNull())
        val notes = writer.notesFrom(from).map { it.copy(start = it.start + base, vel = (it.vel + (energyLevel - 1) * 8).coerceIn(20, 120)) }
        val chords = writer.chordsFrom(from).map { it.copy(start = it.start + base) }
        writer.forget(from)
        position = base + writer.cursor
        return Chunk(notes, chords, base + from, base + writer.cursor, Composer.SECTION_NAMES[kind] ?: kind.toString(), key, style)
    }

    /** Coda para terminar bien cuando el alumno pide parar. */
    fun ending(): Chunk {
        val from = writer.cursor
        writer.section('K')
        val sc = writer.score("", 100.0)   // añade el acorde final de la derecha
        val notes = sc.notes.filter { it.startBeat >= from - 1e-6 }.map { N(it.pitch, it.startBeat + base, it.durationBeats, it.velocity, it.hand) }
        val chords = writer.chordsFrom(from).map { it.copy(start = it.start + base) }
        position = base + writer.cursor
        return Chunk(notes, chords, base + from, base + writer.cursor, "Coda", key, style)
    }
}
