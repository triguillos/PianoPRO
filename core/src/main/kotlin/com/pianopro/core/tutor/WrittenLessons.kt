package com.pianopro.core.tutor

import com.pianopro.core.analysis.PhraseInfo
import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import kotlin.math.abs
import kotlin.math.roundToInt

/** Manos y dedos escritos a mano para una obra concreta. Dedo 0 = esa tecla ya la tiene apretada la otra mano. */
internal class Edition(val hands: Map<ScoreNote, Pair<Hand, Int>>, val build: (LessonBuilder) -> Lesson)

/**
 * Lecciones escritas a mano para obras conocidas. Se reconocen por las notas, no por el título, así que valen para
 * cualquier fichero de la obra en su tono original. Lo que no está aquí lo explica el motor general.
 */
internal object WrittenLessons {
    fun find(score: Score): Edition? = gymnopedie(score)

    // Gymnopédie n.º 1 de Satie. Notas: edición de Mutopia (dominio público). Cada compás: pulso:tecla, mano y dedo
    internal val GYM_BARS = arrayOf(
        "0:43L5 1:59L5 1:62L3 1:66L1",
        "0:38L5 1:57L5 1:61L3 1:66L1",
        "0:43L5 1:59L5 1:62L3 1:66L1 1:78R3 2:81R5",
        "0:38L5 0:79R4 1:57L5 1:61L3 1:66L1 1:78R3 2:73R2",
        "0:43L5 0:71R1 1:59L5 1:62L3 1:66L1 1:73R2 2:74R3",
        "0:38L5 0:69R1 1:57L5 1:61L3 1:66L1",
        "0:43L5 0:66R1 1:59L3 1:62L1 1:66R0",
        "0:38L5 1:57L3 1:61L1 1:66R0",
        "0:43L5 1:59L3 1:62L1 1:66R0",
        "0:42L5 0:73R2 1:57L5 1:61L3 1:66L1",
        "0:35L5 0:78R5 1:59L5 1:62L3 1:66L1",
        "0:40L5 0:64R1 1:55L3 1:59L1",
        "0:40L5 1:59L3 1:62L1 1:67R3",
        "0:38L5 1:53L5 1:57L3 1:62L1",
        "0:33L5 0:69R1 1:57L5 1:60L3 1:64L1 1:71R2 2:72R3",
        "0:38L5 0:76R5 1:55L5 1:59L3 1:64L1 1:74R4 2:71R2",
        "0:38L5 0:74R5 1:50L5 1:55L3 1:59L1 1:64R1 1:72R4 2:71R3",
        "0:38L5 0:74R5 1:48L5 1:52L3 1:57L1 1:62R1",
        "0:38L5 1:48L5 1:54L3 1:57L1 1:62R1 2:74R1",
        "0:38L5 0:76R2 1:57L5 1:60L3 1:65L1 1:77R3 2:79R4",
        "0:38L5 0:81R5 1:57L5 1:60L3 1:64L1 1:72R1 2:74R2",
        "0:38L5 0:76R5 1:50L5 1:55L3 1:59L1 1:64R1 1:74R4 2:71R2",
        "0:38L5 1:48L5 1:54L3 1:57L1 1:62R1 2:74R2",
        "0:40L5 0:79R5 1:59L5 1:64L3 1:67L1",
        "0:42L5 0:78R4 1:57L5 1:61L3 1:66L1",
        "0:35L5 0:71R2 1:59L5 1:62L3 1:66L1 1:69R1 2:71R2",
        "0:40L5 0:73R3 1:61L5 1:64L3 1:69L1 1:74R4 2:76R5",
        "0:40L5 0:73R3 1:57L5 1:61L3 1:66L2 1:69L1 1:74R4 2:76R5",
        "0:40L5 0:66R3 1:47L5 1:57L1 1:62R1 2:52L5 2:59L1 2:62R1 2:67R4",
        "0:45L5 0:55L1 0:60R1 0:64R2 0:69R4 0:72R5",
        "0:38L5 0:45L2 0:50L1 0:62R1 0:66R2 0:69R3 0:74R5",
        "0:40L5 0:77R4 1:57L5 1:62L3 1:65L2 1:69L1",
        "0:40L5 0:71R1 1:57L5 1:60L3 1:65L1 1:72R2 2:77R5",
        "0:40L5 0:76R4 1:60L5 1:64L3 1:69L1 1:74R3 2:72R2",
        "0:40L5 0:76R4 1:57L5 1:60L3 1:65L2 1:69L1 1:74R3 2:72R2",
        "0:40L5 0:65R3 1:47L5 1:57L1 1:62R1 2:52L5 2:59L1 2:62R1 2:67R4",
        "0:38L5 0:45L2 0:50L1 0:62R1 0:65R2 0:69R3 0:74R5",
    )
    /** Los 78 compases tal como suenan (1-39 y vuelta desde el principio con el segundo final). */
    internal val GYM_ORDER = intArrayOf(0, 1, 0, 1, 2, 3, 4, 5, 6, 7, 8, 7, 2, 3, 4, 5, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 17, 22, 23, 24, 25, 26, 27, 28, 29, 30, 0, 1, 0, 1, 2, 3, 4, 5, 6, 7, 8, 7, 2, 3, 4, 5, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 17, 22, 23, 31, 32, 33, 34, 35, 29, 36)

