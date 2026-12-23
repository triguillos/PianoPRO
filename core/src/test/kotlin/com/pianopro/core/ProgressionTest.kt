package com.pianopro.core

import com.pianopro.core.curriculum.Item
import com.pianopro.core.curriculum.ItemKind
import com.pianopro.core.curriculum.Piece
import com.pianopro.core.curriculum.PieceSource
import com.pianopro.core.curriculum.SchoolCourse
import com.pianopro.core.curriculum.SchoolEB1
import com.pianopro.core.curriculum.Substitutions
import com.pianopro.core.curriculum.UnitCourses
import com.pianopro.core.curriculum.isSlowStage
import com.pianopro.core.eval.Evaluator
import com.pianopro.core.eval.Performance
import com.pianopro.core.eval.PlayedNote
import com.pianopro.core.midi.MidiFileReader
import com.pianopro.core.model.Hand
import com.pianopro.core.model.MarkKind
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import com.pianopro.core.musicxml.MusicXmlWriter
import com.pianopro.core.notation.SongBook
import com.pianopro.core.notation.WrittenPiece
import com.pianopro.core.progress.EvalRecord
import com.pianopro.core.progress.Locks
import com.pianopro.core.progress.UserProfile
import com.pianopro.core.technique.TechniqueGenerator
import com.pianopro.core.technique.TechniqueHands
import com.pianopro.core.technique.TechniqueSpec
import com.pianopro.core.technique.TechniqueType
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Orden de lo que se enseña: ninguna pieza obligatoria pide algo que aún no se ha explicado, y los cambios de obras no cierran lo ya pasado. */
class ProgressionTest {
    private fun scoreOf(p: Piece): Score? = when (val s = p.source) {
        is PieceSource.Escrita -> WrittenPiece.build(s.spec, p.title)
        is PieceSource.Tecnica -> TechniqueGenerator.build(s.spec)
        is PieceSource.Cancion -> SongBook.build(s.songId, s.arrangement, s.transpose)
        is PieceSource.Repertorio -> s.apply(MidiFileReader.read(java.io.File("../app/src/main/assets/${s.assetPath}").readBytes(), p.title))
        else -> null
    }

    /**
     * Unidad en la que se enseña cada cosa. El número es el de la unidad (15 = 1.5); los de 1.º de Básicas llevan 100 más.
     */
    private enum class Concepto(val unidad: Int, val que: String) {
        TERNARIO(15, "compás de 3/4"), DOS_POR_CUATRO(15, "compás de 2/4"), COMPUESTO(121, "compás de 6/8 o 3/8"), PARTIDO(112, "compás de 2/2"),
        SILENCIO(21, "silencios"), FUERA_DE_DO(23, "notas fuera de la posición de Do"), DOS_NOTAS(24, "dos notas a la vez"),
        CORCHEA(25, "corcheas"), ALTERACION(31, "alteraciones"), PULGAR(32, "salir de los cinco dedos"), ACORDE(34, "acordes de tres notas"),
        PUNTILLO(35, "negra con puntillo"), SEMICORCHEA(132, "semicorcheas"), ARMADURA(23, "armadura"),
    }

    private fun needs(s: Score): Set<Concepto> = buildSet {
        when (s.beatsPerMeasureNum to s.beatUnit) {
            3 to 4 -> add(Concepto.TERNARIO)
            2 to 4 -> add(Concepto.DOS_POR_CUATRO)
            6 to 8, 3 to 8, 9 to 8, 12 to 8 -> add(Concepto.COMPUESTO)
            2 to 2 -> add(Concepto.PARTIDO)
        }
        val fifths = s.keyFifths ?: MusicXmlWriter.estimateKey(s.notes)
        if (fifths != 0) add(Concepto.ARMADURA)
        val scale = setOf(0, 2, 4, 5, 7, 9, 11).map { (it + fifths * 7).mod(12) }.toSet()
        if (s.notes.any { it.pitch % 12 !in scale || it.pitch % 12 in setOf(1, 3, 6, 8, 10) }) add(Concepto.ALTERACION)
        for (h in Hand.entries) {
            val ns = s.notes.filter { it.hand == h }.ifEmpty { continue }
            val home = if (h == Hand.RIGHT) 60..67 else 48..55
            if (ns.any { it.pitch !in home }) add(Concepto.FUERA_DE_DO)
            if (ns.maxOf { it.pitch } - ns.minOf { it.pitch } > 8) add(Concepto.PULGAR)
            val chords = ns.groupBy { (it.startBeat * 48).roundToInt() }.toSortedMap()
            when (chords.values.maxOf { it.size }) { 1 -> {} 2 -> add(Concepto.DOS_NOTAS) else -> { add(Concepto.DOS_NOTAS); add(Concepto.ACORDE) } }
            val iois = chords.keys.zipWithNext { a, b -> (b - a) / 48.0 }
            if (s.beatUnit == 4) {
                if (iois.any { abs(it - 0.5) < 0.03 || abs(it - 1.5) < 0.03 }) add(Concepto.CORCHEA)
                if (iois.any { abs(it - 1.5) < 0.03 }) add(Concepto.PUNTILLO)
            }
            if (iois.any { abs(it - 0.25) < 0.03 || abs(it - 0.75) < 0.03 }) add(Concepto.SEMICORCHEA)
            // Un hueco de compases enteros es la otra mano (1.4); uno más corto es un silencio escrito
            val mb = s.measureLengthBeats
            chords.values.zipWithNext { a, b ->
                val gap = b.first().startBeat - a.maxOf { it.startBeat + it.durationBeats }
                if (gap > 0.9 && abs(gap / mb - (gap / mb).roundToInt()) > 0.05) add(Concepto.SILENCIO)
            }
        }
    }

