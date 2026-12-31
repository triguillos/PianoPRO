package com.pianopro.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/** Nombres de las 7 notas (índice 0 = Do … 6 = Si), en el orden de [NoteColors.PALETTE]. */
val LETTER_NAMES = listOf("Do", "Re", "Mi", "Fa", "Sol", "La", "Si")

/**
 * Colores de notas al estilo Figurenotes / campanas Montessori: Do rojo, Re naranja, Mi amarillo, Fa verde,
 * Sol azul, La añil, Si violeta. Se elige con un botón de la barra de arriba y vale para toda la app:
 * cada nota (Do…Si) se puede marcar o desmarcar por separado.
 * Las teclas negras no se pintan; en la partitura, una nota alterada lleva el color de su nombre (Fa# verde).
 */
object NoteColors {
    /** Por nombre de nota: Do, Re, Mi, Fa, Sol, La, Si. El amarillo es algo más oscuro para que se lea sobre blanco. */
    val PALETTE = listOf(0xFFE53935, 0xFFFB8C00, 0xFFF2C40F, 0xFF43A047, 0xFF1E88E5, 0xFF3949AB, 0xFF8E24AA).map { Color(it) }
    private val HEX = listOf("#E53935", "#FB8C00", "#F2C40F", "#43A047", "#1E88E5", "#3949AB", "#8E24AA")
    private val WHITE_INDEX = intArrayOf(0, -1, 1, -1, 2, 3, -1, 4, -1, 5, -1, 6)

    private var prefs: android.content.SharedPreferences? = null
    /** Notas que se pintan (0 = Do … 6 = Si). */
    var letters by mutableStateOf<Set<Int>>(emptySet()); private set

    fun init(ctx: android.content.Context) {
        if (prefs != null) return
        prefs = ctx.getSharedPreferences("ajustes", android.content.Context.MODE_PRIVATE)
        val p = prefs!!
        letters = p.getString("colores_letras", null)?.split(',')?.mapNotNull { it.trim().toIntOrNull() }?.filter { it in 0..6 }?.toSet()
            // Ajuste de versiones anteriores (ninguno, 1, 3 o 7 colores)
            ?: when (p.getString("colores_notas", null)) { "ONE" -> setOf(0); "THREE" -> setOf(0, 2, 4); "SEVEN" -> (0..6).toSet(); else -> emptySet() }
    }

    private fun save() { prefs?.edit()?.putString("colores_letras", letters.sorted().joinToString(","))?.apply() }
    fun toggle(i: Int) { letters = if (i in letters) letters - i else letters + i; save() }
    fun setAll(on: Boolean) { letters = if (on) (0..6).toSet() else emptySet(); save() }

    /** Colores por nombre (Do…Si) para la partitura, o null si no hay ninguno. */
    fun letterHex(l: Set<Int> = letters): List<String?>? =
        if (l.isEmpty()) null else HEX.mapIndexed { i, h -> if (i in l) h else null }

    /** Color de una tecla (MIDI) si es blanca y su nota se pinta. */
    fun keyColor(midi: Int, l: Set<Int> = letters): Color? {
        val i = WHITE_INDEX[((midi % 12) + 12) % 12]
        return if (i >= 0 && i in l) PALETTE[i] else null
    }
}