    private fun gymnopedie(score: Score): Edition? {
        val total = score.totalMeasures()
        if (score.beatsPerMeasureNum != 3 || total !in 39..80 || score.pickupBeats > 0) return null
        val table = GYM_BARS.map { bar -> bar.split(' ').associate { t ->
            val (beat, rest) = t.split(':'); val i = rest.indexOfFirst { it.isLetter() }
            ((beat.toDouble() * 4).roundToInt() to rest.take(i).toInt()) to ((if (rest[i] == 'R') Hand.RIGHT else Hand.LEFT) to rest.drop(i + 1).toInt()) } }
        // Unos ficheros traen la repetición desplegada (78 compases) y otros solo los dos finales seguidos (47)
        for (short in listOf(false, true)) {
            val map = HashMap<ScoreNote, Pair<Hand, Int>>()
            for (n in score.notes) {
                val b = score.measureOf(n.startBeat); val u = if (short && b > 39) b + 31 else b
                val beat = ((n.startBeat - score.measureStart(b)) * 4).roundToInt()
                table.getOrNull(GYM_ORDER.getOrElse(u - 1) { -1 })?.get(beat to n.pitch)?.let { map[n] = it }
            }
            if (map.size >= score.notes.size * 0.93 && map.size >= 180) return Edition(map) { gymLesson(it, short) }
        }
        return null
    }

