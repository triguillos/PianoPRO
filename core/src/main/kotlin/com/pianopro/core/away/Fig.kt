package com.pianopro.core.away

import com.pianopro.core.notation.SimpleNotation

/** Dibujo de una pregunta del modo «Sin piano». Lo pinta la app; aquí solo se dice qué hay. */
sealed class Fig {
    /**
     * Un pentagrama con [text] en la notación de [SimpleNotation], con marcas opcionales detrás de cada nota:
     * `^` staccato, `>` acento, `_` tenuto, `~` ligada a la siguiente, `U`/`D` plica forzada hacia arriba o abajo, `f` calderón.
     * [clef]: 't' = sol, 'b' = fa, 'n' = solo ritmo (una línea).
     */
    data class Staff(val clef: Char, val text: String, val fifths: Int = 0, val meter: String? = null) : Fig() {
        val symbols: List<Symbol> by lazy { parse(text) }
    }

    /** Un trozo de teclado de [from] a [to] (MIDI) con teclas marcadas. */
    data class Keys(val from: Int, val to: Int, val marked: List<Int>) : Fig()

    /** Un matiz escrito como en la partitura («pp», «mf»…). */
    data class Dynamic(val text: String) : Fig()

    /** Regulador: crescendo o diminuendo. */
    data class Hairpin(val opens: Boolean) : Fig()

    /** Lo que hay dentro de un pentagrama. */
    sealed class Symbol {
        object Bar : Symbol()
        data class Note(val names: List<String>, val code: Char, val dotted: Boolean, val marks: String) : Symbol()
        data class Rest(val code: Char, val dotted: Boolean) : Symbol()
        val beats: Double get() = when (this) {
            is Note -> SimpleNotation.durationOf(code, dotted)
            is Rest -> SimpleNotation.durationOf(code, dotted)
            Bar -> 0.0
        }
    }

    companion object {
        private val TOK = Regex("^(?:(r)|((?:[A-G][#b]?\\d\\+?)+))([whqes])(\\.?)([\\^>_~UDf]*)$")
        fun parse(text: String): List<Symbol> = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.map { t ->
            if (t == "|") Symbol.Bar else {
                val m = TOK.find(t) ?: throw SimpleNotation.NotationException("Símbolo '$t' no válido")
                val code = m.groupValues[3][0]; val dot = m.groupValues[4] == "."
                if (m.groupValues[1] == "r") Symbol.Rest(code, dot)
                else Symbol.Note(m.groupValues[2].split('+').filter { it.isNotEmpty() }, code, dot, m.groupValues[5])
            }
        }

        /** Un ritmo («q e e h | w») dibujado en una sola línea. */
        fun rhythm(pattern: String, beats: Int): Staff =
            Staff('n', pattern.split(' ').filter { it.isNotEmpty() }.joinToString(" ") { if (it == "|" || it.startsWith("r")) it else "B4$it" }, meter = "$beats/4")
    }
}

/** Nombres de las notas en español. */
object NoteNames {
    private val ES = mapOf('C' to "Do", 'D' to "Re", 'E' to "Mi", 'F' to "Fa", 'G' to "Sol", 'A' to "La", 'B' to "Si")
    /** «F#4» → «Fa♯»; «Bb3» → «Si♭». */
    fun es(name: String): String = (ES[name[0]] ?: "?") + when { name.contains('#') -> "♯"; name.length > 1 && name[1] == 'b' -> "♭"; else -> "" }
    /** Escalón diatónico: C4 = 28. Sirve para colocar la nota en el pentagrama. */
    fun step(name: String): Int = "CDEFGAB".indexOf(name[0]) + 7 * name.last().digitToInt()
    /** Dónde está escrita: «2.ª línea», «3.er espacio», «línea adicional por debajo»… [clef] 't' o 'b'. */
    fun place(name: String, clef: Char): String {
        val p = step(name) - (if (clef == 'b') step("G2") else step("E4"))   // 0 = primera línea
        return when {
            p in 0..8 && p % 2 == 0 -> listOf("1.ª", "2.ª", "3.ª", "4.ª", "5.ª")[p / 2] + " línea"
            p in 0..8 -> listOf("1.er", "2.º", "3.er", "4.º")[p / 2] + " espacio"
            p == -1 -> "justo debajo del pentagrama"
            p == 9 -> "justo encima del pentagrama"
            p < 0 -> "con líneas adicionales por debajo"
            else -> "con líneas adicionales por encima"
        }
    }
}