    /** Excepciones a propósito, explicadas en la nota de la pieza. */
    private val avisadas = mapOf(
        "esc-can-estrellita-mj-bajo-80" to setOf(Concepto.FUERA_DE_DO, Concepto.PULGAR),   // un La, por encima de la posición de Do
        "esc-can-estrellita-mj-bajo-92" to setOf(Concepto.FUERA_DE_DO, Concepto.PULGAR),
        "esc-can-juanito-mj-quintas-84" to setOf(Concepto.PULGAR),   // la izquierda se traslada entera al Sol grave
    )

    private fun problems(items: List<Pair<Int, Item>>, allowed: Set<Concepto> = emptySet()): List<String> = items.flatMap { (unit, item) ->
        item.options.filter { !isSlowStage(it.id) }.flatMap { p ->
            val s = scoreOf(p) ?: return@flatMap emptyList<String>()
            (needs(s) - avisadas[p.id].orEmpty() - allowed).filter { it.unidad > unit }.map { "$unit ${p.id} («${p.title}») pide ${it.que}, que se enseña en ${it.unidad}" }
        }
    }

    @Test fun nadaAntesDeEnsenarlo() {
        val items = SchoolCourse.course.units.flatMap { u -> u.step.items.map { u.step.number to it } } +
            SchoolEB1.course.units.flatMap { u -> u.step.items.map { 100 + u.step.number to it } }
        val (opt, must) = items.partition { it.second.optional }
        // En lo opcional se admite que la mano se estire o se mueva un poco antes de tiempo, no figuras ni compases sin explicar
        val stretch = setOf(Concepto.FUERA_DE_DO, Concepto.PULGAR)
        val bad = problems(must) + problems(opt, stretch)
        assertTrue(bad.isEmpty(), bad.joinToString("\n"))
    }

    // ------------------------------------------------------------------ sustituciones
    private fun rec(itemId: String, pieceId: String, t: Long) = EvalRecord(itemId, pieceId, pieceId, t, 9.0, true, 80.0, 80.0, "Ambas manos")

    @Test fun lasSustitucionesExisten() {
        val ids = UnitCourses.allSteps.flatMap { it.items }.flatMap { it.options }.map { it.id }.toSet()
        for ((new, _) in Substitutions.all) assertTrue(new in ids, "$new no está en ningún curso")
        assertEquals(Substitutions.all.size, Substitutions.all.values.toSet().size, "una pieza antigua solo puede valer por una nueva")
    }