    private fun gymLesson(b: LessonBuilder, short: Boolean): Lesson {
        val end2 = if (short) minOf(40, b.total)..minOf(47, b.total) else minOf(71, b.total)..minOf(78, b.total)
        val L = Hand.LEFT; val R = Hand.RIGHT
        fun bass(n: ScoreNote) = n.hand == L && abs(n.startBeat / 3.0 - (n.startBeat / 3.0).roundToInt()) < 0.02
        fun step(id: String, title: String, say: String, check: String, from: Int, to: Int, hand: Hand?, tech: List<Technique>, vararg d: Drill?) =
            TutorStep("gym-$id", title, say, check, d.filterNotNull(), tech, from, to, hand)
        fun listen(label: String, from: Int, to: Int) = b.drill(label, b.crop(from, to), true, listen = true, source = from)
        fun play(label: String, from: Int, to: Int, hand: Hand? = null, speed: Double = 1.0, goal: Boolean = false, timing: Boolean = false, filter: ((ScoreNote) -> Boolean)? = null) =
            b.drill(label, b.crop(from, to, hand, speed, filter), hand != R, bar = from, goal = goal, timing = timing)

        val start = Chapter("gym-ini", "Antes de tocar", "Escuchar y entender la obra", listOf(
            step("escucha", "Qué vas a tocar", "Escucha los doce primeros compases. La mano izquierda hace dos trabajos: un bajo grave en el primer tiempo y un acorde suave en el segundo. La derecha canta encima, sola y sin prisa.",
                "Cuando puedas tararear la melodía, sigue.", 1, 12, null, listOf(Technique.ESCUCHAR), listen("Los doce primeros compases", 1, 12), listen("La obra entera", 1, b.total)),
            step("mapa", "Hay menos de lo que parece", "De los ${b.total} compases, casi todo sale de los 39 primeros. " + (if (short) "Al repetir la obra solo cambia el final: son los compases ${end2.first} a ${end2.last}." else "Del 40 al 70 vuelve lo mismo, y solo cambia el final: son los compases ${end2.first} a ${end2.last}."),
                "Escucha los dos finales y busca la diferencia. La verás al final de la lección.", 32, end2.last, null, listOf(Technique.ESCUCHAR), listen("Primer final", 32, 39), listen("Segundo final", end2.first, end2.last))))

        val first = Chapter("gym-a", "La primera melodía", "Compases 1 a 12", listOf(
            step("acordes", "El truco: dos acordes", "Casi todo el principio son dos acordes. Deja el pulgar quieto en Fa#. Del primero al segundo solo bajan dos dedos: Si baja a La, y Re baja a Do#. No busques acordes nuevos: mueve esos dos dedos.",
                "Cambia de uno a otro sin mirar.", 1, 4, L, listOf(Technique.CAMBIOS), play("Solo los acordes", 1, 4, L, 0.8) { !bass(it) }, play("Más seguidos", 1, 4, L, 1.3) { !bass(it) }),
            step("salto", "El salto del bajo", "Del bajo al acorde hay entre 16 y 19 teclas, contando blancas y negras. Toca el bajo con el meñique, suéltalo enseguida y lleva el brazo entero al acorde. Mira el acorde antes de saltar, no el bajo que acabas de tocar.",
                "Llega con la mano ya colocada, un instante antes de tocar.", 1, 4, L, listOf(Technique.SALTO), play("Solo los bajos", 1, 4, L, 0.8) { bass(it) }, play("El salto, despacio", 1, 4, L, 0.5), play("El salto, a tempo", 1, 4, L, timing = true)),
            step("pedal", "El pedal sostiene el bajo", "El bajo dura tres tiempos, pero la mano ya se ha ido: lo sostiene el pedal. Toca el bajo, pisa justo después y no sueltes hasta el bajo siguiente. Compara las dos versiones.",
                "Si oyes mezclados dos bajos, has cambiado tarde.", 1, 4, L, listOf(Technique.PEDAL), play("Con pedal", 1, 4),
                b.drill("Sin pedal", b.crop(1, 4).let { c -> c.copy(notes = c.notes.map { if (bass(it)) it.copy(durationBeats = 0.7) else it }) }, listen = true, source = 1)),
            step("melodia", "La melodía sola", "Entra después de un silencio, en el segundo tiempo. Sube de Fa# a La, baja por Sol y Fa#, y salta a Do#. Luego sube de Si a Re y descansa en La y en Fa#. Une cada nota con la siguiente, sin levantar el dedo antes de tiempo.",
                "Cántala mientras la tocas. Los dedos son una propuesta: cámbialos si tu mano pide otros.", 5, 12, R, listOf(Technique.MANOS_SEPARADAS), play("Despacio", 5, 12, R, 0.65), play("A tempo", 5, 12, R, timing = true)),
            step("comparten", "El Fa# que comparten las manos", "La melodía termina en un Fa# que dura cuatro compases, y el acorde de la izquierda usa esa misma tecla. Mantén el Fa# con la derecha. La izquierda toca solo las otras dos notas del acorde.",
                "También puedes volver a tocar el Fa# muy suave. Es una decisión tuya; esta es la más tranquila.", 9, 12, null, listOf(Technique.REPARTIR), play("Despacio", 8, 12, speed = 0.7)),
            step("capas", "Juntar por capas", "No juntes todo de golpe. Primero la melodía con el bajo. Cuando salga, añade los acordes. Así el salto no te roba la melodía.",
                "Pasa de capa cuando la anterior salga limpia.", 5, 12, null, listOf(Technique.CAPAS, Technique.ESCALERA), play("Melodía y bajo", 5, 12, speed = 0.7) { it.hand == R || bass(it) }, play("Todo, a la mitad", 5, 12, speed = 0.5), play("Todo, a tempo", 5, 12, timing = true)),
            step("equilibrio", "Que la melodía se oiga", "Toca la melodía con peso y los acordes casi sin sonido. Los acordes son una nube; si se oyen tanto como la melodía, la pieza se vuelve pesada. Compara.",
                "Grábate: deberías poder cantar la melodía sin esfuerzo.", 5, 12, null, listOf(Technique.VOZ_ARRIBA), b.drill("Con equilibrio", b.balanced(b.crop(5, 12)), true, bar = 5),
                b.drill("Todo igual de fuerte", b.crop(5, 12).let { c -> c.copy(notes = c.notes.map { it.copy(velocity = 80) }) }, true, listen = true, source = 5))))

        val second = Chapter("gym-b", "La melodía se desvía", "Compases 13 a 21", listOf(
            step("cambia", "Qué cambia", "La melodía se repite y en el compás 17 se desvía. El bajo deja de alternar Sol y Re: pasa por Fa#, Si, Mi, Mi y Re. En el 20, la derecha ayuda con el Sol, porque ya tiene la mano allí.",
                "Aprende los cinco bajos nuevos solos antes de juntar.", 13, 21, null, listOf(Technique.CAMBIOS, Technique.MANOS_SEPARADAS), listen("Escuchar", 13, 21), play("Los bajos nuevos", 17, 21, L, 0.8) { bass(it) }, play("La izquierda completa", 17, 21, L, 0.6, goal = true), play("La derecha", 17, 21, R, 0.7, goal = true)),
            step("junta-b", "Juntar las manos", "Empieza solo por los compases 17 a 21, que son lo nuevo. Después enlaza desde el 13.", "No subas de velocidad hasta que la anterior salga limpia.", 13, 21, null, listOf(Technique.ESCALERA),
                play("Lo nuevo, a la mitad", 17, 21, speed = 0.5), play("Desde el 13, al 75 %", 13, 21, speed = 0.75), play("A tempo", 13, 21, timing = true)),
            step("une-b", "Unir con lo anterior", "Toca los compases 12 y 13 sin pausa. Ahí es fácil pararse, porque el Fa# largo invita a descansar: cuenta los tres tiempos.", "El pulso no se rompe entre los dos compases.", 12, 13, null, listOf(Technique.UNIONES),
                play("Solo la unión", 11, 14, speed = 0.7), play("Desde el principio", 1, 21, speed = 0.85))))

        val centre = Chapter("gym-c", "El centro", "Compases 22 a 31", listOf(
            step("anchos", "Acordes anchos entre las dos manos", "El bajo se queda en Re y los acordes se abren. En los compases 24, 25, 26, 29, 30 y 31 pasan de la octava. No estires: la derecha coge la nota de arriba con el pulgar y la izquierda toca el resto.",
                "Coloca la forma del acorde sin tocar, y después déjala caer.", 22, 31, null, listOf(Technique.REPARTIR, Technique.CAMBIOS), listen("Escuchar", 22, 31), play("Primera mitad, despacio", 22, 26, speed = 0.55, goal = true), play("Segunda mitad, despacio", 27, 31, speed = 0.55, goal = true)),
            step("junta-c", "Todo el centro", "La melodía pide aquí un poco más de sonido, pero los acordes siguen por debajo. Cambia el pedal en cada compás.", "No subas de velocidad hasta que la anterior salga limpia.", 22, 31, null, listOf(Technique.ESCALERA, Technique.PEDAL, Technique.UNIONES),
                play("Solo la derecha", 22, 31, R, 0.7), play("Al 75 %", 22, 31, speed = 0.75), play("A tempo", 22, 31, goal = true, timing = true), play("Unir con lo anterior", 20, 23, speed = 0.7))))

        val ends = Chapter("gym-d", "Los dos finales", "Compases 32 a 39 y ${end2.first} a ${end2.last}", listOf(
            step("final1", "El primer final", "Los dos últimos acordes son los más llenos. Si tu mano no llega, tócalos de abajo arriba, muy rápido, y deja que el pedal los junte.", "El último acorde suena hasta que se apaga solo.", 32, 39, null, listOf(Technique.CAMBIOS),
                play("Despacio", 32, 39, speed = 0.6), play("A tempo", 32, 39, timing = true)),
            step("final2", "El segundo final", "Es casi igual, pero desaparecen Fa# y Do#: esas notas pasan a ser naturales y todo se oscurece. Escucha los dos seguidos antes de tocarlo.", "Rodea en la partitura cada Fa y cada Do natural del último final.", end2.first, end2.last, null, listOf(Technique.ESCUCHAR),
                listen("Primer final", 32, 39), listen("Segundo final", end2.first, end2.last), play("Segundo, despacio", end2.first, end2.last, speed = 0.6), play("Segundo, a tempo", end2.first, end2.last, timing = true))))

        val ph = arrayListOf(PhraseInfo(1, 12, "A", "nueva", null), PhraseInfo(13, 21, "A", "variada", 0), PhraseInfo(22, 31, "B", "nueva", null), PhraseInfo(32, 39, "C", "nueva", null))
        if (!short && b.total > 70) { ph += PhraseInfo(40, 60, "A", "igual", 0); ph += PhraseInfo(61, 70, "B", "igual", 2) }
        if (b.total > 39) ph += PhraseInfo(end2.first, end2.last, "C", "variada", 3)
        val fin = b.finish(ph)
        val music = "Lento y doloroso, escribió Satie. Mantén el pulso y no corras en los compases con una sola nota. No busques un momento culminante: la emoción está en la calma."
        return Lesson(listOf(start, first, second, centre, ends, fin.copy(steps = fin.steps.map { if (it.id == "fin-musica") it.copy(say = music) else it })), written = true, extras = b.memory(ph))
    }
}
