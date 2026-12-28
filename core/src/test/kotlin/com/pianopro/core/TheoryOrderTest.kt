package com.pianopro.core

import com.pianopro.core.curriculum.*
import com.pianopro.core.ear.EarKind
import com.pianopro.core.midi.MidiFileReader
import com.pianopro.core.model.Score
import com.pianopro.core.notation.PopArranger
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * La teoría va por delante de los ejercicios: lo que pide una unidad (grados, tipos de acorde, intervalos, figuras, acordes del cifrado, pedal)
 * está explicado en su teoría o en la de una anterior.
 */
class TheoryOrderTest {
    /** Cada camino empieza de cero: Piano moderno por un lado y, por otro, Iniciación y los diez cursos del conservatorio. */
    private val paths: List<List<StudyUnit>> = listOf(
        UnitCourses.course("pop")!!.units,
        UnitCourses.all.filter { it.id != "pop" }.flatMap { it.units },
    )

    private val quality = mapOf("" to "mayor", "m" to "menor", "7" to "séptima", "maj7" to "maj7|séptima mayor", "m7" to "m7|séptima menor", "dim" to "disminuido",
        "aug" to "aumentado", "dim7" to "séptima disminuida", "sus4" to "sus4")
    private val interval = mapOf("2m" to "(2\\.ª|segunda) menor", "2M" to "(2\\.ª|segunda) mayor", "3m" to "(3\\.ª|tercera) (mayor[^.]* y la )?menor", "3M" to "(3\\.ª|tercera) mayor",
        "4J" to "(4\\.ª|cuarta) justa", "4A" to "tritono", "5J" to "(5\\.ª|quinta) justa", "6m" to "(6\\.ª|sexta) (mayor[^.]* y la )?menor", "6M" to "(6\\.ª|sexta) mayor",
        "7m" to "(7\\.ª|séptima) menor", "7M" to "(7\\.ª|séptima) mayor", "8J" to "octava")
    private val figure = mapOf("w" to "redonda", "h" to "blanca", "q" to "negra", "e" to "corchea", "s" to "semicorchea", "rq" to "silencio", "rh" to "silencio",
        "re" to "silencio de corchea", "h." to "puntillo", "q." to "puntillo", "e." to "corchea con puntillo")

    private fun unitTheory(u: StudyUnit) = u.lesson.sections.joinToString("\n") { it.title + ". " + it.text } + "\n"

    /** Palabra o cifrado suelto: «V» no vale por «IV» ni «C» por «C7» o «Cmaj7». */
    private fun says(theory: String, what: String, ignoreCase: Boolean = true) =
        Regex("(?<![\\p{L}\\d])(?:$what)(?![\\p{L}\\d♯♭#])", if (ignoreCase) setOf(RegexOption.IGNORE_CASE) else emptySet()).containsMatchIn(theory)

    private fun forEachUnit(check: (unit: StudyUnit, theory: String) -> Unit) {
        for (path in paths) { val theory = StringBuilder(); for (u in path) { theory.append(unitTheory(u)); check(u, theory.toString()) } }
    }

    private fun pieces(u: StudyUnit) = u.step.items.flatMap { i -> i.options.map { i to it } }

    @Test fun loQuePideElOidoYaEstaExplicado() {
        val missing = mutableListOf<String>()
        forEachUnit { u, theory ->
            for ((_, p) in pieces(u)) {
                val spec = (p.source as? PieceSource.Oido)?.spec ?: continue
                for (o in spec.options) {
                    val ok = when (spec.kind) {
                        EarKind.GRADOS -> says(theory, Regex.escape(o), ignoreCase = false)
                        EarKind.CALIDAD -> says(theory, quality.getValue(o))
                        EarKind.INTERVALO -> says(theory, interval.getValue(o))
                        EarKind.RITMO -> says(theory, "(?:${figure.getValue(o)})(?:e?s)?")
                        EarKind.MELODIA -> true
                    }
                    if (!ok) missing += "${u.id} «${p.title}»: $o"
                }
                if (spec.kind == EarKind.GRADOS && !says(theory, "cadencia")) missing += "${u.id} «${p.title}»: cadencia"
            }
        }
        assertEquals(emptyList(), missing.distinct())
    }

    @Test fun losAcordesDelCifradoYaEstanExplicados() {
        val missing = mutableListOf<String>()
        val theory = StringBuilder()
        for (u in UnitCourses.course("pop")!!.units) {
            theory.append(unitTheory(u))
            for ((item, p) in pieces(u)) {
                val pop = p.source as? PieceSource.Pop ?: continue
                if (p.id.startsWith("pop-tuya-")) continue
                // Un acorde nuevo de una pieza opcional puede explicarlo su propia ficha
                val known = theory.toString().replace("♭", "b").replace("#", "♯") + "\n" + item.note.orEmpty() + "\n" + p.note.orEmpty()
                for (c in PopArranger.build(pop.spec, p.title).chords.map { it.text.replace("#", "♯").replace("♭", "b") }.distinct()) {
                    val m = Regex("([A-G][♯b]?)(.*)").matchEntire(c)!!
                    val suffix = m.groupValues[2]
                    // Los de cuatro notas y los suspendidos valen también si se explicó su tipo: Em7 sale de Mi menor y de «m7»
                    val byType = suffix in setOf("maj7", "m7", "sus4", "sus2") && says(known, suffix)
                    if (!says(known, Regex.escape(c), ignoreCase = false) && !byType) missing += "${u.id} «${p.title}»: $c"
                }
            }
        }
        assertEquals(emptyList(), missing.distinct())
    }

    @Test fun elPedalNoSePideAntesDeEnsenarlo() {
        fun score(s: PieceSource.Repertorio): Score = s.apply(MidiFileReader.read(File("../app/src/main/assets/${s.assetPath}").readBytes(), "x"))
        val cache = HashMap<PieceSource, Boolean>()
        for (u in paths[1].takeWhile { it.id != "esc1-p34" }) for ((_, p) in pieces(u)) {
            val s = p.source as? PieceSource.Repertorio ?: continue
            assertTrue(cache.getOrPut(s) { score(s).pedal.isEmpty() }, "${u.id} «${p.title}» lleva pedal")
        }
    }

    @Test fun unaObraConElMismoIdEsSiempreLaMisma() {
        val byId = paths.flatten().flatMap { u -> pieces(u).map { it.second } }.groupBy { it.id }
        assertEquals(emptyMap(), byId.mapValues { (_, l) -> l.map { it.source }.distinct() }.filterValues { it.size > 1 })
    }
}