    /** Lo obligatorio de cada unidad antes de reordenar las obras (solo las obras cambiaron; lo demás sigue igual). */
    private val antes = mapOf(
        "esc-p14" to listOf("esc-rep-beyer-10-md-72", "esc-can-bollos-mj-bajo-72"),
        "esc-p15" to listOf("esc-rep-pop-carnaval-venecia-84", "esc-rep-czerny-recreacion-2-md-72"),
        "esc-p21" to listOf("esc-rep-gurlitt-sonatina-80", "esc-rep-pop-can-can-84"),
        "esc-p22" to listOf("esc-rep-czerny-recreacion-2-76", "esc-rep-telemann-gavota-80"),
        "esc-p23" to listOf("esc-rep-beyer-38-80", "esc-rep-pop-himno-alegria-84"),
        "esc-p24" to listOf("esc-can-martinillo-mj-quintas-84", "esc-rep-streabbog-karussell-96"),
        "esc-p25" to listOf("esc-rep-czerny-139-2-76", "esc-can-cascabel-mj-bajo-88"),
        "esc-p31" to listOf("esc-rep-lmozart-burlesca-84", "esc-rep-pop-oh-susana-84"),
        "esc-p32" to listOf("esc-rep-czerny-recreacion-3-84", "esc-rep-gurlitt-82-b-120"),
        "esc-p33" to listOf("esc-can-estrellita-mj-bajo-tr5-88", "esc-rep-lmozart-minueto-fa-84"),
        "esc-p35" to listOf("esc-can-puente-londres-mj-quintas-92", "esc-rep-duvernoy-3-84"),
        "esc-p36" to listOf("esc-can-korobeiniki-mj-bajo-88", "esc-rep-bartok-pn-02-66"),
        "esc-p19" to listOf("esc-rep-pop-carnaval-venecia-96", "esc-rep-czerny-recreacion-1-88"),
        "esc-p29" to listOf("esc-rep-streabbog-karussell-108", "esc-rep-czerny-139-2-92"),
        "esc1-p11" to listOf("esc1-rep-schumann-68-1-92", "esc1-rep-handel-gavota-sol-96"),
        "esc1-p12" to listOf("esc1-rep-beethoven-escocesa-104"),
        "esc1-p31" to listOf("esc1-rep-bach-anh132-100"),
        "esc1-p32" to listOf("esc1-rep-bach-anh122-96"),
        "esc1-p33" to listOf("esc1-rep-gurlitt-sonatina-100"),
    )

    @Test fun loYaPasadoNoSeCierra() {
        val t = Substitutions.HASTA - 1000
        for (course in listOf(SchoolCourse.course, SchoolEB1.course)) {
            val hist = mutableListOf<EvalRecord>()
            for (u in course.units) {
                val old = antes[u.id].orEmpty()
                hist += old.flatMap { b -> listOf("-t60", "-t80", "").map { rec("${u.id}-x", b + it, t) } }
                // Lo que no son obras cambiadas, tal como está ahora
                val now = u.step.items.filter { !it.optional }.flatMap { i -> i.options.map { it.id } }
                val changed = CAMBIADAS[u.id].orEmpty()
                hist += now.filter { id -> changed.none { id.startsWith(it) } }.map { rec("${u.id}-x", it, t) }
                val locks = Locks(UserProfile("u", "Ana", 0, history = hist))
                assertTrue(locks.complete(u.step), "${u.id} se vuelve a cerrar: falta ${locks.firstMissing(u.step)?.item?.title}")
            }
        }
    }

    /** Obras nuevas (o movidas) de cada unidad: en la prueba no se dan por tocadas. */
    private val CAMBIADAS = mapOf(
        "esc-p14" to listOf("esc-can-bollos", "esc-can-luz-luna"), "esc-p15" to listOf("esc-rep-beyer-10"),
        "esc-p19" to listOf("esc-can", "esc-rep"), "esc-p21" to listOf("esc-can"), "esc-p22" to listOf("esc-can-largo"), "esc-p23" to listOf("esc-can-himno"),
        "esc-p24" to listOf("esc-can-juanito"), "esc-p25" to listOf("esc-rep-gurlitt"), "esc-p29" to listOf("esc-can", "esc-rep"),
        "esc-p31" to listOf("esc-can"), "esc-p32" to listOf("esc-rep-pop-carnaval"), "esc-p33" to listOf("esc-rep-lmozart"), "esc-p35" to listOf("esc-rep-pop-oh"),
        "esc-p36" to listOf("esc-can-greensleeves"),
        "esc1-p11" to listOf("esc1-rep-lmozart"), "esc1-p12" to listOf("esc1-rep-gurlitt"), "esc1-p31" to listOf("esc1-rep-handel"),
        "esc1-p32" to listOf("esc1-rep-bach-anh132"), "esc1-p33" to listOf("esc1-rep-beethoven"),
    )

    @Test fun lasSustitucionesSoloValenParaLoAntiguo() {
        val old = "esc-rep-telemann-gavota-80-t60"
        assertEquals(listOf(old, "esc-can-largo-mj-bajo-66-t60"), Substitutions.passedBy(old, Substitutions.HASTA - 1))
        assertEquals(listOf(old), Substitutions.passedBy(old, Substitutions.HASTA))
    }

    // ------------------------------------------------------------------ matices, ligaduras y staccato escritos
    private fun lecturas(unit: String) = UnitCourses.unit(unit)!!.step.items.filter { it.kind == ItemKind.LECTURA && !it.optional }.map { scoreOf(it.options.single())!! }
    private fun play(s: Score, vel: (ScoreNote) -> Int): Performance {
        val ms = 60000.0 / s.baseTempo
        return Performance(s.notes.map { PlayedNote(it.pitch, 1000 + it.startBeat * ms, 1000 + (it.startBeat + it.durationBeats) * ms, vel(it)) })
    }

    @Test fun laUnidadDeMaticesLosEscribeYLosComprueba() {
        for (s in lecturas("esc-p15") + lecturas("esc1-p14")) {
            assertTrue(s.marks.any { it.kind == MarkKind.P } && s.marks.any { it.kind == MarkKind.F }, s.title)
            val xml = MusicXmlWriter.write(s)
            assertTrue("<p/>" in xml && "<f/>" in xml, s.title)
            assertTrue(Evaluator.evaluate(s, play(s) { it.velocity }).superado, "${s.title}: con los matices")
            assertTrue(!Evaluator.evaluate(s, play(s) { 150 - it.velocity }).superado, "${s.title}: con los matices al revés")
            // Un teclado sin sensibilidad manda siempre la misma fuerza: no se le puede pedir lo que no da
            assertTrue(Evaluator.evaluate(s, play(s) { 80 }).superado, "${s.title}: teclado sin sensibilidad")
        }
    }

    @Test fun fueraDeEsaUnidadLosMaticesNoImpidenSuperar() {
        for (s in lecturas("esc-p23") + lecturas("esc-p33") + lecturas("esc1-p21")) {
            assertTrue(s.marks.isNotEmpty(), s.title)
            assertTrue(Evaluator.evaluate(s, play(s) { if (it.hand == Hand.RIGHT) 80 else 66 }).superado, s.title)
        }
    }

    @Test fun elStaccatoSeEscribeConPuntoYNoConSilencios() {
        val s = TechniqueGenerator.build(TechniqueSpec(TechniqueType.ESTUDIO, "C", TechniqueHands.MD, tempo = 60.0, staccato = true))
        val xml = MusicXmlWriter.write(s)
        assertTrue("<staccato/>" in xml)
        assertTrue(s.marks.filter { it.kind == MarkKind.STACCATO }.all { it.endBeat - it.beat < 2.0 }, "sin puntos en blancas ni redondas")
        assertTrue("<rest" !in xml && "<type>eighth</type>" !in xml, "el staccato no se escribe como corchea y silencio")
        assertTrue(Evaluator.evaluate(s, play(s) { 80 }).superado)
    }

    @Test fun lasLigadurasSeAbrenYSeCierran() {
        val scores = UnitCourses.all.flatMap { c -> c.units }.flatMap { it.step.items }.filter { it.kind == ItemKind.LECTURA }.flatMap { it.options }
            .filter { it.source is PieceSource.Escrita }.map { scoreOf(it)!! }
        assertTrue(scores.count { s -> s.marks.any { it.kind == MarkKind.LIGADURA } } > 50)
        for (s in scores) {
            val xml = MusicXmlWriter.write(s)
            val slurs = Regex("<slur type=\"(start|stop)\"").findAll(xml).map { it.groupValues[1] }.toList()
            assertEquals(slurs.count { it == "start" }, slurs.count { it == "stop" }, "${s.title} ${s.marks.filter { it.kind == MarkKind.LIGADURA }}")
            assertEquals(s.marks.count { it.kind == MarkKind.LIGADURA }, slurs.count { it == "start" }, s.title)
            val wedges = Regex("<wedge type=\"(\\w+)\"").findAll(xml).map { it.groupValues[1] }.toList()
            assertEquals(wedges.count { it != "stop" }, wedges.count { it == "stop" }, s.title)
        }
    }

    @Test fun elLargoVaLigadoYElBajoNoLlevaLigaduras() {
        val largo = SongBook.build("largo", com.pianopro.core.notation.Arrangement.MJ_BAJO)
        assertTrue(largo.marks.isNotEmpty() && largo.marks.all { it.kind == MarkKind.LIGADURA && it.hand == Hand.RIGHT })
        val bajo = lecturas("esc-p22").first()   // melodía y bajo en blancas
        assertTrue(bajo.marks.none { it.kind == MarkKind.LIGADURA && it.hand == Hand.LEFT })
    }

    @Test fun recortarConservaLasMarcasDelFragmento() {
        val s = lecturas("esc-p33").first { s -> s.marks.any { it.kind == MarkKind.LIGADURA } }
        val half = s.crop(0.0, s.measureLengthBeats * 4)
        assertTrue(half.marks.all { it.endBeat <= half.endBeat + 1e-6 && it.beat >= 0 })
        val one = half.marks.firstOrNull { it.kind == MarkKind.LIGADURA }
        if (one != null) assertNotNull(half.notes.firstOrNull { abs(it.startBeat - one.endBeat) < 1e-6 && it.hand == one.hand })
        assertNull(s.copy(marks = emptyList()).marks.firstOrNull())
    }
}
